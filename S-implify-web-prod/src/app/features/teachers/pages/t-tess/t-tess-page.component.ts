import { CommonModule } from '@angular/common';
import { ChangeDetectorRef, Component, DestroyRef, OnInit } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Subject, forkJoin, of } from 'rxjs';
import { catchError, distinctUntilChanged, finalize, startWith, switchMap, tap } from 'rxjs/operators';
import { DistrictContextService } from '../../../../core/services/district-context.service';
import { TeacherAssessmentService } from '../../../../core/services/teacher-assessment.service';
import { downloadCsv, printTable } from '../../../../core/utils/table-export.util';
import { scoreBandRowClass } from '../../../../core/utils/score-band-row-class.util';
import type {
    DistrictContextSelection,
    Subject as SubjectOption,
    TeacherAssessmentRecordResponse,
    TeacherAssessmentRecordsQuery,
} from '../../../../core/models/simplify-api.model';
import { FiltersService } from '../../../../core/services/filters.service';
import { SharedModule } from '../../../../shared/shared.module';

/** Filters sent to GET /teacher-assessment/records. */
export interface TtessFilters {
    gradeCode: string | null;
    subjectCode: string | null;
    averageScoreMin: number | null;
    averageScoreMax: number | null;
}

const EMPTY_TTESS_FILTERS: TtessFilters = {
    gradeCode: null,
    subjectCode: null,
    averageScoreMin: null,
    averageScoreMax: null,
};

/** Row shape for ng-datatable on the T-TESS screen. */
export interface TtessTeacherRow {
    staffFirstName: string;
    staffLastName: string;
    subject: string;
    gradeLevel: string;
    appraiserFirstName: string;
    appraiserLastName: string;
    walkthrough1: number | null;
    walkthrough2: number | null;
    walkthrough3: number | null;
    walkthrough4: number | null;
    observation1: number | null;
    observation2: number | null;
    average: number | null;
    growth: number | null;
}

@Component({
    selector: 'app-t-tess-page',
    templateUrl: './t-tess-page.component.html',
    standalone: true,
    imports: [CommonModule, FormsModule, SharedModule],
})
export class TtessPageComponent implements OnInit {
    /** One API page = one screen of rows (matches table density). */
    serverPageSize = 10;
    readonly pageSizeOptions = [10, 20, 50, 100];

    rows: TtessTeacherRow[] = [];
    totalCount = 0;
    growthQuarterCode: string | null = null;
    loading = false;
    exportBusy = false;
    exportError: string | null = null;
    loadError: string | null = null;
    filterError: string | null = null;
    filterOptionsLoading = false;
    filterSubjects: SubjectOption[] = [];
    filtersDraft: TtessFilters = { ...EMPTY_TTESS_FILTERS };
    appliedFilters: TtessFilters = { ...EMPTY_TTESS_FILTERS };
    /** Bound to average min/max number inputs; ngModel may yield number or empty string. */
    averageScoreMinInput: number | string | null = null;
    averageScoreMaxInput: number | string | null = null;
    /** Client-side filter for visible table rows. */
    tableSearch = '';
    /** 0-based offset sent to GET /teacher-assessment/records. */
    currentOffset = 0;

    cols: Array<{
        field: keyof TtessTeacherRow;
        title: string;
        hide?: boolean;
        type?: string;
    }> = [
        { field: 'staffFirstName', title: 'Staff First Name' },
        { field: 'staffLastName', title: 'Staff Last Name' },
        { field: 'subject', title: 'Subject' },
        { field: 'gradeLevel', title: 'Grade Level' },
        { field: 'appraiserFirstName', title: 'Appraiser First Name' },
        { field: 'appraiserLastName', title: 'Appraiser Last Name' },
        { field: 'walkthrough1', title: 'Walkthrough 1', type: 'number' },
        { field: 'walkthrough2', title: 'Walkthrough 2', type: 'number' },
        { field: 'walkthrough3', title: 'Walkthrough 3', type: 'number' },
        { field: 'walkthrough4', title: 'Observation 1', type: 'number' },
        { field: 'observation1', title: 'Observation 2', type: 'number' },
        { field: 'observation2', title: 'Summative', type: 'number' },
        { field: 'average', title: 'Average', type: 'number' },
        { field: 'growth', title: 'Growth', type: 'number' },
    ];

