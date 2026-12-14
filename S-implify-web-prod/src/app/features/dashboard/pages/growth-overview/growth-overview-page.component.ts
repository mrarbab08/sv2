import { CommonModule } from '@angular/common';
import {
    AfterViewInit,
    ChangeDetectorRef,
    Component,
    ElementRef,
    OnDestroy,
    OnInit,
    ViewChild,
} from '@angular/core';
import { RouterModule } from '@angular/router';
import { Store } from '@ngrx/store';
import { ActivatedRoute, ParamMap, Router } from '@angular/router';
import { Subscription, combineLatest, forkJoin, merge, of, Subject, type Observable } from 'rxjs';
import {
    catchError,
    distinctUntilChanged,
    filter,
    finalize,
    map,
    switchMap,
    takeUntil,
    timeout,
} from 'rxjs/operators';

import { DistrictContextService } from '../../../../core/services/district-context.service';
import { AuthService } from '../../../../core/services/auth.service';
import { SharedModule } from '../../../../shared/shared.module';
import { GrowthAnalyticsService } from '../../../../core/services/growth-analytics.service';
import { StudentGrowthRecordsService } from '../../../../core/services/student-growth-records.service';
import { TeachersService } from '../../../../core/services/teachers.service';
import { AttendanceAnalyticsService } from '../../../../core/services/attendance-analytics.service';
import { CcmrAnalyticsService } from '../../../../core/services/ccmr-analytics.service';
import { DashboardAnalyticsService } from '../../../../core/services/dashboard-analytics.service';
import type {
    CampusCategoryGrowthMetricsResponse,
    CampusGrowthMetricsRequest,
    CampusGrowthMetricsResponse,
    CcmrAcademyStatsItemDto,
    DistrictAttendanceSummaryDto,
    DistrictOverallPercentagesResponse,
    GrowthOverallMetricsRequest,
    GrowthOverallMetricsResponse,
    GrowthOverallGradeByCategory,
    StudentGrowthRecordResponse,
    StudentGrowthRecordsByTeacherRequest,
    TeacherGrowthMetricsResponse,
    TeacherStudentGrowthMetricsResponse,
    TopClassroomsRequest,
    TopStudentsRequest,
    TopTeacherItemDto,
    TopTeachersRequest,
} from '../../../../core/models/simplify-api.model';
import { areGrowthFiltersEqual, CCMR_DEFAULT_CREDIT_THRESHOLDS } from '../../../../core/models/simplify-api.model';
import { downloadCsv, printTable, type TableExportColumn } from '../../../../core/utils/table-export.util';
import { scoreBandRowClass } from '../../../../core/utils/score-band-row-class.util';
import { NgxCustomModalComponent } from 'ngx-custom-modal';
import { STUDENT_BASE_COLUMNS } from '../../../students/data/student-table.columns';
import type { StudentColumnDef, StudentRow } from '../../../students/models/student-table.model';
import { mapStudentGrowthRecordToRow } from '../../../students/utils/student-growth-record.mapper';
import { buildQuarterDiffColumnDefs } from '../../../students/utils/student-quarter-progression.util';

/** Top teachers on campus-category drill-down (merged campus-teacher-metrics). */
export interface CategoryTeacherLeaderVm {
    teacherId: number;
    name: string;
    subjectLabel: string;
    componentScore: number;
    growth: number;
}

/** Top growth leaders — POST /api/growth/top-classrooms. */
export interface CategoryGrowthLeaderVm {
    campusName: string;
    instructorName: string;
    gradeLabel?: string;
    growth: number;
}

/** Top classrooms on a single-campus drill-down (teacher growth rows). */
export interface CampusClassroomLeaderVm {
    instructorName: string;
    gradeLabel: string;
    growth: number;
}

/** Top students on a single-campus drill-down (POST /growth/top-students). */
export interface CampusStudentLeaderVm {
    studentName: string;
    grade?: string;
    componentScore: number | null;
    growth: number | null;
}

/** District home — POST /api/teachers/top. */
export interface DistrictTopTeacherVm {
    rank?: number;
    name: string;
    subjectLabel: string;
    summativeScore: number | null;
}

/** District home — POST /api/growth/top-classrooms. */
export interface DistrictTopClassroomVm {
    instructorName: string;
    gradeLabel: string;
    growth: number | null;
}

/** Student row for teacher classroom drill-down chart (aggregated per student). */
export interface TeacherStudentLeaderVm {
    studentName: string;
    componentScore: number;
    growth: number;
}

/** District home — campus row sorted by growth (POST /growth/campus-metrics). */
export interface DistrictCampusGrowthRankVm {
    campusName: string;
    growth: number | null;
}

/** District home — academy row sorted by CCMR (POST /ccmr/academy-stats). */
export interface CcmrAcademyRankVm {
    school: string;
    ccmrPct: number | null;
    gradPct: number | null;
}

/** View model for “Schools summary” category rows. */
export interface SchoolsCategorySummaryRowVm {
    campusCategoryId: number;
    label: string;
    componentPct: number;
    growthPct: number;
    /** Progress bar width from component score (0–100). */
    barWidthPct: number;
}

@Component({
    templateUrl: './growth-overview-page.component.html',
    standalone: true,
    imports: [CommonModule, RouterModule, SharedModule],
})
export class GrowthOverviewPageComponent implements OnInit, AfterViewInit, OnDestroy {
    store: any;
    /** Set only from POST /growth/campus-metrics (no demo chart in initCharts). */
    campusesOverviewChart: any = null;
    attendanceChart: any;
    isLoading = true;
    campusId: string | null = null;
    /** Set when route is `/dashboard/campus/:id/teacher/:teacherId`. */
    teacherRouteId: number | null = null;
    teacherName = 'Classroom';
    /** Set when route is `/dashboard/campus-category/:categoryId` (Schools summary drill-down). */
    campusCategoryRouteId: number | null = null;
    campusName: string = 'Campus Dashboard';

    /** KPI values from POST /growth/overall-metrics only (placeholders until loaded). */
    overallComponentScore: string = '—';
    overallGrowth: string = '—';
    overallApp: string = '—';
    overallMeet: string = '—';
    overallMaster: string = '—';
    attendancePct: string = '—';
    /** Top-level letter grades from overall-metrics (often null). */
    overallCsGrade: string | null = null;
    overallGrowthGrade: string | null = null;
    /** Category-wise letter grades from overall-metrics `gradesByCategory`. */
    gradesByCategory: GrowthOverallGradeByCategory[] = [];

    /**
     * Latest attendance summary kept around so the sparkline can be rebuilt with live data
     * whenever {@link initCharts} runs (e.g. after a theme/layout change).
     */
    private lastAttendanceSummary: DistrictAttendanceSummaryDto | null = null;

    /** True while POST /growth/overall-metrics is in flight (KPI strip). */
    kpiMetricsLoading = false;
    /** True while campus / classroom overview chart data is loading. */
    campusChartLoading = false;
    /** True while POST /growth/campus-category-metrics is in flight. */
    categorySummaryLoading = false;
    /** True while POST /campus-attendance/ada-summary is in flight. */
    attendanceSummaryLoading = false;
    /** True while POST /ccmr/monthly-rates is in flight (Other summary). */
    ccmrSummaryLoading = false;
    ccmrSummaryError: string | null = null;
    ccmrRateDisplay = '—';
    gradRateDisplay = '—';
    /** Progress bar width from latest graduation rate (0–100). */
    ccmrGradBarWidthPct = 0;
    /** Progress bar width from latest CCMR rate (0–100). */
    ccmrRateBarWidthPct = 0;
    teachersRateDisplay = '—';
    /** Progress bar width from district T-TESS average (0–100). */
    teachersBarWidthPct = 0;
    /** True while POST /ccmr/academy-stats is in flight (ranking panel). */
    ccmrAcademyRankingLoading = false;
    ccmrAcademyRankingError: string | null = null;
    /** District home ROW 4 — sorted by growth descending. */
    districtCampusGrowthRanking: DistrictCampusGrowthRankVm[] = [];
    /** District home ROW 4 — sorted by CCMR descending. */
    ccmrAcademyRanking: CcmrAcademyRankVm[] = [];
    overallMetricsError: string | null = null;
    campusMetricsError: string | null = null;
    categoryMetricsError: string | null = null;

    /** Populated only from POST /growth/campus-category-metrics. */
    schoolsCategorySummaryRows: SchoolsCategorySummaryRowVm[] = [];

    /** Min chart width (px) when horizontal scroll is required; 0 when chart fills the panel. */
    campusesOverviewChartScrollWidth = 0;

    /** True when too many campuses for the panel at the target bar thickness. */
    useCampusesChartHorizontalScroll = false;

    /** Growth ranking rows derived from campus-metrics when viewing a campus category (replaces static list). */
    campusGrowthRanking: { campusName: string; growth: number | null }[] = [];

    /**
     * Schools sorted by component score with component % / growth % (campus-metrics).
     * There is no CCMR endpoint in growth APIs — this uses the same paired metric style with live data.
     */
    campusMetricPairsRanking: {
        campusName: string;
        componentScore: number | null;
        growth: number | null;
    }[] = [];

    categoryTopTeachers: CategoryTeacherLeaderVm[] = [];
    categoryTopGrowthLeaders: CategoryGrowthLeaderVm[] = [];
    categoryTeachersLoading = false;
    categoryTeacherMetricsError: string | null = null;

    campusTopClassrooms: CampusClassroomLeaderVm[] = [];
    campusTopStudents: CampusStudentLeaderVm[] = [];
    campusStudentsLoading = false;
    campusStudentsError: string | null = null;

    districtHomeTopTeachers: DistrictTopTeacherVm[] = [];
    districtHomeTopClassrooms: DistrictTopClassroomVm[] = [];
    districtLeaderboardsLoading = false;
    districtLeaderboardsError: string | null = null;

    teacherTopStudentsByScore: TeacherStudentLeaderVm[] = [];
    teacherTopStudentsByGrowth: TeacherStudentLeaderVm[] = [];
    /** Students modal table — POST /api/student-growth-records/by-teacher. */
    teacherStudentOverviewRows: StudentRow[] = [];
    teacherStudentOverviewColumns: StudentColumnDef[] = structuredClone(STUDENT_BASE_COLUMNS);
    teacherStudentDiffColumnFields: string[] = [];
    teacherStudentOverviewSearch = '';
    teacherStudentListLoading = false;

    private teacherLeaderboardSub?: Subscription;
    private campusStudentLeaderboardSub?: Subscription;
    private districtLeaderboardSub?: Subscription;
    private campusClassroomsSub?: Subscription;

    get isCampusCategoryView(): boolean {
        return this.campusCategoryRouteId != null;
    }

    /** Main district dashboard (`/dashboard`); not campus or campus-category drill-down. */
    get isDistrictHomeDashboard(): boolean {
        return !this.campusId && !this.isCampusCategoryView;
    }

