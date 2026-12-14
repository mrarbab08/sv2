import { Injectable, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { AuthService } from '../../../core/services/auth.service';
import { DistrictContextService } from '../../../core/services/district-context.service';

/**
 * Shared Classroom Observation context: the district / academic year / quarter chosen in the
 * header plus the signed-in observer. Every page reads the same values so the upload,
 * dashboards and teacher profiles always agree on the quarter.
 */
@Injectable({ providedIn: 'root' })
export class CoContextService {
    private readonly districtContext = inject(DistrictContextService);
    private readonly auth = inject(AuthService);

    readonly selection = toSignal(this.districtContext.selection$, {
        initialValue: this.districtContext.selection,
    });

    /** Page-level campus filter shared by the tabs (null = all campuses). */
    private readonly campusFilterSignal = signal<number | null>(null);
    readonly campusFilter = this.campusFilterSignal.asReadonly();

    setCampusFilter(campusId: number | null): void {
        this.campusFilterSignal.set(campusId);
    }

    get districtId(): number | null {
        return this.selection().districtId ?? this.auth.getCurrentUser()?.districtId ?? null;
    }

    get academicYearId(): number | null {
        return this.selection().academicYearId ?? null;
    }

    get quarterCode(): string | null {
        return this.selection().quarterCode ?? null;
    }

    /** Campus picked in the header (used as a filter, not a security scope). */
    get selectedCampusId(): number | null {
        return this.selection().campusId ?? null;
    }

    /** Campus bound to the active role (principal / teacher scope). */
    get roleCampusId(): number | null {
        const user = this.auth.getCurrentUser();
        return user?.activeRole?.campusId ?? user?.campusId ?? null;
    }

    get observerUserId(): number | null {
        return this.auth.getCurrentUser()?.userId ?? null;
    }

    get observerName(): string {
        const user = this.auth.getCurrentUser();
        return user?.displayName || user?.email || 'Observer';
    }

    get roleName(): string {
        return this.auth.getCurrentUser()?.activeRole?.roleName ?? '';
    }

    get hasRoleScope(): boolean {
        return this.roleCampusId != null && !/super|district/i.test(this.roleName);
    }

    /** True when district, year and quarter are all available (growth-style APIs need all three). */
    get ready(): boolean {
        return this.districtId != null && this.academicYearId != null && !!this.quarterCode?.trim();
    }
}