    /** Row accent by average score band (≤63 red, 64–74 yellow, >74 green). */
    readonly averageRowClass = (row: TtessTeacherRow): string => scoreBandRowClass(row.average);

    private readonly pageRequest$ = new Subject<number>();

    constructor(
        readonly districtContext: DistrictContextService,
        private filters: FiltersService,
        private teacherAssessment: TeacherAssessmentService,
        private destroyRef: DestroyRef,
        private cdr: ChangeDetectorRef,
    ) {}

    ngOnInit(): void {
        this.districtContext.selection$
            .pipe(
                distinctUntilChanged(
                    (a, b) =>
                        a.districtId === b.districtId &&
                        Number(a.academicYearId) === Number(b.academicYearId),
                ),
                tap((selection) => {
                    this.currentOffset = 0;
                    this.tableSearch = '';
                    this.resetFilters();
                    if (selection.districtId == null || selection.academicYearId == null) {
                        this.resetRows();
                    }
                }),
                switchMap((selection) => {
                    if (selection.districtId == null || selection.academicYearId == null) {
                        return of(null);
                    }
                    this.loadFilterOptions();
                    return this.pageRequest$.pipe(
                        startWith(0),
                        switchMap((offset) => {
                            const query = this.buildRecordsQueryForSelection(selection, offset);
                            if (!query) {
                                this.resetRows();
                                return of(null);
                            }
                            this.loading = true;
                            this.loadError = null;
                            this.currentOffset = offset;
                            this.cdr.markForCheck();
                            return this.teacherAssessment.listRecords(query).pipe(
                                catchError(() => {
                                    this.loadError = 'Could not load teacher assessment records.';
                                    return of(null);
                                }),
                                finalize(() => {
                                    this.loading = false;
                                    this.cdr.markForCheck();
                                }),
                            );
                        }),
                    );
                }),
                takeUntilDestroyed(this.destroyRef),
            )
            .subscribe((page) => {
                if (!page) {
                    if (this.loadError) {
                        this.rows = [];
                        this.totalCount = 0;
                    }
                    return;
                }
                this.rows = page.records.map((r) => this.mapRecordToRow(r));
                this.totalCount = page.totalCount;
                this.growthQuarterCode = page.growthQuarterCode ?? null;
                this.cdr.markForCheck();
            });
    }

    get hasActiveFilters(): boolean {
        const f = this.appliedFilters;
        return (
            f.gradeCode != null ||
            f.subjectCode != null ||
            f.averageScoreMin != null ||
            f.averageScoreMax != null
        );
    }

    get canClearFilters(): boolean {
        return (
            this.hasActiveFilters ||
            this.filtersDraft.gradeCode != null ||
            this.filtersDraft.subjectCode != null ||
            this.hasAverageDraftInput(this.averageScoreMinInput) ||
            this.hasAverageDraftInput(this.averageScoreMaxInput)
        );
    }

