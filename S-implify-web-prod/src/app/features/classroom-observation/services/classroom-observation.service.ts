import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable, map } from 'rxjs';
import { environment } from '../../../../environments/environment';
import type {
    Observation,
    ObservationAnalytics,
    ObservationCampus,
    ObservationRequest,
    ObservationTeacher,
    ObservationTemplate,
    TeacherObservationAnalytics,
} from '../models/classroom-observation.model';

interface ApiEnvelope<T> {
    statusCode: number;
    message: string;
    data: T;
}

export interface ObservationListParams {
    districtId: number;
    academicYearId: number;
    quarterCode: string;
    campusId?: number | null;
    teacherId?: number | null;
    status?: string | null;
    from?: string | null;
    to?: string | null;
}

@Injectable({ providedIn: 'root' })
export class ClassroomObservationService {
    private readonly http = inject(HttpClient);
    private readonly api = environment.apiUrl;

    templates(): Observable<ObservationTemplate[]> {
        return this.http
            .get<ApiEnvelope<ObservationTemplate[]>>(`${this.api}/observations/templates`)
            .pipe(map((r) => r.data));
    }

    template(id: number): Observable<ObservationTemplate> {
        return this.http
            .get<ApiEnvelope<ObservationTemplate>>(`${this.api}/observations/templates/${id}`)
            .pipe(map((r) => r.data));
    }

    teachers(districtId: number): Observable<ObservationTeacher[]> {
        const params = new HttpParams().set('districtId', String(districtId));
        return this.http
            .get<ApiEnvelope<ObservationTeacher[]>>(`${this.api}/observations/teachers`, { params })
            .pipe(map((r) => r.data));
    }

    campuses(districtId: number): Observable<ObservationCampus[]> {
        const params = new HttpParams().set('districtId', String(districtId)).set('activeOnly', 'true');
        return this.http
            .get<ApiEnvelope<ObservationCampus[]>>(`${this.api}/campuses`, { params })
            .pipe(map((r) => r.data));
    }

    list(p: ObservationListParams): Observable<Observation[]> {
        let params = new HttpParams()
            .set('districtId', String(p.districtId))
            .set('academicYearId', String(p.academicYearId))
            .set('quarterCode', p.quarterCode);
        if (p.campusId != null) params = params.set('campusId', String(p.campusId));
        if (p.teacherId != null) params = params.set('teacherId', String(p.teacherId));
        if (p.status) params = params.set('status', p.status);
        if (p.from) params = params.set('from', p.from);
        if (p.to) params = params.set('to', p.to);
        return this.http
            .get<ApiEnvelope<Observation[]>>(`${this.api}/observations`, { params })
            .pipe(map((r) => r.data));
    }

    get(id: number): Observable<Observation> {
        return this.http
            .get<ApiEnvelope<Observation>>(`${this.api}/observations/${id}`)
            .pipe(map((r) => r.data));
    }

    create(request: ObservationRequest): Observable<Observation> {
        return this.http
            .post<ApiEnvelope<Observation>>(`${this.api}/observations`, request)
            .pipe(map((r) => r.data));
    }

    update(id: number, request: ObservationRequest): Observable<Observation> {
        return this.http
            .put<ApiEnvelope<Observation>>(`${this.api}/observations/${id}`, request)
            .pipe(map((r) => r.data));
    }

    delete(id: number): Observable<unknown> {
        return this.http.delete(`${this.api}/observations/${id}`);
    }

    summary(p: {
        districtId: number;
        academicYearId: number;
        quarterCode: string;
        campusId?: number | null;
        from?: string | null;
        to?: string | null;
    }): Observable<ObservationAnalytics> {
        let params = new HttpParams()
            .set('districtId', String(p.districtId))
            .set('academicYearId', String(p.academicYearId))
            .set('quarterCode', p.quarterCode);
        if (p.campusId != null) params = params.set('campusId', String(p.campusId));
        if (p.from) params = params.set('from', p.from);
        if (p.to) params = params.set('to', p.to);
        return this.http
            .get<ApiEnvelope<ObservationAnalytics>>(`${this.api}/observations/analytics/summary`, { params })
            .pipe(map((r) => r.data));
    }

    teacherAnalytics(
        teacherId: number,
        p: { districtId?: number; academicYearId?: number; quarterCode?: string },
    ): Observable<TeacherObservationAnalytics> {
        let params = new HttpParams();
        if (p.districtId != null) params = params.set('districtId', String(p.districtId));
        if (p.academicYearId != null) params = params.set('academicYearId', String(p.academicYearId));
        if (p.quarterCode) params = params.set('quarterCode', p.quarterCode);
        return this.http
            .get<ApiEnvelope<TeacherObservationAnalytics>>(
                `${this.api}/observations/analytics/teacher/${teacherId}`,
                { params },
            )
            .pipe(map((r) => r.data));
    }
}