    /** Individual school drill-down (`/dashboard/campus/:id`), not district home or category summary. */
    get isSingleCampusView(): boolean {
        return !!this.campusId && !this.isCampusCategoryView && this.teacherRouteId == null;
    }

    /** Teacher classroom drill-down (`/dashboard/campus/:id/teacher/:teacherId`). */
    get isTeacherDrillDownView(): boolean {
        return !!this.campusId && !this.isCampusCategoryView && this.teacherRouteId != null;
    }

    private readonly destroy$ = new Subject<void>();
    /** Cancels in-flight dashboard metric requests when filters or route change. */
    private readonly metricsLoadReset$ = new Subject<void>();

    /**
     * Grouped Component+Growth bars: `columnWidth` is the pair width inside each category slot.
     * Keep the pair wide enough that each bar stays readable; slot keeps gaps between campuses.
     */
    private static readonly CAMPUS_BAR_GROUP_PX = 64;
    private static readonly CAMPUS_SLOT_PX = 110;
    private static readonly CAMPUS_CHART_EDGE_PADDING_PX = 72;
    /** Fallback before the chart container is measured. */
    private static readonly CAMPUS_CHART_DEFAULT_CONTAINER_PX = 1100;
    private static readonly CHART_FONT = 'Nunito, sans-serif';
    private static readonly CHART_LABEL_COLOR = '#64748b';
    /** Approx. px per character at 10px Nunito for x-axis ellipsis sizing. */
    private static readonly CHART_LABEL_CHAR_PX = 6.5;

    @ViewChild('campusesChartContainer')
    campusesChartContainer?: ElementRef<HTMLElement>;

    @ViewChild('teacherStudentOverviewModal')
    teacherStudentOverviewModal?: NgxCustomModalComponent;

    private chartResizeObserver?: ResizeObserver;
    private chartContainerWidthPx = 0;
    private lastChartLayoutKey = '';
    /** Empty category pads added so bars stay centered on a full-width chart. */
    private chartBarLeftPad = 0;
    private lastCampusChartPayload: {
        categories: string[];
        componentScores: number[];
        growthVals: number[];
        campusNames: string[];
        campusCodes: string[];
        teacherIds?: number[];
        isTeacherChart?: boolean;
        isStudentChart?: boolean;
    } | null = null;

    /** True when overview bars represent campuses (click navigates to `/dashboard/campus/:slug`). */
    get isCampusOverviewChartClickable(): boolean {
        return !!this.lastCampusChartPayload && !this.lastCampusChartPayload.isTeacherChart && !this.lastCampusChartPayload.isStudentChart;
    }

    /** True when bars represent teachers on a campus (click opens student stats for that teacher). */
    get isTeacherOverviewChartClickable(): boolean {
        return !!this.lastCampusChartPayload?.isTeacherChart;
    }

    componentScoreWidth = 0;
    growthWidth = 0;
    appWidth = 0;
    meetWidth = 0;
    masterWidth = 0;

    constructor(
        public storeData: Store<any>,
        private route: ActivatedRoute,
        private router: Router,
        /** Exposed for template: wait for filter bootstrap before showing “no data” empty states. */
        public readonly districtContext: DistrictContextService,
        private auth: AuthService,
        private growthAnalytics: GrowthAnalyticsService,
        private studentGrowthRecords: StudentGrowthRecordsService,
        private teachersService: TeachersService,
        private attendanceAnalytics: AttendanceAnalyticsService,
        private ccmrAnalytics: CcmrAnalyticsService,
        private dashboardAnalytics: DashboardAnalyticsService,
        private cdr: ChangeDetectorRef,
    ) {
        this.initStore();
        this.isLoading = false;
    }

    ngOnInit() {
        this.route.paramMap.pipe(takeUntil(this.destroy$)).subscribe((params) => {
            this.campusId = params.get('id');
            const teacherStr = params.get('teacherId');
            const parsedTeacher = teacherStr != null && teacherStr !== '' ? Number(teacherStr) : NaN;
            this.teacherRouteId = Number.isFinite(parsedTeacher) ? parsedTeacher : null;
            const catStr = params.get('categoryId');
            const parsed = catStr != null && catStr !== '' ? Number(catStr) : NaN;
            this.campusCategoryRouteId = Number.isFinite(parsed) ? parsed : null;


            if (this.campusCategoryRouteId != null) {
                this.campusName = 'Campus category';
            } else if (this.campusId) {
                const words = this.campusId.split('-');
                this.campusName = words.map((w) => w.charAt(0).toUpperCase() + w.slice(1)).join(' ');
            } else {
                this.campusName = 'Main Organization';
            }

            if (!this.teacherRouteId) {
                this.teacherName = 'Classroom';
            }

            this.initCharts();
        });

        /**
         * Each dashboard section loads independently and renders as soon as its API returns.
         * ADA summary no longer blocks growth KPIs, campus chart, or schools summary.
         */
        this.districtContext
            .initialize()
            .pipe(
                takeUntil(this.destroy$),
                switchMap(() =>
                    combineLatest([
                        this.districtContext.selection$,
                        this.districtContext.growthFilters$,
                        this.route.paramMap,
                    ]).pipe(
                        distinctUntilChanged(
                            ([a, fa, pa], [b, fb, pb]) =>
                                a.districtId === b.districtId &&
                                a.academicYearId === b.academicYearId &&
                                a.quarterCode === b.quarterCode &&
                                areGrowthFiltersEqual(fa, fb) &&
                                fa.specialEducation === fb.specialEducation &&
                                fa.economicDisadvantage === fb.economicDisadvantage &&
                                fa.emergentBilingual === fb.emergentBilingual &&
                                fa.ethnicity === fb.ethnicity &&
                                fa.testLanguage === fb.testLanguage &&
                                pa.get('id') === pb.get('id') &&
                                pa.get('categoryId') === pb.get('categoryId') &&
                                pa.get('teacherId') === pb.get('teacherId'),
                        ),
                        filter(() => this.districtContext.isGrowthContextReady()),
                        switchMap((tuple) =>
                            this.districtContext.ensureDistrictCampuses().pipe(map(() => tuple)),
                        ),
                    ),
                ),
            )
            .subscribe(([, , params]) => {
                this.metricsLoadReset$.next();
                this.loadDashboardMetrics(params);
            });
    }

    ngAfterViewInit(): void {
        this.attachCampusesChartResizeObserver();
    }

    ngOnDestroy(): void {
        this.metricsLoadReset$.next();
        this.metricsLoadReset$.complete();
        this.chartResizeObserver?.disconnect();
        this.teacherLeaderboardSub?.unsubscribe();
        this.campusStudentLeaderboardSub?.unsubscribe();
        this.districtLeaderboardSub?.unsubscribe();
        this.campusClassroomsSub?.unsubscribe();
        this.destroy$.next();
        this.destroy$.complete();
    }