    get activeFilterChips(): Array<{ id: 'grade' | 'subject' | 'average'; label: string }> {
        const chips: Array<{ id: 'grade' | 'subject' | 'average'; label: string }> = [];
        const f = this.appliedFilters;

        if (f.gradeCode) {
            const grade = this.districtContext.grades.find((g) => g.gradeCode === f.gradeCode);
            chips.push({
                id: 'grade',
                label: `Grade: ${grade?.gradeName || grade?.gradeCode || f.gradeCode}`,
            });
        }

        if (f.subjectCode) {
            const subject = this.filterSubjects.find((s) => s.subjectCode === f.subjectCode);
            chips.push({
                id: 'subject',
                label: `Subject: ${subject?.subjectName || subject?.subjectCode || f.subjectCode}`,
            });
        }

        if (f.averageScoreMin != null || f.averageScoreMax != null) {
            let range = 'Average: ';
            if (f.averageScoreMin != null && f.averageScoreMax != null) {
                range += `${f.averageScoreMin} – ${f.averageScoreMax}`;
            } else if (f.averageScoreMin != null) {
                range += `≥ ${f.averageScoreMin}`;
            } else {
                range += `≤ ${f.averageScoreMax}`;
            }
            chips.push({ id: 'average', label: range });
        }

        return chips;
    }

    removeFilterChip(id: 'grade' | 'subject' | 'average'): void {
        if (id === 'grade') {
            this.filtersDraft.gradeCode = null;
        } else if (id === 'subject') {
            this.filtersDraft.subjectCode = null;
        } else {
            this.averageScoreMinInput = null;
            this.averageScoreMaxInput = null;
        }
        this.applyFilters();
    }

    applyFilters(): void {
        this.filterError = null;
        const averageScoreMin = this.parseAverageInput(this.averageScoreMinInput);
        const averageScoreMax = this.parseAverageInput(this.averageScoreMaxInput);
        if (this.hasAverageDraftInput(this.averageScoreMinInput) && averageScoreMin == null) {
            this.filterError = 'Enter a valid minimum average score.';
            this.cdr.markForCheck();
            return;
        }
        if (this.hasAverageDraftInput(this.averageScoreMaxInput) && averageScoreMax == null) {
            this.filterError = 'Enter a valid maximum average score.';
            this.cdr.markForCheck();
            return;
        }
        if (
            averageScoreMin != null &&
            averageScoreMax != null &&
            averageScoreMin > averageScoreMax
        ) {
            this.filterError = 'Minimum average score cannot exceed maximum.';
            this.cdr.markForCheck();
            return;
        }
        this.filtersDraft = {
            gradeCode: this.filtersDraft.gradeCode,
            subjectCode: this.filtersDraft.subjectCode,
            averageScoreMin,
            averageScoreMax,
        };
        this.appliedFilters = { ...this.filtersDraft };
        this.requestPage(0);
    }

    clearFilters(): void {
        this.filterError = null;
        this.filtersDraft = { ...EMPTY_TTESS_FILTERS };
        this.appliedFilters = { ...EMPTY_TTESS_FILTERS };
        this.averageScoreMinInput = null;
        this.averageScoreMaxInput = null;
        if (this.districtContext.isAttendanceContextReady()) {
            this.requestPage(0);
        }
        this.cdr.markForCheck();
    }

    private loadFilterOptions(): void {
        const districtId = this.districtContext.selection.districtId;
        if (districtId == null) {
            this.filterSubjects = [];
            return;
        }
        this.filterOptionsLoading = true;
        this.cdr.markForCheck();
        forkJoin([
            this.districtContext.ensureGrades(),
            this.filters.listSubjects({ activeOnly: false }).pipe(
                catchError(() => of<SubjectOption[]>([])),
            ),
        ])
            .pipe(
                tap(([, subjects]) => {
                    this.filterSubjects = subjects;
                }),
                finalize(() => {
                    this.filterOptionsLoading = false;
                    this.cdr.markForCheck();
                }),
                takeUntilDestroyed(this.destroyRef),
            )
            .subscribe();
    }

    get totalServerPages(): number {
        if (this.totalCount <= 0) {
            return 0;
        }
        return Math.ceil(this.totalCount / this.serverPageSize);
    }

    get currentServerPage(): number {
        return Math.floor(this.currentOffset / this.serverPageSize) + 1;
    }

    get rangeStart(): number {
        return this.totalCount === 0 ? 0 : this.currentOffset + 1;
    }

