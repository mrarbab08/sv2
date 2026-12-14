import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable, of } from 'rxjs';
import { map, switchMap } from 'rxjs/operators';
import { environment } from '../../../environments/environment';
import type {
    AcademicYear,
    AcademicYearRequest,
    ApiResponse,
    Campus,
    CampusCategory,
    CampusCategoryRequest,
    CampusGradeItemDto,
    CampusGradeRequest,
    CampusGradesSyncRequest,
    CampusRequest,
    District,
    DistrictAcademy,
    DistrictAcademyRequest,
    DistrictQuarter,
    DistrictQuarterRequest,
    DistrictRequest,
    DistrictSubjectDto,
    DistrictSubjectsRequest,
    Grade,
    GradeRequest,
    State,
    StateRequest,
    Subject,
    SubjectRequest,
} from '../models/simplify-api.model';

/**
 * Admin CRUD for reference data (Swagger: States, Districts, Authentication register).
 */
@Injectable({ providedIn: 'root' })
export class AdminSetupsService {
    private readonly base = environment.apiUrl;

    constructor(private http: HttpClient) {}

    listStates(activeOnly = false): Observable<State[]> {
                const params = new HttpParams().set('activeOnly', String(activeOnly));
        return this.http
            .get<ApiResponse<State[]>>(`${this.base}/states`, { params })
            .pipe(map((r) => r.data ?? []));
    }

    getState(id: number): Observable<State> {
                return this.http
            .get<ApiResponse<State>>(`${this.base}/states/${id}`)
            .pipe(map((r) => r.data as State));
    }

    createState(body: StateRequest): Observable<State> {
                return this.http
            .post<ApiResponse<State>>(`${this.base}/states`, body)
            .pipe(map((r) => r.data as State));
    }

    updateState(id: number, body: StateRequest): Observable<State> {
                return this.http
            .put<ApiResponse<State>>(`${this.base}/states/${id}`, body)
            .pipe(map((r) => r.data as State));
    }

    listDistricts(options?: { stateId?: number; activeOnly?: boolean }): Observable<District[]> {
                let params = new HttpParams().set('activeOnly', String(options?.activeOnly ?? false));
        if (options?.stateId != null) {
            params = params.set('stateId', String(options.stateId));
        }
        return this.http
            .get<ApiResponse<District[]>>(`${this.base}/districts`, { params })
            .pipe(map((r) => r.data ?? []));
    }

    getDistrict(id: number): Observable<District> {
                return this.http
            .get<ApiResponse<District>>(`${this.base}/districts/${id}`)
            .pipe(map((r) => r.data as District));
    }

    createDistrict(body: DistrictRequest): Observable<District> {
                return this.http
            .post<ApiResponse<District>>(`${this.base}/districts`, body)
            .pipe(map((r) => r.data as District));
    }

    updateDistrict(id: number, body: DistrictRequest): Observable<District> {
                return this.http
            .put<ApiResponse<District>>(`${this.base}/districts/${id}`, body)
            .pipe(map((r) => r.data as District));
    }

    listDistrictQuarters(options?: {
        districtId?: number;
        academicYearId?: number;
        activeOnly?: boolean;
    }): Observable<DistrictQuarter[]> {
                let params = new HttpParams().set('activeOnly', String(options?.activeOnly ?? false));
        if (options?.districtId != null) {
            params = params.set('districtId', String(options.districtId));
        }
        if (options?.academicYearId != null) {
            params = params.set('academicYearId', String(options.academicYearId));
        }
        return this.http
            .get<ApiResponse<DistrictQuarter[]>>(`${this.base}/district-quarters`, { params })
            .pipe(map((r) => r.data ?? []));
    }

    createDistrictQuarter(body: DistrictQuarterRequest): Observable<DistrictQuarter> {
                return this.http
            .post<ApiResponse<DistrictQuarter>>(`${this.base}/district-quarters`, body)
            .pipe(map((r) => r.data as DistrictQuarter));
    }

    updateDistrictQuarter(id: number, body: DistrictQuarterRequest): Observable<DistrictQuarter> {
                return this.http
            .put<ApiResponse<DistrictQuarter>>(`${this.base}/district-quarters/${id}`, body)
            .pipe(map((r) => r.data as DistrictQuarter));
    }