    /**
     * Fires growth + attendance APIs in parallel; each section updates the view on its own response.
     */
    private loadDashboardMetrics(params: ParamMap): void {
        const routeId = params.get('id')?.toLowerCase() ?? '';
        const catStr = params.get('categoryId');
        const parsedCat = catStr != null && catStr !== '' ? Number(catStr) : NaN;
        const categoryId = Number.isFinite(parsedCat) ? parsedCat : null;
        const campusRouteId = params.get('id');
        const teacherStr = params.get('teacherId');
        const parsedTeacher = teacherStr != null && teacherStr !== '' ? Number(teacherStr) : NaN;
        const teacherRouteId = Number.isFinite(parsedTeacher) ? parsedTeacher : null;
        const isCampusRoute = categoryId == null && !!routeId;
        const isTeacherDrillDownView = isCampusRoute && teacherRouteId != null;
        const isSingleCampusView = isCampusRoute && teacherRouteId == null;
        const campusCode =
            isCampusRoute && campusRouteId
                ? this.resolveCampusCodeFromRouteParam(campusRouteId)
                : undefined;
        const body = this.buildGrowthRequest(campusRouteId, categoryId);
        const until$ = merge(this.metricsLoadReset$, this.destroy$);

        this.overallMetricsError = null;
        this.campusMetricsError = null;
        this.categoryMetricsError = null;

        if (!body) {
            this.kpiMetricsLoading = false;
            this.campusChartLoading = false;
            this.categorySummaryLoading = false;
            this.attendanceSummaryLoading = false;
            this.resetCcmrSummary();
            this.resetCcmrAcademyRanking();
            this.districtCampusGrowthRanking = [];
            return;
        }

        const filters = this.districtContext.growthFiltersPayload();
        const isDistrictHome = categoryId == null && !routeId;
        const overallBody: GrowthOverallMetricsRequest = {
            ...body,
            ...(isTeacherDrillDownView && teacherRouteId != null && campusCode
                ? { campusCode, teacherId: teacherRouteId }
                : {}),
        };

        this.kpiMetricsLoading = true;
        this.growthAnalytics
            .getOverallGrowthMetrics(overallBody)
            .pipe(
                takeUntil(until$),
                timeout({ first: 90_000 }),
                catchError(() => {
                    this.overallMetricsError = 'Could not load growth metrics.';
                    return of(null);
                }),
                finalize(() => {
                    this.kpiMetricsLoading = false;
                    this.cdr.markForCheck();
                }),
            )
            .subscribe((overall) => {
                if (overall) {
                    this.applyOverallMetrics(overall);
                } else {
                    this.clearOverallMetricsDisplay();
                }
                this.cdr.markForCheck();
            });

        if (isTeacherDrillDownView) {
            this.teacherLeaderboardSub?.unsubscribe();
            this.categoryTopTeachers = [];
            this.categoryTopGrowthLeaders = [];
            this.categoryTeachersLoading = false;
            this.categoryTeacherMetricsError = null;
            this.campusStudentLeaderboardSub?.unsubscribe();
            this.campusTopClassrooms = [];
            this.campusTopStudents = [];
            this.campusStudentsLoading = false;
            this.campusStudentsError = null;

            if (campusRouteId && !campusCode) {
                this.campusMetricsError = 'Could not resolve campus for this school.';
                this.clearCampusesOverviewChart();
                this.campusChartLoading = false;
                this.teacherTopStudentsByScore = [];
                this.teacherTopStudentsByGrowth = [];
                this.teacherStudentOverviewRows = [];
                this.teacherStudentOverviewColumns = structuredClone(STUDENT_BASE_COLUMNS);
                this.teacherStudentDiffColumnFields = [];
                this.teacherStudentListLoading = false;
            } else if (campusCode && teacherRouteId != null) {
                this.teacherName = this.resolveTeacherNameFromNavigation(teacherRouteId);
                this.campusChartLoading = true;
                this.teacherStudentListLoading = true;
                this.campusMetricsError = null;
                const scopeBody = {
                    districtId: body.districtId,
                    academicYearId: body.academicYearId,
                    quarterCode: body.quarterCode,
                    campusCode,
                    teacherId: teacherRouteId,
                    ...filters,
                };
                const byTeacherBody = this.buildStudentGrowthByTeacherRequest(
                    campusCode,
                    teacherRouteId,
                    filters,
                    body,
                );
                forkJoin({
                    chartMetrics: this.growthAnalytics
                        .getCampusTeacherStudentGrowthMetrics(scopeBody)
                        .pipe(catchError(() => of([] as TeacherStudentGrowthMetricsResponse[]))),
                    studentRecords: byTeacherBody
                        ? this.studentGrowthRecords.listByTeacher(byTeacherBody).pipe(
                              catchError(() => of([] as StudentGrowthRecordResponse[])),
                          )
                        : of([] as StudentGrowthRecordResponse[]),
                })
                    .pipe(
                        takeUntil(until$),
                        finalize(() => {
                            this.campusChartLoading = false;
                            this.teacherStudentListLoading = false;
                            this.cdr.markForCheck();
                        }),
                    )
                    .subscribe(({ chartMetrics, studentRecords }) => {
                        if (this.campusId) {
                            const code = this.resolveCampusCodeFromRouteParam(this.campusId);
                            const match = this.districtContext.campuses?.find(
                                (c) => c.campusCode === code,
                            );
                            if (match?.campusName) {
                                this.campusName = match.campusName;
                            }
                        }
                        if (!chartMetrics?.length) {
                            this.campusMetricsError =
                                this.campusMetricsError ?? 'Could not load student overview.';
                        }
                        this.applyStudentMetricsChart(chartMetrics ?? []);
                        this.syncTeacherStudentOverviewTableRows(studentRecords ?? []);
                        this.cdr.markForCheck();
                    });
            }
        } else if (isSingleCampusView) {
            if (campusRouteId && !campusCode) {
                this.campusMetricsError = 'Could not resolve campus for this school.';
                this.clearCampusesOverviewChart();
                this.campusChartLoading = false;
                this.campusTopClassrooms = [];
                this.campusTopStudents = [];
                this.campusStudentsLoading = false;
                this.campusStudentLeaderboardSub?.unsubscribe();
            } else if (campusCode) {
                this.campusChartLoading = true;
                this.growthAnalytics
                    .getCampusTeacherGrowthMetrics({
                        districtId: body.districtId,
                        academicYearId: body.academicYearId,
                        quarterCode: body.quarterCode,
                        campusCode,
                        ...filters,
                    })
                    .pipe(
                        takeUntil(until$),
                        catchError(() => {
                            this.campusMetricsError = 'Could not load classroom overview.';
                            return of(null);
                        }),
                        finalize(() => {
                            this.campusChartLoading = false;
                            this.cdr.markForCheck();
                        }),
                    )
                    .subscribe((teachers) => {
                        if (this.campusId) {
                            const code = this.resolveCampusCodeFromRouteParam(this.campusId);
                            const match = this.districtContext.campuses?.find(
                                (c) => c.campusCode === code,
                            );
                            if (match?.campusName) {
                                this.campusName = match.campusName;
                            }
                        }
                        if (teachers?.length) {
                            this.applyTeacherMetricsChart(teachers);
                        } else {
                            this.clearCampusesOverviewChart();
                        }
                        this.cdr.markForCheck();
                    });
                this.loadCampusClassroomLeaderboard(campusCode, body, until$);
                this.loadCampusStudentLeaderboard(campusCode, body, until$);
            }
            this.teacherLeaderboardSub?.unsubscribe();
            this.categoryTopTeachers = [];
            this.categoryTopGrowthLeaders = [];
            this.categoryTeachersLoading = false;
            this.categoryTeacherMetricsError = null;
        } else {
            this.campusStudentLeaderboardSub?.unsubscribe();
            this.campusTopClassrooms = [];
            this.campusTopStudents = [];
            this.campusStudentsLoading = false;
            this.campusStudentsError = null;
            this.teacherTopStudentsByScore = [];
            this.teacherTopStudentsByGrowth = [];
            this.teacherStudentOverviewRows = [];
            this.teacherStudentOverviewColumns = structuredClone(STUDENT_BASE_COLUMNS);
            this.teacherStudentDiffColumnFields = [];
            this.teacherStudentListLoading = false;
            this.campusChartLoading = true;
            this.growthAnalytics
                .getCampusGrowthMetrics(body)
                .pipe(
                    takeUntil(until$),
                    catchError(() => {
                        this.campusMetricsError = 'Could not load campus overview.';
                        return of(null);
                    }),
                    finalize(() => {
                        this.campusChartLoading = false;
                        this.cdr.markForCheck();
                    }),
                )
                .subscribe((campus) => {
                    const scopedCampus = this.filterCampusMetricsForRole(campus);
                    if (scopedCampus?.length) {
                        this.applyCampusMetricsChart(scopedCampus);
                    } else {
                        this.clearCampusesOverviewChart();
                    }
                    this.applyDistrictCampusGrowthRanking(scopedCampus);
                    this.applyCampusGrowthRanking(scopedCampus);
                    this.applyCampusMetricPairsRanking(scopedCampus);
                    if (this.isCampusCategoryView) {
                        this.loadCategoryTopLeaderboards(this.campusCategoryRouteId);
                    } else {
                        this.teacherLeaderboardSub?.unsubscribe();
                        this.categoryTopTeachers = [];
                        this.categoryTopGrowthLeaders = [];
                        this.categoryTeachersLoading = false;
                        this.categoryTeacherMetricsError = null;
                    }
                    if (isDistrictHome) {
                        this.loadDistrictHomeLeaderboards(until$);
                    } else {
                        this.districtLeaderboardSub?.unsubscribe();
                        this.districtHomeTopTeachers = [];
                        this.districtHomeTopClassrooms = [];
                        this.districtLeaderboardsLoading = false;
                        this.districtLeaderboardsError = null;
                    }
                    this.cdr.markForCheck();
                });
        }

        this.categorySummaryLoading = true;
        if (isDistrictHome || categoryId != null) {
            this.growthAnalytics
                .getCampusCategoryGrowthMetrics(body)
                .pipe(
                    takeUntil(until$),
                    catchError(() => {
                        this.categoryMetricsError = 'Could not load schools summary.';
                        return of(null);
                    }),
                    finalize(() => {
                        this.categorySummaryLoading = false;
                        this.cdr.markForCheck();
                    }),
                )
                .subscribe((categories) => {
                    if (categories != null) {
                        const scopedCategories = this.filterCategoryMetricsForRole(categories);
                        this.applyCategoryMetrics(scopedCategories);
                        if (this.campusCategoryRouteId != null && scopedCategories.length > 0) {
                            const match = scopedCategories.find(
                                (c) => c.campusCategoryId === this.campusCategoryRouteId,
                            );
                            if (match?.campusCategoryName) {
                                this.campusName = match.campusCategoryName;
                            }
                        }
                    }
                    this.cdr.markForCheck();
                });
        } else {
            this.categorySummaryLoading = false;
            this.schoolsCategorySummaryRows = [];
            this.categoryMetricsError = null;
        }

        if (isDistrictHome && this.districtContext.isAttendanceContextReady()) {
            const attendanceBody = this.districtContext.baseAttendancePayload();
            if (attendanceBody) {
                this.attendanceSummaryLoading = true;
                this.attendanceAnalytics
                    .postDistrictAdaSummary(attendanceBody)
                    .pipe(
                        takeUntil(until$),
                        catchError(() => of(null as DistrictAttendanceSummaryDto | null)),
                        finalize(() => {
                            this.attendanceSummaryLoading = false;
                            this.cdr.markForCheck();
                        }),
                    )
                    .subscribe((summary) => {
                        this.applyAttendanceSummary(summary);
                        this.cdr.markForCheck();
                    });

                this.loadCcmrSummary(attendanceBody, until$);
            } else {
                this.resetCcmrSummary();
                this.resetCcmrAcademyRanking();
            }
        } else {
            if (!isDistrictHome) {
                this.applyAttendanceSummary(null);
            }
            this.resetCcmrSummary();
            this.resetCcmrAcademyRanking();
            this.districtCampusGrowthRanking = [];
        }
    }

    /**
     * Other summary + academy ranking — overall-percentages then academy-stats (calendar month from API).
     */
    private loadCcmrSummary(
        base: { districtId: number; academicYearId: number },
        until$: Observable<unknown>,
    ): void {
        this.ccmrSummaryLoading = true;
        this.ccmrAcademyRankingLoading = true;
        this.ccmrSummaryError = null;
        this.ccmrAcademyRankingError = null;

        const thresholds = CCMR_DEFAULT_CREDIT_THRESHOLDS;
        const thresholdBody = this.ccmrAnalytics.buildThresholdPayload(
            base.districtId,
            base.academicYearId,
            thresholds,
        );

        this.dashboardAnalytics
            .postOverallPercentages({
                districtId: base.districtId,
                academicYearId: base.academicYearId,
                notLikelyCredits: thresholds.notLikelyCredits,
            })
            .pipe(
                takeUntil(until$),
                switchMap((overall) =>
                    this.loadAcademyRankingForMonth(overall, thresholdBody),
                ),
                catchError(() => {
                    this.ccmrSummaryError = 'Could not load summary metrics.';
                    return of(null);
                }),
                finalize(() => {
                    this.ccmrSummaryLoading = false;
                    this.ccmrAcademyRankingLoading = false;
                    this.cdr.markForCheck();
                }),
            )
            .subscribe((result) => {
                if (!result) {
                    this.resetCcmrSummary();
                    this.resetCcmrAcademyRanking();
                    this.cdr.markForCheck();
                    return;
                }
                this.applyOverallPercentages(result.overall);
                this.applyCcmrAcademyRanking(result.academy);
                this.cdr.markForCheck();
            });
    }

    private loadAcademyRankingForMonth(
        overall: DistrictOverallPercentagesResponse,
        thresholdBody: ReturnType<CcmrAnalyticsService['buildThresholdPayload']>,
    ): Observable<{
        overall: DistrictOverallPercentagesResponse;
        academy: CcmrAcademyStatsItemDto[];
    }> {
        const calendarMonth = overall.calendarMonth?.trim();
        if (!calendarMonth) {
            return of({ overall, academy: [] });
        }
        return this.ccmrAnalytics.postAcademyStats({ ...thresholdBody, calendarMonth }).pipe(
            map((academy) => ({ overall, academy })),
            catchError(() => {
                this.ccmrAcademyRankingError = 'Could not load academy CCMR ranking.';
                return of({ overall, academy: [] as CcmrAcademyStatsItemDto[] });
            }),
        );
    }