    get rangeEnd(): number {
        return Math.min(this.currentOffset + this.rows.length, this.totalCount);
    }

    get canGoPrev(): boolean {
        return !this.loading && this.currentOffset > 0;
    }

    get canGoFirst(): boolean {
        return this.canGoPrev;
    }

    get canGoNext(): boolean {
        return !this.loading && this.currentOffset + this.serverPageSize < this.totalCount;
    }

    get canGoLast(): boolean {
        return this.canGoNext;
    }

    get visiblePageNumbers(): number[] {
        const total = this.totalServerPages;
        if (total <= 0) {
            return [];
        }
        const windowSize = 5;
        let start = Math.max(1, this.currentServerPage - Math.floor(windowSize / 2));
        let end = Math.min(total, start + windowSize - 1);
        start = Math.max(1, end - windowSize + 1);
        return Array.from({ length: end - start + 1 }, (_, i) => start + i);
    }

    firstServerPage(): void {
        if (!this.canGoFirst) {
            return;
        }
        this.requestPage(0);
    }

    prevServerPage(): void {
        if (!this.canGoPrev) {
            return;
        }
        this.requestPage(Math.max(0, this.currentOffset - this.serverPageSize));
    }

    nextServerPage(): void {
        if (!this.canGoNext) {
            return;
        }
        this.requestPage(this.currentOffset + this.serverPageSize);
    }

    lastServerPage(): void {
        if (!this.canGoLast) {
            return;
        }
        const lastOffset = Math.max(0, (this.totalServerPages - 1) * this.serverPageSize);
        this.requestPage(lastOffset);
    }

    goToServerPage(page: number): void {
        if (this.loading || page < 1 || page > this.totalServerPages || page === this.currentServerPage) {
            return;
        }
        this.requestPage((page - 1) * this.serverPageSize);
    }

    onPageSizeChange(raw: number | string): void {
        const size = Number(raw);
        if (!Number.isFinite(size) || size < 1 || size === this.serverPageSize) {
            return;
        }
        this.serverPageSize = size;
        this.requestPage(0);
    }

    updateColumn(_col: (typeof this.cols)[number]): void {
        this.cols = [...this.cols];
    }

    exportTable(type: 'csv' | 'print'): void {
        if (!this.districtContext.isAttendanceContextReady() || this.totalCount === 0 || this.exportBusy) {
            return;
        }
        const base = this.districtContext.baseAttendancePayload();
        if (!base) {
            return;
        }
        const queryBase = this.buildRecordsQueryBase();
        if (!queryBase) {
            return;
        }
        this.exportBusy = true;
        this.exportError = null;
        this.cdr.markForCheck();
        this.teacherAssessment
            .listAllRecords(queryBase)
            .pipe(
                catchError(() => {
                    this.exportError = 'Could not export teacher records.';
                    return of(null);
                }),
                finalize(() => {
                    this.exportBusy = false;
                    this.cdr.markForCheck();
                }),
                takeUntilDestroyed(this.destroyRef),
            )
            .subscribe((result) => {
                if (!result) {
                    return;
                }
                const exportRows = result.records.map((r) => this.mapRecordToRow(r));
                const title = this.exportTitle();
                const cols = this.cols.map((c) => ({ field: c.field, title: c.title, hide: c.hide }));
                if (type === 'csv') {
                    downloadCsv(this.exportFilename(), cols, exportRows);
                } else {
                    printTable(title, cols, exportRows);
                }
            });
    }

    get canExport(): boolean {
        return (
            this.districtContext.isAttendanceContextReady() &&
            this.totalCount > 0 &&
            !this.exportBusy &&
            !this.loading
        );
    }

    private exportTitle(): string {
        const district = this.districtContext.districts.find(
            (d) => d.districtId === this.districtContext.selection.districtId,
        );
        const year = this.districtContext.academicYears.find(
            (y) => y.academicYearId === this.districtContext.selection.academicYearId,
        );
        const districtLabel = district?.districtName ?? district?.districtCode ?? 'District';
        const yearLabel = year?.yearLabel ?? 'School year';
        return `T-TESS — ${districtLabel} (${yearLabel})`;
    }