    listDistrictAcademies(options?: { districtId?: number; activeOnly?: boolean }): Observable<DistrictAcademy[]> {
                let params = new HttpParams().set('activeOnly', String(options?.activeOnly ?? false));
        if (options?.districtId != null) {
            params = params.set('districtId', String(options.districtId));
        }
        return this.http
            .get<ApiResponse<DistrictAcademy[]>>(`${this.base}/district-academies`, { params })
            .pipe(map((r) => r.data ?? []));
    }

    createDistrictAcademy(body: DistrictAcademyRequest): Observable<DistrictAcademy> {
                return this.http
            .post<ApiResponse<DistrictAcademy>>(`${this.base}/district-academies`, body)
            .pipe(map((r) => r.data as DistrictAcademy));
    }

    updateDistrictAcademy(id: number, body: DistrictAcademyRequest): Observable<DistrictAcademy> {
                return this.http
            .put<ApiResponse<DistrictAcademy>>(`${this.base}/district-academies/${id}`, body)
            .pipe(map((r) => r.data as DistrictAcademy));
    }

    listGrades(activeOnly = false): Observable<Grade[]> {
                const params = new HttpParams().set('activeOnly', String(activeOnly));
        return this.http
            .get<ApiResponse<Grade[]>>(`${this.base}/grades`, { params })
            .pipe(map((r) => r.data ?? []));
    }

    createGrade(body: GradeRequest): Observable<Grade> {
                return this.http
            .post<ApiResponse<Grade>>(`${this.base}/grades`, body)
            .pipe(map((r) => r.data as Grade));
    }

    updateGrade(id: number, body: GradeRequest): Observable<Grade> {
                return this.http
            .put<ApiResponse<Grade>>(`${this.base}/grades/${id}`, body)
            .pipe(map((r) => r.data as Grade));
    }

    listCampusCategories(activeOnly = false): Observable<CampusCategory[]> {
                const params = new HttpParams().set('activeOnly', String(activeOnly));
        return this.http
            .get<ApiResponse<CampusCategory[]>>(`${this.base}/campus-categories`, { params })
            .pipe(map((r) => r.data ?? []));
    }

    createCampusCategory(body: CampusCategoryRequest): Observable<CampusCategory> {
                return this.http
            .post<ApiResponse<CampusCategory>>(`${this.base}/campus-categories`, body)
            .pipe(map((r) => r.data as CampusCategory));
    }

    updateCampusCategory(id: number, body: CampusCategoryRequest): Observable<CampusCategory> {
                return this.http
            .put<ApiResponse<CampusCategory>>(`${this.base}/campus-categories/${id}`, body)
            .pipe(map((r) => r.data as CampusCategory));
    }

    listCampuses(options?: { districtId?: number; activeOnly?: boolean }): Observable<Campus[]> {
                let params = new HttpParams().set('activeOnly', String(options?.activeOnly ?? false));
        if (options?.districtId != null) {
            params = params.set('districtId', String(options.districtId));
        }
        return this.http
            .get<ApiResponse<Campus[]>>(`${this.base}/campuses`, { params })
            .pipe(map((r) => r.data ?? []));
    }

    createCampus(body: CampusRequest): Observable<Campus> {
                return this.http
            .post<ApiResponse<Campus>>(`${this.base}/campuses`, body)
            .pipe(map((r) => r.data as Campus));
    }

    updateCampus(id: number, body: CampusRequest): Observable<Campus> {
                return this.http
            .put<ApiResponse<Campus>>(`${this.base}/campuses/${id}`, body)
            .pipe(map((r) => r.data as Campus));
    }

    listAcademicYears(activeOnly = false): Observable<AcademicYear[]> {
                const params = new HttpParams().set('activeOnly', String(activeOnly));
        return this.http
            .get<ApiResponse<AcademicYear[]>>(`${this.base}/academic-years`, { params })
            .pipe(map((r) => r.data ?? []));
    }

    createAcademicYear(body: AcademicYearRequest): Observable<AcademicYear> {
                return this.http
            .post<ApiResponse<AcademicYear>>(`${this.base}/academic-years`, body)
            .pipe(map((r) => r.data as AcademicYear));
    }