    private applyOverallPercentages(data: DistrictOverallPercentagesResponse): void {
        const ccmr = this.normalizeCcmrRate(data.ccmrRate);
        const grad = this.normalizeCcmrRate(data.graduationRate);
        const teachers = this.normalizeCcmrRate(data.teachers);
        this.ccmrRateDisplay = ccmr != null ? `${ccmr.toFixed(1)}%` : '—';
        this.gradRateDisplay = grad != null ? `${grad.toFixed(1)}%` : '—';
        this.teachersRateDisplay = teachers != null ? `${teachers.toFixed(1)}%` : '—';
        this.ccmrGradBarWidthPct =
            grad != null ? Math.min(100, Math.max(0, grad)) : 0;
        this.ccmrRateBarWidthPct =
            ccmr != null ? Math.min(100, Math.max(0, ccmr)) : 0;
        this.teachersBarWidthPct =
            teachers != null ? Math.min(100, Math.max(0, teachers)) : 0;
    }

    private resetCcmrSummary(): void {
        this.ccmrRateDisplay = '—';
        this.gradRateDisplay = '—';
        this.teachersRateDisplay = '—';
        this.ccmrGradBarWidthPct = 0;
        this.ccmrRateBarWidthPct = 0;
        this.teachersBarWidthPct = 0;
        this.ccmrSummaryError = null;
        this.ccmrSummaryLoading = false;
    }

    private resetCcmrAcademyRanking(): void {
        this.ccmrAcademyRanking = [];
        this.ccmrAcademyRankingError = null;
        this.ccmrAcademyRankingLoading = false;
    }

    private applyCcmrAcademyRanking(rows: CcmrAcademyStatsItemDto[] | null | undefined): void {
        if (!rows?.length) {
            this.ccmrAcademyRanking = [];
            return;
        }
        this.ccmrAcademyRanking = [...rows]
            .sort(
                (a, b) =>
                    (this.normalizeCcmrRate(b.ccmr) ?? -999999) -
                    (this.normalizeCcmrRate(a.ccmr) ?? -999999),
            )
            .slice(0, 8)
            .map((row) => ({
                school: (row.school ?? '—').trim(),
                ccmrPct: this.normalizeCcmrRate(row.ccmr),
                gradPct: this.normalizeCcmrRate(row.gradRate),
            }));
    }

    /** District home ROW 4 — reuse POST /growth/campus-metrics (no extra call). */
    private applyDistrictCampusGrowthRanking(
        campus: CampusGrowthMetricsResponse[] | null | undefined,
    ): void {
        if (!this.isDistrictHomeDashboard || !campus?.length) {
            this.districtCampusGrowthRanking = [];
            return;
        }
        this.districtCampusGrowthRanking = [...campus]
            .sort((a, b) => (b.growth ?? -999999) - (a.growth ?? -999999))
            .slice(0, 8)
            .map((r) => ({
                campusName: (r.campusName || r.campusCode || '—').trim(),
                growth: r.growth ?? null,
            }));
    }

    formatCcmrPairPct(ccmr: number | null, grad: number | null): string {
        const c = ccmr != null ? `${ccmr.toFixed(1)}%` : '—';
        const g = grad != null ? `${grad.toFixed(1)}%` : '—';
        return `${c} / ${g}`;
    }

    trackDistrictCampusGrowthRank(_index: number, row: DistrictCampusGrowthRankVm): string {
        return row.campusName;
    }

    trackCcmrAcademyRank(_index: number, row: CcmrAcademyRankVm): string {
        return row.school;
    }

    /** API may return 0–1 fractions; cards expect 0–100 percentages. */
    private normalizeCcmrRate(n: number | null | undefined): number | null {
        if (n == null || !Number.isFinite(Number(n))) {
            return null;
        }
        const v = Number(n);
        return v > 0 && v <= 1 ? v * 100 : v;
    }

    /** Display helper for teacher / campus tables. */
    formatNullablePct(n: number | null | undefined): string {
        if (n == null || !Number.isFinite(Number(n))) {
            return '—';
        }
        return `${Number(n).toFixed(1)}%`;
    }

    formatStudentScore(n: number | null | undefined): string {
        if (n == null || !Number.isFinite(Number(n))) {
            return '—';
        }
        return `${Math.round(Number(n))}%`;
    }

    get canOpenTeacherStudentOverview(): boolean {
        return this.teacherStudentOverviewRows.length > 0 && !this.teacherStudentListLoading;
    }

    get canExportTeacherStudentOverview(): boolean {
        return this.teacherStudentOverviewRows.length > 0;
    }

    /** Row accent by quarter score band — matches Students screen. */
    teacherStudentRowClass(row: StudentRow): string {
        return scoreBandRowClass(row.quarterScore);
    }

    teacherStudentQuarterDiffValue(row: StudentRow | null | undefined, field: string): number | null {
        if (!row) {
            return null;
        }
        const value = row[field];
        return typeof value === 'number' && Number.isFinite(value) ? value : null;
    }

    openTeacherStudentOverviewModal(): void {
        if (!this.canOpenTeacherStudentOverview) {
            return;
        }
        this.teacherStudentOverviewModal?.open();
    }

    exportTeacherStudentOverview(kind: 'excel' | 'print'): void {
        if (!this.canExportTeacherStudentOverview) {
            return;
        }
        const title = this.teacherStudentExportTitle();
        const cols = this.teacherStudentExportColumns();
        const rows = this.teacherStudentOverviewRows.map((row) => {
            const out: Record<string, string | number | null> = {};
            for (const col of cols) {
                const value = row[col.field];
                out[col.field] = value == null ? '' : value;
            }
            return out;
        });
        if (kind === 'excel') {
            downloadCsv(this.teacherStudentExportFilename(), cols, rows);
            return;
        }
        printTable(title, cols, rows);
    }

    private teacherStudentExportColumns(): TableExportColumn[] {
        return this.teacherStudentOverviewColumns
            .filter((col) => !col.hide)
            .map((col) => ({ field: col.field, title: col.title }));
    }

    private teacherStudentExportTitle(): string {
        const campus = this.campusName?.trim() || 'Campus';
        const teacher = this.teacherName?.trim() || 'Classroom';
        const quarterCode = this.districtContext.selection.quarterCode;
        const quarter = this.districtContext.districtQuarters.find((q) => q.quarterCode === quarterCode);
        const quarterLabel = quarter
            ? this.districtContext.quarterDisplayLabel(quarter)
            : quarterCode?.trim();
        return `${teacher} — Students — ${campus}${quarterLabel ? ` (${quarterLabel})` : ''}`;
    }

    private teacherStudentExportFilename(): string {
        const slug = (value: string) =>
            value
                .toLowerCase()
                .replace(/[^a-z0-9]+/g, '-')
                .replace(/^-+|-+$/g, '') || 'export';
        return `students-${slug(this.campusName)}-${slug(this.teacherName)}`;
    }

    private syncTeacherStudentOverviewTableRows(records: StudentGrowthRecordResponse[]): void {
        const quarterSequence = this.deriveTeacherStudentQuarterSequence(records);
        this.applyTeacherStudentOverviewColumns(quarterSequence);
        this.teacherStudentOverviewRows = records.map((record) =>
            mapStudentGrowthRecordToRow(
                record,
                this.districtContext.campuses,
                quarterSequence,
            ),
        );
    }

    private applyTeacherStudentOverviewColumns(quarterSequence?: string[] | null): void {
        const diffCols = buildQuarterDiffColumnDefs(quarterSequence);
        this.teacherStudentOverviewColumns = [...STUDENT_BASE_COLUMNS, ...diffCols];
        this.teacherStudentDiffColumnFields = diffCols.map((col) => col.field);
    }

    private deriveTeacherStudentQuarterSequence(
        records: StudentGrowthRecordResponse[],
    ): string[] | null {
        const codes = new Set<string>();
        for (const record of records) {
            const active = record.quarterCode?.trim();
            if (active) {
                codes.add(active);
            }
            for (const step of record.quarterScoreProgression ?? []) {
                const earlier = step.earlierQuarterCode?.trim();
                const later = step.laterQuarterCode?.trim();
                if (earlier) {
                    codes.add(earlier);
                }
                if (later) {
                    codes.add(later);
                }
            }
        }
        const districtOrder = this.districtContext.districtQuarters
            .map((q) => q.quarterCode?.trim())
            .filter((code): code is string => !!code);
        if (districtOrder.length >= 2) {
            const ordered = districtOrder.filter((code) => codes.has(code));
            if (ordered.length >= 2) {
                return ordered;
            }
        }
        return codes.size >= 2 ? [...codes] : null;
    }

    private buildStudentGrowthByTeacherRequest(
        campusCode: string,
        teacherId: number,
        filters: ReturnType<DistrictContextService['growthFiltersPayload']>,
        body: CampusGrowthMetricsRequest,
    ): StudentGrowthRecordsByTeacherRequest | null {
        const req: StudentGrowthRecordsByTeacherRequest = {
            districtId: body.districtId,
            academicYearId: body.academicYearId,
            quarterCode: body.quarterCode,
            campusCode,
            teacherId,
        };
        if (filters.grade?.length) {
            req.gradeCode = [...filters.grade];
        }
        if (filters.subject?.length) {
            req.subjectCode = [...filters.subject];
        }
        if (filters.specialEducation != null) {
            req.specialEducation = filters.specialEducation;
        }
        if (filters.economicDisadvantage != null) {
            req.economicDisadvantage = filters.economicDisadvantage;
        }
        if (filters.emergentBilingual != null) {
            req.emergentBilingual = filters.emergentBilingual;
        }
        if (filters.ethnicity != null) {
            req.ethnicity = filters.ethnicity;
        }
        if (filters.testLanguage != null) {
            req.testLanguage = filters.testLanguage;
        }
        return req;
    }


    private buildGrowthRequest(
        campusRouteId: string | null,
        campusCategoryId: number | null,
    ): CampusGrowthMetricsRequest | null {
        const base = this.districtContext.baseGrowthPayload();
        if (!base) {
            return null;
        }
        const filters = this.districtContext.growthFiltersPayload();
        let req: CampusGrowthMetricsRequest = { ...base, ...filters };
        if (campusCategoryId != null) {
            req = { ...req, campusCategoryId };
        } else if (campusRouteId) {
            const campusCode = this.resolveCampusCodeFromRouteParam(campusRouteId);
            if (campusCode) {
                req = { ...req, campusCode };
            }
        }
        return req;
    }

    /** Sorted campus list for “growth ranking” panel on campus-category drill-down. */
    private applyCampusGrowthRanking(campus: CampusGrowthMetricsResponse[] | null | undefined): void {
        if (!this.isCampusCategoryView || !campus?.length) {
            this.campusGrowthRanking = [];
            return;
        }
        this.campusGrowthRanking = [...campus]
            .sort((a, b) => (b.growth ?? -999999) - (a.growth ?? -999999))
            .slice(0, 12)
            .map((r) => ({
                campusName: (r.campusName || r.campusCode || '—').trim(),
                growth: r.growth,
            }));
    }

