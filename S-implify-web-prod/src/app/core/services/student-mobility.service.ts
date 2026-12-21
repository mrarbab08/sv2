import { Injectable } from '@angular/core';
import { HttpClient, HttpContext } from '@angular/common/http';
import { Observable } from 'rxjs';
import { map } from 'rxjs/operators';
import { environment } from '../../../environments/environment';
import { SKIP_ERROR_REDIRECT } from '../interceptors/http-context-tokens';
import type {
    ApiResponse,
    StudentQuarterMobilityRequest,
    StudentQuarterMobilityResponse,
} from '../models/simplify-api.model';

@Injectable({ providedIn: 'root' })
export class StudentMobilityService {
    private readonly base = `${environment.apiUrl}/student-mobility`;

    constructor(private http: HttpClient) {}

    /**
     * POST /api/student-mobility/quarter-comparison
     * Pass skipErrorRedirect for optional widgets that handle the error themselves.
     */
    postQuarterComparison(
        body: StudentQuarterMobilityRequest,
        options?: { skipErrorRedirect?: boolean },
    ): Observable<StudentQuarterMobilityResponse> {
        const context = new HttpContext().set(
            SKIP_ERROR_REDIRECT,
            options?.skipErrorRedirect === true,
        );
        return this.http
            .post<ApiResponse<StudentQuarterMobilityResponse>>(
                `${this.base}/quarter-comparison`,
                body,
                { context },
            )
            .pipe(map((r) => (r.data ?? {}) as StudentQuarterMobilityResponse));
    }
}