    updateAcademicYear(id: number, body: AcademicYearRequest): Observable<AcademicYear> {
                return this.http
            .put<ApiResponse<AcademicYear>>(`${this.base}/academic-years/${id}`, body)
            .pipe(map((r) => r.data as AcademicYear));
    }

    listSubjects(options?: { activeOnly?: boolean }): Observable<Subject[]> {
        const activeOnly = options?.activeOnly ?? false;
                const params = new HttpParams().set('activeOnly', String(activeOnly));
        return this.http
            .get<ApiResponse<Subject[]>>(`${this.base}/subjects`, { params })
            .pipe(map((r) => r.data ?? []));
    }

    getSubject(id: number): Observable<Subject> {
                return this.http
            .get<ApiResponse<Subject>>(`${this.base}/subjects/${id}`)
            .pipe(map((r) => r.data as Subject));
    }

    createSubject(body: SubjectRequest): Observable<Subject> {
                return this.http
            .post<ApiResponse<Subject>>(`${this.base}/subjects`, body)
            .pipe(map((r) => r.data as Subject));
    }

    updateSubject(id: number, body: SubjectRequest): Observable<Subject> {
                return this.http
            .put<ApiResponse<Subject>>(`${this.base}/subjects/${id}`, body)
            .pipe(map((r) => r.data as Subject));
    }

    deleteSubject(id: number): Observable<void> {
                return this.http
            .delete<ApiResponse<unknown>>(`${this.base}/subjects/${id}`)
            .pipe(map(() => undefined));
    }

    /** GET /api/district-subjects — subjects associated with a district. */
    listDistrictSubjects(districtId: number): Observable<DistrictSubjectDto[]> {
                const params = new HttpParams().set('districtId', String(districtId));
        return this.http
            .get<ApiResponse<DistrictSubjectDto[]>>(`${this.base}/district-subjects`, { params })
            .pipe(map((r) => r.data ?? []));
    }

    /** PUT /api/district-subjects/sync — replace all subject associations for a district. */
    syncDistrictSubjects(body: DistrictSubjectsRequest): Observable<DistrictSubjectDto[]> {
                return this.http
            .put<ApiResponse<unknown>>(`${this.base}/district-subjects/sync`, body)
            .pipe(switchMap(() => this.listDistrictSubjects(body.districtId)));
    }

    listCampusGrades(options?: {
        districtId?: number;
        campusId?: number;
        activeOnly?: boolean;
    }): Observable<CampusGradeItemDto[]> {
                if (options?.districtId == null && options?.campusId == null) {
            return of([]);
        }
        let params = new HttpParams().set('activeOnly', String(options?.activeOnly ?? false));
        if (options?.districtId != null) {
            params = params.set('districtId', String(options.districtId));
        }
        if (options?.campusId != null) {
            params = params.set('campusId', String(options.campusId));
        }
        return this.http
            .get<ApiResponse<CampusGradeItemDto[]>>(`${this.base}/campus-grades`, { params })
            .pipe(map((r) => r.data ?? []));
    }

    createCampusGrade(body: CampusGradeRequest): Observable<CampusGradeItemDto> {
                return this.http
            .post<ApiResponse<CampusGradeItemDto>>(`${this.base}/campus-grades`, body)
            .pipe(map((r) => r.data as CampusGradeItemDto));
    }

    updateCampusGrade(id: number, body: CampusGradeRequest): Observable<CampusGradeItemDto> {
                return this.http
            .put<ApiResponse<CampusGradeItemDto>>(`${this.base}/campus-grades/${id}`, body)
            .pipe(map((r) => r.data as CampusGradeItemDto));
    }

    /** PUT /api/campus-grades/sync — replace all grade associations for a campus. */
    syncCampusGrades(body: CampusGradesSyncRequest): Observable<CampusGradeItemDto[]> {
                return this.http
            .put<ApiResponse<unknown>>(`${this.base}/campus-grades/sync`, body)
            .pipe(
                switchMap(() =>
                    this.listCampusGrades({
                        districtId: body.districtId,
                        campusId: body.campusId,
                    }),
                ),
            );
    }
}