    /** Component-score ordering with paired component / growth display (CCMR-style layout, growth API data). */
    private applyCampusMetricPairsRanking(campus: CampusGrowthMetricsResponse[] | null | undefined): void {
        if (!this.isCampusCategoryView || !campus?.length) {
            this.campusMetricPairsRanking = [];
            return;
        }
        this.campusMetricPairsRanking = [...campus]
            .sort((a, b) => (b.componentScore ?? -999999) - (a.componentScore ?? -999999))
            .slice(0, 12)
            .map((r) => ({
                campusName: (r.campusName || r.campusCode || '—').trim(),
                componentScore: r.componentScore,
                growth: r.growth,
            }));
    }

    /**
     * District home — POST /api/teachers/top and POST /api/growth/top-classrooms.
     */
    private loadDistrictHomeLeaderboards(until$: Observable<unknown>): void {
        this.districtLeaderboardSub?.unsubscribe();
        const teachersBody = this.buildTopTeachersRequest(null);
        const classroomsBody = this.buildTopClassroomsRequest({});
        if (!teachersBody || !classroomsBody) {
            this.districtHomeTopTeachers = [];
            this.districtHomeTopClassrooms = [];
            this.districtLeaderboardsLoading = false;
            return;
        }

        this.districtLeaderboardsLoading = true;
        this.districtLeaderboardsError = null;

        this.districtLeaderboardSub = forkJoin({
            teachers: this.teachersService.getTopTeachers(teachersBody).pipe(
                catchError(() => of([])),
            ),
            classrooms: this.growthAnalytics.getTopClassrooms(classroomsBody).pipe(
                catchError(() => of([] as TeacherGrowthMetricsResponse[])),
            ),
        })
            .pipe(
                takeUntil(until$),
                finalize(() => {
                    this.districtLeaderboardsLoading = false;
                    this.cdr.markForCheck();
                }),
            )
            .subscribe({
                next: ({ teachers, classrooms }) => {
                    this.districtHomeTopTeachers = teachers.map((t) => this.mapTopTeacherToDistrictVm(t));
                    this.districtHomeTopClassrooms = this.mapTopClassroomsToVm(classrooms);
                    this.cdr.markForCheck();
                },
                error: () => {
                    this.districtLeaderboardsError = 'Could not load district leaderboards.';
                    this.cdr.markForCheck();
                },
            });
    }

    /**
     * Campus category — POST /api/teachers/top and POST /api/growth/top-classrooms.
     */
    private loadCategoryTopLeaderboards(campusCategoryId: number | null): void {
        this.teacherLeaderboardSub?.unsubscribe();
        const categoryCode = this.resolveCampusCategoryCode(campusCategoryId);
        const teachersBody = this.buildTopTeachersRequest(categoryCode);
        const classroomsBody = this.buildTopClassroomsRequest(
            categoryCode ? { campusCategoryCode: categoryCode } : {},
        );
        if (!teachersBody || !classroomsBody) {
            this.categoryTopTeachers = [];
            this.categoryTopGrowthLeaders = [];
            this.categoryTeachersLoading = false;
            return;
        }

        this.categoryTeachersLoading = true;
        this.categoryTeacherMetricsError = null;

        this.teacherLeaderboardSub = forkJoin({
            teachers: this.teachersService.getTopTeachers(teachersBody).pipe(
                catchError(() => of([])),
            ),
            classrooms: this.growthAnalytics.getTopClassrooms(classroomsBody).pipe(
                catchError(() => of([] as TeacherGrowthMetricsResponse[])),
            ),
        })
            .pipe(takeUntil(this.destroy$))
            .subscribe({
                next: ({ teachers, classrooms }) => {
                    this.categoryTopTeachers = teachers.map((t) => this.mapTopTeacherToCategoryVm(t));
                    this.categoryTopGrowthLeaders = this.mapTopClassroomsToCategoryVm(classrooms);
                    this.categoryTeachersLoading = false;
                    this.cdr.markForCheck();
                },
                error: () => {
                    this.categoryTeachersLoading = false;
                    this.categoryTeacherMetricsError =
                        this.categoryTeacherMetricsError ?? 'Could not load teacher leaderboards.';
                    this.cdr.markForCheck();
                },
            });
    }

    private loadCampusClassroomLeaderboard(
        campusCode: string,
        body: CampusGrowthMetricsRequest,
        until$: Observable<unknown>,
    ): void {
        this.campusClassroomsSub?.unsubscribe();
        const req = this.buildTopClassroomsRequest({ campusCode });
        if (!req) {
            this.campusTopClassrooms = [];
            return;
        }

        this.campusClassroomsSub = this.growthAnalytics
            .getTopClassrooms(req)
            .pipe(
                takeUntil(until$),
                catchError(() => of([] as TeacherGrowthMetricsResponse[])),
            )
            .subscribe((rows) => {
                this.campusTopClassrooms = rows.map((r) => ({
                    instructorName: [r.firstName, r.lastName].filter(Boolean).join(' ').trim() || '—',
                    gradeLabel: this.topClassroomGradeLabel(r),
                    growth: r.growth ?? null,
                }));
                this.cdr.markForCheck();
            });
    }

    private buildTopTeachersRequest(campusCategoryCode: string | null): TopTeachersRequest | null {
        const base = this.districtContext.baseGrowthPayload();
        if (!base) {
            return null;
        }
        const req: TopTeachersRequest = {
            districtId: base.districtId,
            academicYearId: base.academicYearId,
            top: 5,
        };
        if (campusCategoryCode) {
            req.campusCategoryCode = campusCategoryCode;
        }
        const f = this.districtContext.growthFiltersPayload();
        if (f.grade?.length) {
            req.gradeCode = [...f.grade];
        }
        if (f.subject?.length) {
            req.subjectCode = [...f.subject];
        }
        return req;
    }

    private buildTopClassroomsRequest(scope: {
        campusCategoryCode?: string;
        campusCode?: string;
    }): TopClassroomsRequest | null {
        const base = this.districtContext.baseGrowthPayload();
        if (!base) {
            return null;
        }
        const f = this.districtContext.growthFiltersPayload();
        const req: TopClassroomsRequest = {
            districtId: base.districtId,
            academicYearId: base.academicYearId,
            quarterCode: base.quarterCode,
            top: 5,
        };
        if (f.specialEducation != null) {
            req.specialEducation = f.specialEducation;
        }
        if (f.economicDisadvantage != null) {
            req.economicDisadvantage = f.economicDisadvantage;
        }
        if (f.emergentBilingual != null) {
            req.emergentBilingual = f.emergentBilingual;
        }
        if (f.ethnicity != null) {
            req.ethnicity = f.ethnicity;
        }
        if (f.testLanguage != null) {
            req.testLanguage = f.testLanguage;
        }
        if (f.grade?.length) {
            req.gradeCode = [...f.grade];
        }
        if (f.subject?.length) {
            req.subjectCode = [...f.subject];
        }
        if (scope.campusCategoryCode) {
            req.campusCategoryCode = scope.campusCategoryCode;
        }
        if (scope.campusCode) {
            req.campusCode = scope.campusCode;
        }
        return req;
    }

    private buildTopStudentsRequest(campusCode: string): TopStudentsRequest | null {
        const base = this.districtContext.baseGrowthPayload();
        if (!base) {
            return null;
        }
        const f = this.districtContext.growthFiltersPayload();
        const req: TopStudentsRequest = {
            districtId: base.districtId,
            academicYearId: base.academicYearId,
            quarterCode: base.quarterCode,
            campusCode,
            top: 5,
        };
        if (f.specialEducation != null) {
            req.specialEducation = f.specialEducation;
        }
        if (f.economicDisadvantage != null) {
            req.economicDisadvantage = f.economicDisadvantage;
        }
        if (f.emergentBilingual != null) {
            req.emergentBilingual = f.emergentBilingual;
        }
        if (f.ethnicity != null) {
            req.ethnicity = f.ethnicity;
        }
        if (f.testLanguage != null) {
            req.testLanguage = f.testLanguage;
        }
        if (f.grade?.length) {
            req.gradeCode = [...f.grade];
        }
        if (f.subject?.length) {
            req.subjectCode = [...f.subject];
        }
        return req;
    }

    private resolveCampusCategoryCode(campusCategoryId: number | null): string | null {
        if (campusCategoryId == null) {
            return null;
        }
        const cat = this.districtContext.campusCategories.find(
            (c) => c.campusCategoryId === campusCategoryId,
        );
        return cat?.categoryCode?.trim() || null;
    }

    private mapTopClassroomsToVm(rows: TeacherGrowthMetricsResponse[]): DistrictTopClassroomVm[] {
        return rows.map((r) => ({
            instructorName: [r.firstName, r.lastName].filter(Boolean).join(' ').trim() || '—',
            gradeLabel: this.topClassroomGradeLabel(r),
            growth: r.growth ?? null,
        }));
    }

    private mapTopClassroomsToCategoryVm(rows: TeacherGrowthMetricsResponse[]): CategoryGrowthLeaderVm[] {
        return rows.map((r) => ({
            campusName: '—',
            instructorName: [r.firstName, r.lastName].filter(Boolean).join(' ').trim() || '—',
            growth: r.growth ?? 0,
            gradeLabel: this.topClassroomGradeLabel(r),
        }));
    }

    private topClassroomGradeLabel(row: TeacherGrowthMetricsResponse): string {
        const grade = row.grade?.trim();
        return grade || '—';
    }

    private mapTopTeacherToDistrictVm(t: TopTeacherItemDto): DistrictTopTeacherVm {
        return {
            rank: t.rank,
            name: this.topTeacherDisplayName(t),
            subjectLabel: this.topTeacherSubjectLabel(t),
            summativeScore: t.summativeScore ?? null,
        };
    }

    private mapTopTeacherToCategoryVm(t: TopTeacherItemDto): CategoryTeacherLeaderVm {
        return {
            teacherId: t.teacherId ?? 0,
            name: this.topTeacherDisplayName(t),
            subjectLabel: this.topTeacherSubjectLabel(t),
            componentScore: t.summativeScore ?? 0,
            growth: 0,
        };
    }

    private topTeacherDisplayName(t: TopTeacherItemDto): string {
        return (
            t.teacherName?.trim() ||
            [t.firstName, t.lastName].filter(Boolean).join(' ').trim() ||
            '—'
        );
    }

    private topTeacherSubjectLabel(t: TopTeacherItemDto): string {
        const subject = t.subject?.trim();
        return subject || '—';
    }

    private resolveGradeCodeForStudentApi(): string {
        const fromFilter = this.districtContext.growthFilters.grades[0];
        if (fromFilter) {
            return fromFilter;
        }
        return this.districtContext.grades[0]?.gradeCode ?? '';
    }