    private exportFilename(): string {
        return this.exportTitle()
            .toLowerCase()
            .replace(/[^\w]+/g, '-')
            .replace(/-+/g, '-')
            .replace(/^-|-$/g, '');
    }

    private requestPage(offset: number): void {
        this.pageRequest$.next(offset);
    }

    private resetFilters(): void {
        this.filterError = null;
        this.filtersDraft = { ...EMPTY_TTESS_FILTERS };
        this.appliedFilters = { ...EMPTY_TTESS_FILTERS };
        this.averageScoreMinInput = null;
        this.averageScoreMaxInput = null;
    }

    private buildRecordsQuery(offset: number): TeacherAssessmentRecordsQuery | null {
        return this.buildRecordsQueryForSelection(this.districtContext.selection, offset);
    }

    /** Uses the selection snapshot from the active context stream (avoids stale academicYearId). */
    private buildRecordsQueryForSelection(
        selection: DistrictContextSelection,
        offset: number,
    ): TeacherAssessmentRecordsQuery | null {
        const districtId = selection.districtId;
        const academicYearId = selection.academicYearId;
        if (districtId == null || academicYearId == null) {
            return null;
        }
        const f = this.appliedFilters;
        return {
            districtId,
            academicYearId,
            offset,
            limit: this.serverPageSize,
            gradeCode: f.gradeCode,
            subjectCode: f.subjectCode,
            averageScoreMin: f.averageScoreMin,
            averageScoreMax: f.averageScoreMax,
        };
    }

    private buildRecordsQueryBase(): Omit<TeacherAssessmentRecordsQuery, 'offset' | 'limit'> | null {
        const query = this.buildRecordsQueryForSelection(this.districtContext.selection, 0);
        if (!query) {
            return null;
        }
        const { offset: _offset, limit: _limit, ...base } = query;
        return base;
    }

    private hasAverageDraftInput(raw: number | string | null | undefined): boolean {
        if (raw == null) {
            return false;
        }
        if (typeof raw === 'number') {
            return Number.isFinite(raw);
        }
        return String(raw).trim() !== '';
    }

    private parseAverageInput(raw: number | string | null | undefined): number | null {
        if (raw == null) {
            return null;
        }
        if (typeof raw === 'number') {
            return Number.isFinite(raw) ? raw : null;
        }
        const trimmed = String(raw).trim();
        if (!trimmed) {
            return null;
        }
        const value = Number(trimmed);
        return Number.isFinite(value) ? value : null;
    }

    private resetRows(): void {
        this.rows = [];
        this.totalCount = 0;
        this.growthQuarterCode = null;
        this.loadError = null;
        this.currentOffset = 0;
    }

    private mapRecordToRow(r: TeacherAssessmentRecordResponse): TtessTeacherRow {
        return {
            staffFirstName: (r.teacherFirstName ?? '').trim(),
            staffLastName: (r.teacherLastName ?? '').trim(),
            subject: (r.subjects ?? '').trim(),
            gradeLevel: (r.grade ?? '').trim(),
            appraiserFirstName: (r.appraiserFirstName ?? '').trim(),
            appraiserLastName: (r.appraiserLastName ?? '').trim(),
            walkthrough1: r.walkthrough1Score ?? null,
            walkthrough2: r.walkthrough2Score ?? null,
            walkthrough3: r.walkthrough3Score ?? null,
            walkthrough4: r.observation1Score ?? r.walkthrough4Score ?? null,
            observation1: r.observation2Score ?? r.observation1Score ?? null,
            observation2: r.summativeScore ?? r.observation2Score ?? null,
            average: r.averageScore ?? null,
            growth: r.growth ?? null,
        };
    }
}