    private resolveSubjectCodeForStudentApi(): string {
        const fromFilter = this.districtContext.growthFilters.subjects[0];
        if (fromFilter) {
            return fromFilter;
        }
        return this.districtContext.subjects[0]?.subjectCode ?? '';
    }

    private loadCampusStudentLeaderboard(
        campusCode: string,
        _body: CampusGrowthMetricsRequest,
        until$: Observable<unknown>,
    ): void {
        this.campusStudentLeaderboardSub?.unsubscribe();
        const req = this.buildTopStudentsRequest(campusCode);
        if (!req) {
            this.campusTopStudents = [];
            this.campusStudentsLoading = false;
            this.campusStudentsError = null;
            return;
        }

        this.campusStudentsLoading = true;
        this.campusStudentsError = null;
        this.campusStudentLeaderboardSub = this.growthAnalytics
            .getTopStudents(req)
            .pipe(
                takeUntil(until$),
                catchError(() => {
                    this.campusStudentsError = 'Could not load top students.';
                    return of(null);
                }),
                finalize(() => {
                    this.campusStudentsLoading = false;
                    this.cdr.markForCheck();
                }),
            )
            .subscribe((rows) => {
                if (!rows?.length) {
                    this.campusTopStudents = [];
                    return;
                }
                this.campusTopStudents = rows.map((r) => ({
                    studentName: r.studentName?.trim() || '—',
                    grade: r.grade ?? undefined,
                    componentScore: r.componentScore ?? null,
                    growth: r.growth ?? null,
                }));
                this.cdr.markForCheck();
            });
    }

    /** Match route segment (slug or code) to loaded campuses for optional `campusCode` on the API. */
    private resolveCampusCodeFromRouteParam(routeId: string): string | undefined {
        const list = this.districtContext.campuses;
        if (!list?.length) {
            return undefined;
        }
        const id = routeId.toLowerCase();
        const byCode = list.find((c) => c.campusCode.toLowerCase() === id);
        if (byCode) {
            return byCode.campusCode;
        }
        const dashed = id.replace(/-/g, ' ');
        const byName = list.find(
            (c) =>
                c.campusName.toLowerCase() === dashed ||
                c.campusName.toLowerCase().replace(/[^a-z0-9]+/g, '-') === id,
        );
        return byName?.campusCode;
    }

    /** Slug for `/dashboard/campus/:id` — matches sidebar `campusRouteSlug`. */
    private campusRouteSlugForCode(campusCode: string, campusName?: string): string {
        const list = this.districtContext.campuses;
        const match = list?.find((c) => c.campusCode.toLowerCase() === campusCode.toLowerCase());
        const label = match?.campusName?.trim() || campusName?.trim() || match?.campusCode || campusCode;
        return label
            .toLowerCase()
            .replace(/[^a-z0-9]+/g, '-')
            .replace(/^-+|-+$/g, '');
    }

    private navigateToCampusFromChart(dataPointIndex: number): void {
        const payload = this.lastCampusChartPayload;
        const idx = dataPointIndex - this.chartBarLeftPad;
        if (!payload || payload.isTeacherChart || payload.isStudentChart || idx < 0) {
            return;
        }
        const code = payload.campusCodes[idx];
        const name = payload.campusNames[idx];
        if (!code && !name) {
            return;
        }
        const slug = code
            ? this.campusRouteSlugForCode(code, name)
            : (name ?? '')
                  .toLowerCase()
                  .replace(/[^a-z0-9]+/g, '-')
                  .replace(/^-+|-+$/g, '');
        if (!slug) {
            return;
        }
        void this.router.navigate(['/dashboard/campus', slug]);
    }

    private navigateToTeacherFromChart(dataPointIndex: number): void {
        const payload = this.lastCampusChartPayload;
        const idx = dataPointIndex - this.chartBarLeftPad;
        if (!payload?.isTeacherChart || idx < 0 || !this.campusId) {
            return;
        }
        const teacherId = payload.teacherIds?.[idx];
        if (!teacherId) {
            return;
        }
        const teacherName = payload.campusNames[idx]?.trim();
        if (teacherName) {
            this.cacheTeacherDisplayName(this.campusId, teacherId, teacherName);
        }
        void this.router.navigate(['/dashboard/campus', this.campusId, 'teacher', teacherId], {
            state: teacherName ? { teacherName } : undefined,
        });
    }

    private teacherNameCacheKey(campusRouteId: string, teacherId: number): string {
        return `growth-teacher-name:${campusRouteId}:${teacherId}`;
    }

    private cacheTeacherDisplayName(
        campusRouteId: string | null,
        teacherId: number,
        teacherName: string,
    ): void {
        if (!campusRouteId || !teacherName.trim()) {
            return;
        }
        try {
            sessionStorage.setItem(
                this.teacherNameCacheKey(campusRouteId, teacherId),
                teacherName.trim(),
            );
        } catch {
            /* ignore quota */
        }
    }

    private resolveTeacherNameFromNavigation(teacherId: number): string {
        const fromState = history.state?.['teacherName'];
        if (typeof fromState === 'string' && fromState.trim()) {
            return fromState.trim();
        }
        if (this.campusId) {
            try {
                const cached = sessionStorage.getItem(
                    this.teacherNameCacheKey(this.campusId, teacherId),
                );
                if (cached?.trim()) {
                    return cached.trim();
                }
            } catch {
                /* ignore */
            }
        }
        return 'Classroom';
    }

    /** Maps API `data` to KPI cards: cs → component score, growth, app/meet/master. */
    private applyOverallMetrics(m: GrowthOverallMetricsResponse): void {
        const fmt = (n: number): string =>
            Number.isFinite(n) ? Number(n).toFixed(1) : '—';
        this.overallComponentScore = fmt(m.cs);
        this.overallGrowth = fmt(m.growth);
        this.overallApp = fmt(m.app);
        this.overallMeet = fmt(m.meet);
        this.overallMaster = fmt(m.master);
        this.overallCsGrade = m.csGrade?.trim() || null;
        this.overallGrowthGrade = m.growthGrade?.trim() || null;
        this.gradesByCategory = this.sortGradesByCategory(
            this.filterGradesByCategoryForRole(m.gradesByCategory ?? []),
        );
        this.syncMetricBarWidthsFromValues();
    }

    private filterCampusMetricsForRole(
        rows: CampusGrowthMetricsResponse[] | null | undefined,
    ): CampusGrowthMetricsResponse[] {
        if (!rows?.length) {
            return [];
        }
        const campusId = this.auth.scopedCampusId();
        if (!this.auth.isPrincipalRole() || campusId == null) {
            return rows;
        }
        return rows.filter((r) => r.campusId === campusId);
    }

    private filterCategoryMetricsForRole(
        rows: CampusCategoryGrowthMetricsResponse[],
    ): CampusCategoryGrowthMetricsResponse[] {
        if (!rows.length) {
            return rows;
        }
        const scope = this.districtContext.roleScopePayload();
        const categoryId = scope.campusCategoryId;
        if (!this.auth.isPrincipalRole() || categoryId == null) {
            return rows;
        }
        return rows.filter((r) => r.campusCategoryId === categoryId);
    }

    private filterGradesByCategoryForRole(
        rows: GrowthOverallGradeByCategory[],
    ): GrowthOverallGradeByCategory[] {
        if (!rows.length) {
            return rows;
        }
        const scope = this.districtContext.roleScopePayload();
        const categoryId = scope.campusCategoryId;
        if (!this.auth.isPrincipalRole() || categoryId == null) {
            return rows;
        }
        return rows.filter((r) => r.campusCategoryId === categoryId);
    }

    private clearOverallMetricsDisplay(): void {
        this.overallComponentScore = '—';
        this.overallGrowth = '—';
        this.overallApp = '—';
        this.overallMeet = '—';
        this.overallMaster = '—';
        this.overallCsGrade = null;
        this.overallGrowthGrade = null;
        this.gradesByCategory = [];
        this.syncMetricBarWidthsFromValues();
    }

    private sortGradesByCategory(
        rows: GrowthOverallGradeByCategory[],
    ): GrowthOverallGradeByCategory[] {
        const order: Record<string, number> = { ES: 0, ELEM: 0, MS: 1, MID: 1, HS: 2 };
        return [...rows].sort((a, b) => {
            const ao = order[a.categoryCode?.toUpperCase() ?? ''] ?? 50;
            const bo = order[b.categoryCode?.toUpperCase() ?? ''] ?? 50;
            if (ao !== bo) {
                return ao - bo;
            }
            return (a.categoryName || '').localeCompare(b.categoryName || '', undefined, {
                sensitivity: 'base',
            });
        });
    }

    /** Letter-grade color for KPI / schools-summary displays. */
    gradeLetterClass(grade: string | null | undefined): string {
        const g = (grade ?? '').trim().toUpperCase();
        if (g === 'A') {
            return 'text-emerald-600 dark:text-emerald-400';
        }
        if (g === 'B') {
            return 'text-sky-600 dark:text-sky-400';
        }
        if (g === 'C') {
            return 'text-amber-600 dark:text-amber-400';
        }
        if (g === 'D') {
            return 'text-orange-600 dark:text-orange-400';
        }
        if (g === 'F' || g === 'N') {
            return 'text-red-600 dark:text-red-400';
        }
        return 'text-slate-400 dark:text-slate-500';
    }

    categoryCsGrade(campusCategoryId: number): string | null {
        return (
            this.gradesByCategory.find((g) => g.campusCategoryId === campusCategoryId)?.csGrade ??
            null
        );
    }

    categoryGrowthGrade(campusCategoryId: number): string | null {
        return (
            this.gradesByCategory.find((g) => g.campusCategoryId === campusCategoryId)
                ?.growthGrade ?? null
        );
    }

    trackGradeByCategory(_index: number, row: GrowthOverallGradeByCategory): number {
        return row.campusCategoryId;
    }

    /**
     * Attendance card KPI + sparkline — POST /campus-attendance/ada-summary.
     * `averageAdaPct` drives the big "%" number; `allAda` (chronological monthly avg)
     * drives the sparkline so the chart matches the live district data.
     */
    private applyAttendanceSummary(s: DistrictAttendanceSummaryDto | null): void {
        this.lastAttendanceSummary = s;
        if (!s) {
            this.attendancePct = '—';
            return;
        }
        const ada = Number(s.averageAdaPct);
        this.attendancePct = Number.isFinite(ada) ? ada.toFixed(1) : '—';

        const series = (s.allAda ?? [])
            .map((v) => Number(v))
            .filter((v) => Number.isFinite(v))
            .map((v) => Number(v.toFixed(1)));
        if (series.length && this.attendanceChart) {
            const yRange = this.attendanceYAxisRange(series);
            this.attendanceChart = {
                ...this.attendanceChart,
                series: [{ name: 'Attendance', data: series }],
                labels: series.map((_, i) => String(i + 1)),
                yaxis: {
                    ...this.attendanceChart.yaxis,
                    ...yRange,
                },
            };
        }
    }

    private attendanceYAxisRange(series: number[]): { min: number; max: number } {
        const min = Math.min(...series);
        const max = Math.max(...series);
        if (!Number.isFinite(min) || !Number.isFinite(max)) {
            return { min: 80, max: 100 };
        }
        if (min === max) {
            return {
                min: Math.max(0, Math.floor(min - 2)),
                max: Math.min(100, Math.ceil(max + 2)),
            };
        }
        const padding = Math.max(1, (max - min) * 0.25);
        return {
            min: Math.max(0, Math.floor(min - padding)),
            max: Math.min(100, Math.ceil(max + padding)),
        };
    }

    /** Schools summary card — POST /growth/campus-category-metrics. */
    private applyCategoryMetrics(rows: CampusCategoryGrowthMetricsResponse[]): void {
        const sorted = [...rows].sort((a, b) =>
            (a.campusCategoryName || '').localeCompare(b.campusCategoryName || '', undefined, {
                sensitivity: 'base',
            }),
        );
        this.schoolsCategorySummaryRows = sorted.map((r) => {
            const cs = r.componentScore != null && Number.isFinite(r.componentScore) ? r.componentScore : 0;
            const gr = r.growth != null && Number.isFinite(r.growth) ? r.growth : 0;
            return {
                campusCategoryId: r.campusCategoryId,
                label: (r.campusCategoryName || '—').toUpperCase(),
                componentPct: cs,
                growthPct: gr,
                barWidthPct: Math.min(100, Math.max(0, cs)),
            };
        });
    }

    trackSchoolCategoryRow(_index: number, row: SchoolsCategorySummaryRowVm): number {
        return row.campusCategoryId;
    }

    private formatTeacherDisplayName(t: TeacherGrowthMetricsResponse): string {
        return [t.firstName, t.lastName].filter(Boolean).join(' ').trim() || '—';
    }

    /** Classroom overview grouped bars — POST /growth/campus-teacher-metrics on single-campus drill-down. */
    private applyTeacherMetricsChart(rows: TeacherGrowthMetricsResponse[]): void {
        if (!rows.length) {
            this.clearCampusesOverviewChart();
            return;
        }
        const sorted = [...rows].sort((a, b) => {
            const ln = (t: TeacherGrowthMetricsResponse) => (t.lastName ?? '').trim();
            const fn = (t: TeacherGrowthMetricsResponse) => (t.firstName ?? '').trim();
            const byLast = ln(a).localeCompare(ln(b), undefined, { sensitivity: 'base' });
            if (byLast !== 0) {
                return byLast;
            }
            return fn(a).localeCompare(fn(b), undefined, { sensitivity: 'base' });
        });
        this.lastCampusChartPayload = {
            categories: sorted.map((r) => this.formatTeacherDisplayName(r)),
            componentScores: sorted.map((r) =>
                r.componentScore != null && Number.isFinite(r.componentScore) ? r.componentScore : 0,
            ),
            growthVals: sorted.map((r) =>
                r.growth != null && Number.isFinite(r.growth) ? r.growth : 0,
            ),
            campusNames: sorted.map((r) => this.formatTeacherDisplayName(r)),
            campusCodes: [],
            teacherIds: sorted.map((r) => r.teacherId),
            isTeacherChart: true,
        };
        this.lastChartLayoutKey = '';
        this.renderCampusesOverviewChart();
        queueMicrotask(() => this.attachCampusesChartResizeObserver());
    }

    /** Student overview bars — POST /api/growth/campus-teacher-student-metrics. */
    private applyStudentMetricsChart(rows: TeacherStudentGrowthMetricsResponse[]): void {
        const aggregated = this.aggregateTeacherStudentRows(rows);
        if (!aggregated.length) {
            this.clearCampusesOverviewChart();
            this.teacherTopStudentsByScore = [];
            this.teacherTopStudentsByGrowth = [];
            return;
        }
        const sorted = [...aggregated].sort((a, b) =>
            a.studentName.localeCompare(b.studentName, undefined, { sensitivity: 'base' }),
        );
        this.teacherTopStudentsByScore = [...aggregated]
            .sort((a, b) => b.componentScore - a.componentScore)
            .slice(0, 5);
        this.teacherTopStudentsByGrowth = [...aggregated]
            .sort((a, b) => b.growth - a.growth)
            .slice(0, 5);
        this.lastCampusChartPayload = {
            categories: sorted.map((r) => r.studentName?.trim() || '—'),
            componentScores: sorted.map((r) => r.componentScore),
            growthVals: sorted.map((r) => r.growth),
            campusNames: sorted.map((r) => r.studentName?.trim() || '—'),
            campusCodes: [],
            isStudentChart: true,
        };
        this.lastChartLayoutKey = '';
        this.renderCampusesOverviewChart();
        queueMicrotask(() => this.attachCampusesChartResizeObserver());
    }

    /** One row per student when API returns multiple grade/subject rows for the same name. */
    private aggregateTeacherStudentRows(
        rows: TeacherStudentGrowthMetricsResponse[],
    ): TeacherStudentLeaderVm[] {
        const byStudent = new Map<
            string,
            { studentName: string; sumCs: number; sumGr: number; count: number }
        >();
        for (const row of rows) {
            const studentName = (row.studentName ?? '').trim() || '—';
            const cs = Number(row.componentScore);
            const gr = Number(row.growth);
            if (!Number.isFinite(cs) || !Number.isFinite(gr)) {
                continue;
            }
            const current = byStudent.get(studentName) ?? {
                studentName,
                sumCs: 0,
                sumGr: 0,
                count: 0,
            };
            current.sumCs += cs;
            current.sumGr += gr;
            current.count += 1;
            byStudent.set(studentName, current);
        }
        return [...byStudent.values()].map(({ studentName, sumCs, sumGr, count }) => ({
            studentName,
            componentScore: Number((sumCs / count).toFixed(1)),
            growth: Number((sumGr / count).toFixed(1)),
        }));
    }

    /** Campuses overview grouped bars — x-axis uses `campusCode` from POST /growth/campus-metrics. */
    private clearCampusesOverviewChart(): void {
        this.campusesOverviewChart = null;
        this.lastCampusChartPayload = null;
        this.lastChartLayoutKey = '';
        this.chartBarLeftPad = 0;
        this.useCampusesChartHorizontalScroll = false;
        this.campusesOverviewChartScrollWidth = 0;
    }

    private applyCampusMetricsChart(rows: CampusGrowthMetricsResponse[]): void {
        if (!rows.length) {
            this.clearCampusesOverviewChart();
            return;
        }
        const sorted = [...rows].sort((a, b) =>
            (a.campusCode || '').localeCompare(b.campusCode || '', undefined, { sensitivity: 'base' }),
        );
        this.lastCampusChartPayload = {
            categories: sorted.map((r) => r.campusCode || '—'),
            componentScores: sorted.map((r) =>
                r.componentScore != null && Number.isFinite(r.componentScore) ? r.componentScore : 0,
            ),
            growthVals: sorted.map((r) =>
                r.growth != null && Number.isFinite(r.growth) ? r.growth : 0,
            ),
            campusNames: sorted.map((r) => r.campusName?.trim() || r.campusCode || ''),
            campusCodes: sorted.map((r) => r.campusCode || ''),
            isTeacherChart: false,
        };
        this.lastChartLayoutKey = '';
        this.renderCampusesOverviewChart();
        queueMicrotask(() => this.attachCampusesChartResizeObserver());
    }

    /**
     * Fixed bar width + spacing. Full-width chart with centered bars when they fit;
     * horizontal scroll when crowded.
     */
    private computeCampusesChartLayout(n: number, containerWidthPx: number): {
        chartWidth: number | '100%';
        columnWidthPct: number;
        useScroll: boolean;
        scrollWidth: number;
        slotPx: number;
        leftPad: number;
        rightPad: number;
    } {
        const pad = GrowthOverviewPageComponent.CAMPUS_CHART_EDGE_PADDING_PX;
        const slot = GrowthOverviewPageComponent.CAMPUS_SLOT_PX;
        const groupPx = GrowthOverviewPageComponent.CAMPUS_BAR_GROUP_PX;
        const container =
            containerWidthPx > 0
                ? containerWidthPx
                : GrowthOverviewPageComponent.CAMPUS_CHART_DEFAULT_CONTAINER_PX;

        const columnWidthPct = Math.round((groupPx * 100) / slot);
        const naturalWidth = pad + Math.max(n, 1) * slot;

        if (naturalWidth > container) {
            return {
                chartWidth: naturalWidth,
                columnWidthPct,
                useScroll: true,
                scrollWidth: naturalWidth,
                slotPx: slot,
                leftPad: 0,
                rightPad: 0,
            };
        }

        const fitSlots = Math.max(n, Math.floor(Math.max(container - pad, slot) / slot));
        const extra = Math.max(0, fitSlots - n);
        const leftPad = Math.floor(extra / 2);
        const rightPad = extra - leftPad;

        return {
            chartWidth: '100%',
            columnWidthPct,
            useScroll: false,
            scrollWidth: 0,
            slotPx: slot,
            leftPad,
            rightPad,
        };
    }

    private chartLabelMaxChars(slotPx: number): number {
        return Math.max(6, Math.floor(slotPx / GrowthOverviewPageComponent.CHART_LABEL_CHAR_PX) - 1);
    }

    private truncateChartLabel(text: string, maxChars: number): string {
        const label = String(text ?? '').trim();
        if (label.length <= maxChars) {
            return label;
        }
        return `${label.slice(0, Math.max(1, maxChars - 3)).trimEnd()}...`;
    }

    private attachCampusesChartResizeObserver(): void {
        const el = this.campusesChartContainer?.nativeElement;
        if (!el || !this.lastCampusChartPayload) {
            return;
        }

        this.chartResizeObserver?.disconnect();
        this.chartResizeObserver = new ResizeObserver((entries) => {
            const w = Math.round(entries[0]?.contentRect.width ?? 0);
            if (w > 0 && Math.abs(w - this.chartContainerWidthPx) >= 16) {
                this.chartContainerWidthPx = w;
                this.renderCampusesOverviewChart();
            }
        });
        this.chartResizeObserver.observe(el);

        const initialW = Math.round(el.getBoundingClientRect().width);
        if (initialW > 0 && initialW !== this.chartContainerWidthPx) {
            this.chartContainerWidthPx = initialW;
            this.renderCampusesOverviewChart();
        }
    }

    private renderCampusesOverviewChart(): void {
        const payload = this.lastCampusChartPayload;
        if (!payload) {
            return;
        }
        const isTeacherChart = !!payload.isTeacherChart;
        const isStudentChart = !!payload.isStudentChart;
        const n = payload.categories.length;
        const layout = this.computeCampusesChartLayout(n, this.chartContainerWidthPx);
        const layoutKey = `${this.chartContainerWidthPx}|${n}|${layout.useScroll}|${layout.leftPad}|${layout.rightPad}|${layout.columnWidthPct}|${isTeacherChart ? 1 : 0}|${isStudentChart ? 1 : 0}`;
        if (layoutKey === this.lastChartLayoutKey && this.campusesOverviewChart) {
            return;
        }
        this.lastChartLayoutKey = layoutKey;
        this.useCampusesChartHorizontalScroll = layout.useScroll;
        this.campusesOverviewChartScrollWidth = layout.scrollWidth;
        this.chartBarLeftPad = layout.leftPad;

        const blankCats = (count: number) => Array.from({ length: count }, () => '');
        const blankVals = (count: number) =>
            Array.from({ length: count }, () => null as number | null);
        const categories = [
            ...blankCats(layout.leftPad),
            ...payload.categories,
            ...blankCats(layout.rightPad),
        ];
        const componentScores: Array<number | null> = [
            ...blankVals(layout.leftPad),
            ...payload.componentScores,
            ...blankVals(layout.rightPad),
        ];
        const growthVals: Array<number | null> = [
            ...blankVals(layout.leftPad),
            ...payload.growthVals,
            ...blankVals(layout.rightPad),
        ];
        const campusNames = [
            ...blankCats(layout.leftPad),
            ...payload.campusNames,
            ...blankCats(layout.rightPad),
        ];

        this.campusesOverviewChart = this.buildCampusesOverviewChartConfig(
            categories,
            componentScores,
            growthVals,
            campusNames,
            layout,
            isTeacherChart,
            isStudentChart,
        );
        this.cdr.markForCheck();
    }

    /** Apex grouped bar chart shared by API-driven campus metrics. */
    private buildCampusesOverviewChartConfig(
        categories: string[],
        componentScores: Array<number | null>,
        growthVals: Array<number | null>,
        campusTooltipNames: string[],
        layout: {
            chartWidth: number | '100%';
            columnWidthPct: number;
            slotPx: number;
        },
        isTeacherChart = false,
        isStudentChart = false,
    ): any {
        const categoriesSafe = categories.map((c) => (c == null ? '' : String(c).trim()));
        const namesSafe =
            campusTooltipNames.length === categories.length
                ? campusTooltipNames.map((n, i) =>
                      n == null ? categoriesSafe[i] : String(n).trim() || categoriesSafe[i],
                  )
                : categoriesSafe.map((c, i) => {
                      const n = campusTooltipNames[i];
                      return n == null ? c : String(n).trim() || c;
                  });
        const chartFont = GrowthOverviewPageComponent.CHART_FONT;
        const nameLabelMaxChars = this.chartLabelMaxChars(layout.slotPx);
        const useNameLabels = isTeacherChart || isStudentChart;

        const component = this;

        return {
            chart: {
                type: 'bar',
                toolbar: { show: false },
                width: layout.chartWidth,
                height: 360,
                fontFamily: chartFont,
                parentHeightOffset: 0,
                offsetX: 0,
                offsetY: 0,
                events: isTeacherChart
                    ? {
                          click: (
                              _event: MouseEvent,
                              _chartContext: unknown,
                              config: { dataPointIndex?: number },
                          ) => {
                              const idx = config?.dataPointIndex;
                              if (idx != null && idx >= 0) {
                                  component.navigateToTeacherFromChart(idx);
                              }
                          },
                      }
                    : isStudentChart
                      ? {}
                      : {
                            click: (
                                _event: MouseEvent,
                                _chartContext: unknown,
                                config: { dataPointIndex?: number },
                            ) => {
                                const idx = config?.dataPointIndex;
                                if (idx != null && idx >= 0) {
                                    component.navigateToCampusFromChart(idx);
                                }
                            },
                        },
            },
            colors: ['#004b80', '#56a7d6'],
            dataLabels: {
                enabled: true,
                formatter: function (val: number) {
                    if (val == null || !Number.isFinite(Number(val))) {
                        return '';
                    }
                    return `${Number(val)}%`;
                },
                offsetY: -20,
                style: {
                    fontSize: '10px',
                    colors: ['#304758'],
                },
            },
            plotOptions: {
                bar: {
                    horizontal: false,
                    columnWidth: `${layout.columnWidthPct}%`,
                    dataLabels: { position: 'top' },
                },
            },
            stroke: {
                show: false,
            },
            grid: {
                padding: {
                    top: 12,
                    right: 12,
                    bottom: 4,
                    left: 12,
                },
            },
            series: [
                { name: 'STAARComponent Score', data: componentScores },
                { name: 'Growth', data: growthVals },
            ],
            xaxis: {
                categories: categoriesSafe,
                axisBorder: { show: true },
                axisTicks: { show: true },
                tooltip: { enabled: false },
                labels: useNameLabels
                    ? {
                          rotate: 0,
                          rotateAlways: false,
                          hideOverlappingLabels: false,
                          trim: false,
                          formatter: (value: string) =>
                              value
                                  ? this.truncateChartLabel(value, nameLabelMaxChars)
                                  : '',
                          style: {
                              fontSize: '10px',
                              fontWeight: 500,
                              fontFamily: chartFont,
                              colors: GrowthOverviewPageComponent.CHART_LABEL_COLOR,
                          },
                      }
                    : {
                          rotate: 0,
                          rotateAlways: false,
                          hideOverlappingLabels: false,
                          trim: false,
                          formatter: (value: string) => value || '',
                          style: { fontSize: '11px', fontWeight: 600 },
                      },
            },
            yaxis: {
                title: { text: '' },
                min: 0,
                max: 100,
                tickAmount: 5,
                labels: {
                    formatter: (value: number) => Math.round(value).toString(),
                },
            },
            tooltip: {
                shared: true,
                intersect: false,
                followCursor: true,
                x: { show: false },
                marker: { show: false },
                custom: (opts: any) => {
                    const i = opts?.dataPointIndex;
                    if (i == null || i < 0 || i >= categoriesSafe.length) {
                        return '';
                    }
                    if (!categoriesSafe[i]) {
                        return '';
                    }
                    const series: number[][] = Array.isArray(opts?.series) ? opts.series : [];
                    const rawName = (namesSafe[i] ?? '').trim();
                    const titleText = rawName
                        ? this.escapeHtmlForTooltip(rawName)
                        : this.escapeHtmlForTooltip(categoriesSafe[i] ?? '');
                    const cs = series[0]?.[i];
                    const gr = series[1]?.[i];
                    const csStr =
                        cs == null || !Number.isFinite(cs) ? '—' : Number(cs).toFixed(1) + ' %';
                    const grStr =
                        gr == null || !Number.isFinite(gr) ? '—' : Number(gr).toFixed(1) + ' %';
                    return `<div class="rounded-md border border-slate-200 bg-white px-3 py-2 text-xs shadow-lg dark:border-slate-600 dark:bg-[#1b2e4b]">
                        <div class="font-semibold text-slate-900 dark:text-white max-w-[280px] whitespace-normal leading-snug">${titleText}</div>
                        <div class="mt-2 space-y-1 text-slate-700 dark:text-slate-200">
                          <div><span class="text-[#004b80] font-medium">STAAR Component Score</span> — ${csStr}</div>
                          <div><span class="text-[#56a7d6] font-medium">Growth</span> — ${grStr}</div>
                        </div>
                      </div>`;
                },
            },
            legend: {
                position: 'bottom',
                horizontalAlign: 'center',
            },
        };
    }

    private escapeHtmlForTooltip(text: string): string {
        return String(text)
            .replace(/&/g, '&amp;')
            .replace(/</g, '&lt;')
            .replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;');
    }

    async initStore() {
        this.storeData
            .select((d) => d.index)
            .subscribe((d) => {
                const hasChangeTheme = this.store?.theme !== d?.theme;
                const hasChangeLayout = this.store?.layout !== d?.layout;
                const hasChangeMenu = this.store?.menu !== d?.menu;
                const hasChangeSidebar = this.store?.sidebar !== d?.sidebar;

                this.store = d;

                if (hasChangeTheme || hasChangeLayout || hasChangeMenu || hasChangeSidebar) {
                    if (this.isLoading || hasChangeTheme) {
                        this.initCharts();
                    } else {
                        setTimeout(() => {
                            this.initCharts();
                        }, 300);
                    }
                }
            });
    }

    /** Progress bar widths from KPI value strings. */
    private syncMetricBarWidthsFromValues(): void {
        const pct = (s: string): number => {
            const n = parseFloat(String(s).replace(/[^\d.-]/g, ''));
            if (!Number.isFinite(n)) return 0;
            return Math.max(0, Math.min(100, n));
        };
        this.componentScoreWidth = pct(this.overallComponentScore);
        this.growthWidth = pct(this.overallGrowth);
        this.appWidth = pct(this.overallApp);
        this.meetWidth = pct(this.overallMeet);
        this.masterWidth = pct(this.overallMaster);
    }

    initCharts() {
        const isDark = this.store.theme === 'dark' || this.store.isDarkMode ? true : false;
        const isRtl = this.store.rtlClass === 'rtl' ? true : false;
        this.syncMetricBarWidthsFromValues();

        /* Campuses overview chart is driven only by applyCampusMetricsChart (API). */

        this.attendanceChart = {
            chart: {
                parentHeightOffset: 0,
                type: 'area',
                toolbar: { show: false },
                height: 170,
                sparkline: { enabled: true },
            },
            dataLabels: {
                enabled: false,
            },
            stroke: {
                curve: 'smooth',
                width: 2,
            },
            colors: isDark ? ['#00ab55'] : ['#00ab55'],
            labels: ['1', '2', '3', '4', '5', '6', '7', '8', '9', '10'],
            xaxis: {
                labels: { show: false },
                axisBorder: { show: false },
                axisTicks: { show: false },
                tooltip: { enabled: false },
            },
            yaxis: {
                min: 80,
                max: 100,
                show: false,
            },
            grid: {
                padding: { top: 6, right: 0, bottom: 0, left: 0 },
            },
            fill: {
                opacity: 1,
                type: 'gradient',
                gradient: {
                    type: 'vertical',
                    shadeIntensity: 1,
                    inverseColors: !1,
                    opacityFrom: 0.22,
                    opacityTo: 0.08,
                    stops: [0, 100],
                },
            },
            tooltip: {
                x: { show: false },
            },
            series: [{
                name: 'Attendance',
                data: [],
            }],
        };


        /**
         * Theme/layout changes recreate `attendanceChart` from defaults above; replay the most
         * recent API summary so the live series + KPI don't get wiped (no re-fetch happens
         * because district/year didn't change).
         */
        if (this.lastAttendanceSummary) {
            this.applyAttendanceSummary(this.lastAttendanceSummary);
        }
    }

}
