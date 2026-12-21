import { Injectable, computed, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { BehaviorSubject, Observable, tap } from 'rxjs';
import { environment } from '../../../environments/environment';
import { ROLE_IDS, roleIdFromName } from '../constants/auth-roles';
import type {
    ActiveRoleScope,
    ApiResponse,
    AuthResponseDto,
    AuthRoleItemDto,
} from '../models/simplify-api.model';

// ── Request payloads ─────────────────────────────────────────────────────────
export interface LoginPayload {
    email: string;
    password: string;
}

export interface RegisterPayload {
    email: string;
    password: string;
    displayName: string;
}

export interface ForgotPasswordPayload {
    email: string;
}

export interface ResetPasswordPayload {
    token: string;
    newPassword: string;
}

export interface SwitchRolePayload {
    userRoleAssignmentId: number;
}

/** Normalized session stored in localStorage after login / switch-role. */
export interface AuthUserData {
    userId: number;
    email: string;
    displayName: string;
    firstName?: string | null;
    lastName?: string | null;
    token: string;
    activeRole: AuthRoleItemDto | null;
    roles: AuthRoleItemDto[];
    /** Mirrors activeRole.roleName for legacy callers. */
    roleName: string;
    userRoleAssignmentId: number | null;
    stateId: number | null;
    districtId: number | null;
    campusId: number | null;
    teacherId: number | null;
}

export type AuthApiResponse = ApiResponse<AuthResponseDto>;
export type RegisterApiResponse = ApiResponse<AuthResponseDto>;

interface JwtPayload {
    sub: string;
    email: string;
    role: string;
    iat: number;
    exp: number;
}

/**
 * AuthService — CoreModule centralized authentication service.
 * Handles login, logout, token storage, role switching, and auth-state helpers.
 */
@Injectable({
    providedIn: 'root',
})
export class AuthService {
    private readonly authUrl = environment.authApiUrl;
    private readonly userKey = 'simplify_user';
    private readonly roleSelectionKey = 'simplify_role_selection_complete';

    private readonly sessionSignal = signal<AuthUserData | null>(this.readStoredSession());

    /** Signal-based session for templates and computed role scope. */
    readonly session = this.sessionSignal.asReadonly();

    readonly activeRoleScope = computed((): ActiveRoleScope | null => {
        const role = this.sessionSignal()?.activeRole;
        if (!role) {
            return null;
        }
        return {
            roleId: role.roleId,
            stateId: role.stateId ?? null,
            districtId: role.districtId ?? null,
            campusId: role.campusId ?? null,
            teacherId: role.teacherId ?? null,
        };
    });

    /** True when state/district pickers should be hidden (District Admin, Principal, Teacher). */
    readonly locksDistrictSelection = computed(() => this.activeRoleScope()?.districtId != null);

    readonly isPrincipalRole = computed(() => {
        const role = this.sessionSignal()?.activeRole;
        if (!role) {
            return false;
        }
        return (roleIdFromName(role.roleName) ?? role.roleId) === ROLE_IDS.Principal;
    });

    readonly isSuperAdminRole = computed(() => {
        const role = this.sessionSignal()?.activeRole;
        if (!role) {
            return false;
        }
        return (roleIdFromName(role.roleName) ?? role.roleId) === ROLE_IDS.SuperAdmin;
    });

    readonly isTeacherRole = computed(() => {
        const role = this.sessionSignal()?.activeRole;
        if (!role) {
            return false;
        }
        return (roleIdFromName(role.roleName) ?? role.roleId) === ROLE_IDS.Teacher;
    });

    readonly isCampusScopedRole = computed(() => {
        const role = this.sessionSignal()?.activeRole;
        if (!role) {
            return false;
        }
        const kind = roleIdFromName(role.roleName) ?? role.roleId;
        return kind === ROLE_IDS.Principal || kind === ROLE_IDS.Teacher;
    });

    /**
     * Effective access is the union over the user's active role assignments: a feature is
     * available when any assignment that carries it has it checked. Super Admin keeps
     * unrestricted access; roles without a checklist keep their previous behaviour.
     */
    private featureAccess(feature: 'ttess' | 'classroomObservation' | 'users'): boolean {
        const session = this.sessionSignal();
        if (!session) {
            return false;
        }
        const roles = session.roles?.length
            ? session.roles
            : session.activeRole
              ? [session.activeRole]
              : [];
        const kinds = roles.map((r) => roleIdFromName(r.roleName) ?? r.roleId);
        if (kinds.includes(ROLE_IDS.SuperAdmin)) {
            return true;
        }
        const applies = (kind: number): boolean =>
            feature === 'users'
                ? kind === ROLE_IDS.DistrictAdmin
                : kind === ROLE_IDS.Principal ||
                  kind === ROLE_IDS.Teacher ||
                  kind === ROLE_IDS.DistrictAdmin;
        const enabled = (role: AuthRoleItemDto): boolean => {
            const value =
                feature === 'ttess'
                    ? role.ttessAccess
                    : feature === 'classroomObservation'
                      ? role.classroomObservationAccess
                      : role.usersAccess;
            return value !== false;
        };
        const scoped = roles.filter((_, index) => applies(kinds[index]));
        if (scoped.length) {
            return scoped.some(enabled);
        }
        if (feature === 'users') {
            return false;
        }
        if (feature === 'ttess') {
            return !this.isTeacherRole();
        }
        return true;
    }

    readonly canAccessTtess = computed(() => this.featureAccess('ttess'));

    readonly canAccessClassroomObservation = computed(() =>
        this.featureAccess('classroomObservation'),
    );

    readonly canAccessUsers = computed(() => this.featureAccess('users'));

    /** Assigned campus from activeRole for Principal / Teacher (null for other roles). */
    readonly scopedCampusId = computed((): number | null => {
        if (!this.isCampusScopedRole()) {
            return null;
        }
        return this.activeRoleScope()?.campusId ?? null;
    });

    private readonly sessionSubject = new BehaviorSubject<AuthUserData | null>(this.sessionSignal());
    /** Emits whenever login, switch-role, or logout changes the session. */
    readonly session$ = this.sessionSubject.asObservable();

    constructor(private http: HttpClient) {}

    // ── Login ─────────────────────────────────────────────────────────────────
    login(payload: LoginPayload): Observable<AuthApiResponse> {
        return this.http.post<AuthApiResponse>(`${this.authUrl}/login`, payload).pipe(
            tap((res) => {
                this.persistAuthResponse(res);
            }),
        );
    }

    // ── Switch role ───────────────────────────────────────────────────────────
    switchRole(userRoleAssignmentId: number): Observable<AuthApiResponse> {
        const body: SwitchRolePayload = { userRoleAssignmentId };
        return this.http.post<AuthApiResponse>(`${this.authUrl}/switch-role`, body).pipe(
            tap((res) => {
                this.persistAuthResponse(res);
            }),
        );
    }

    // ── Register ──────────────────────────────────────────────────────────────
    register(payload: RegisterPayload): Observable<RegisterApiResponse> {
        return this.http.post<RegisterApiResponse>(`${this.authUrl}/register/super-admin`, payload).pipe(
            tap((res) => {
                this.persistAuthResponse(res);
            }),
        );
    }

    // ── Forgot password ───────────────────────────────────────────────────────
    forgotPassword(payload: ForgotPasswordPayload): Observable<ApiResponse<unknown>> {
        return this.http.post<ApiResponse<unknown>>(`${this.authUrl}/forgot-password`, payload);
    }

    // ── Reset password ────────────────────────────────────────────────────────
    resetPassword(payload: ResetPasswordPayload): Observable<ApiResponse<unknown>> {
        return this.http.post<ApiResponse<unknown>>(`${this.authUrl}/reset-password`, payload);
    }

    // ── Logout ────────────────────────────────────────────────────────────────
    logout(): void {
        localStorage.removeItem(environment.tokenKey);
        localStorage.removeItem(this.userKey);
        this.clearRoleSelectionComplete();
        this.setSession(null);
    }

    // ── Token helpers ─────────────────────────────────────────────────────────
    getToken(): string | null {
        return localStorage.getItem(environment.tokenKey);
    }

    isLoggedIn(): boolean {
        const token = this.getToken();
        if (!token) {
            return false;
        }

        const jwt = this.decodeToken(token);
        if (!jwt?.exp) {
            return true;
        }

        const nowInSeconds = Math.floor(Date.now() / 1000);
        const isValid = jwt.exp > nowInSeconds;
        if (!isValid) {
            this.logout();
        }

        return isValid;
    }

    getCurrentUser(): AuthUserData | null {
        return this.sessionSignal();
    }

    getActiveRoleScope(): ActiveRoleScope | null {
        return this.activeRoleScope();
    }

    hasFixedDistrictFromActiveRole(): boolean {
        return this.locksDistrictSelection();
    }

    getActiveRole(): AuthRoleItemDto | null {
        return this.getCurrentUser()?.activeRole ?? null;
    }

    getRoles(): AuthRoleItemDto[] {
        return this.getCurrentUser()?.roles ?? [];
    }

    hasMultipleRoles(): boolean {
        return this.getRoles().length > 1;
    }

    /** True when the user must pick a role before entering the app. */
    needsRoleSelection(): boolean {
        return this.hasMultipleRoles() && !this.isRoleSelectionComplete();
    }

    isRoleSelectionComplete(): boolean {
        if (!this.hasMultipleRoles()) {
            return true;
        }
        const user = this.getCurrentUser();
        if (!user?.userId) {
            return false;
        }
        return localStorage.getItem(this.roleSelectionKey) === String(user.userId);
    }

    markRoleSelectionComplete(): void {
        const user = this.getCurrentUser();
        if (user?.userId) {
            localStorage.setItem(this.roleSelectionKey, String(user.userId));
        }
    }

    clearRoleSelectionComplete(): void {
        localStorage.removeItem(this.roleSelectionKey);
    }

    /**
     * Maps API AuthResponse into a normalized session object with flat scope mirrors.
     */
    static normalizeAuthSession(data: AuthResponseDto): AuthUserData {
        const rawRoles = data.roles ?? (data.activeRole ? [data.activeRole] : []);
        const roles = rawRoles
            .map((role) => AuthService.normalizeAuthRole(role))
            .filter((role): role is AuthRoleItemDto => role != null);
        const active = data.activeRole
            ? (AuthService.normalizeAuthRole(data.activeRole) ?? roles[0] ?? null)
            : (roles[0] ?? null);

        return {
            userId: data.userId,
            email: data.email,
            displayName: data.displayName?.trim() || data.email,
            firstName: data.firstName ?? null,
            lastName: data.lastName ?? null,
            token: data.token,
            activeRole: active,
            roles,
            roleName: active?.roleName ?? '',
            userRoleAssignmentId: active?.userRoleAssignmentId ?? null,
            stateId: active?.stateId ?? null,
            districtId: active?.districtId ?? null,
            campusId: active?.campusId ?? null,
            teacherId: active?.teacherId ?? null,
        };
    }

    private static normalizeAuthRole(raw: AuthRoleItemDto | Record<string, unknown>): AuthRoleItemDto | null {
        const row = raw as Record<string, unknown>;
        const roleName = String(row['roleName'] ?? row['RoleName'] ?? '').trim();
        const roleId = Number(row['roleId'] ?? row['RoleId'] ?? 0);
        const userRoleAssignmentId = Number(
            row['userRoleAssignmentId'] ?? row['UserRoleAssignmentId'] ?? 0,
        );
        if (!roleName && !roleId) {
            return null;
        }

        const pickNullableId = (...keys: string[]): number | null => {
            for (const key of keys) {
                const value = row[key];
                if (value == null || value === '') {
                    continue;
                }
                const parsed = Number(value);
                if (Number.isFinite(parsed)) {
                    return parsed;
                }
            }
            return null;
        };

        const roleDescription = String(
            row['roleDescription'] ?? row['RoleDescription'] ?? row['description'] ?? row['Description'] ?? '',
        ).trim();
        const ttessAccessRaw = row['ttessAccess'] ?? row['TtessAccess'];
        const ttessAccess =
            ttessAccessRaw == null || ttessAccessRaw === ''
                ? null
                : ttessAccessRaw === true || ttessAccessRaw === 'true' || ttessAccessRaw === 1;
        const coAccessRaw = row['classroomObservationAccess'] ?? row['ClassroomObservationAccess'];
        const classroomObservationAccess =
            coAccessRaw == null || coAccessRaw === ''
                ? null
                : coAccessRaw === true || coAccessRaw === 'true' || coAccessRaw === 1;
        const usersAccessRaw = row['usersAccess'] ?? row['UsersAccess'];
        const usersAccess =
            usersAccessRaw == null || usersAccessRaw === ''
                ? null
                : usersAccessRaw === true || usersAccessRaw === 'true' || usersAccessRaw === 1;

        return {
            userRoleAssignmentId,
            roleId,
            roleName,
            stateId: pickNullableId('stateId', 'StateId'),
            districtId: pickNullableId('districtId', 'DistrictId'),
            campusId: pickNullableId('campusId', 'CampusId'),
            teacherId: pickNullableId('teacherId', 'TeacherId'),
            roleDescription: roleDescription || null,
            ttessAccess,
            classroomObservationAccess,
            usersAccess,
        };
    }

    private persistAuthResponse(res: AuthApiResponse): void {
        if (!res?.data?.token) {
            return;
        }
        const session = AuthService.normalizeAuthSession(res.data);
        localStorage.setItem(environment.tokenKey, session.token);
        localStorage.setItem(this.userKey, JSON.stringify(session));
        if ((session.roles?.length ?? 0) > 1) {
            this.clearRoleSelectionComplete();
        } else {
            this.markRoleSelectionComplete();
        }
        this.setSession(session);
    }

    private setSession(session: AuthUserData | null): void {
        this.sessionSignal.set(session);
        this.sessionSubject.next(session);
    }

    private readStoredSession(): AuthUserData | null {
        const raw = localStorage.getItem(this.userKey);
        if (!raw) {
            return this.sessionFromTokenOnly();
        }
        try {
            const parsed = JSON.parse(raw) as Partial<AuthUserData> & AuthResponseDto;
            if (parsed.token && parsed.activeRole && parsed.userId && parsed.email) {
                const session = AuthService.normalizeAuthSession({
                    userId: parsed.userId,
                    email: parsed.email,
                    displayName: parsed.displayName ?? null,
                    firstName: parsed.firstName ?? null,
                    lastName: parsed.lastName ?? null,
                    token: parsed.token,
                    activeRole: parsed.activeRole,
                    roles: parsed.roles ?? [parsed.activeRole],
                });
                localStorage.setItem(this.userKey, JSON.stringify(session));
                return session;
            }
            if (parsed.token && parsed.roleName) {
                return this.migrateLegacySession(parsed);
            }
            if (parsed.token && parsed.userId) {
                return AuthService.normalizeAuthSession(parsed as AuthResponseDto);
            }
        } catch {
            /* fall through */
        }
        return this.sessionFromTokenOnly();
    }

    private migrateLegacySession(legacy: Partial<AuthUserData>): AuthUserData {
        const activeRole: AuthRoleItemDto = {
            userRoleAssignmentId: legacy.userRoleAssignmentId ?? 0,
            roleId: roleIdFromName(legacy.roleName) ?? ROLE_IDS.SuperAdmin,
            roleName: legacy.roleName ?? 'SuperAdmin',
            stateId: legacy.stateId ?? null,
            districtId: legacy.districtId ?? null,
            campusId: legacy.campusId ?? null,
            teacherId: legacy.teacherId ?? null,
        };
        const session: AuthUserData = {
            userId: legacy.userId ?? 0,
            email: legacy.email ?? '',
            displayName: legacy.displayName ?? legacy.email ?? '',
            token: legacy.token!,
            activeRole,
            roles: legacy.roles ?? [activeRole],
            roleName: activeRole.roleName,
            userRoleAssignmentId: activeRole.userRoleAssignmentId,
            stateId: activeRole.stateId ?? null,
            districtId: activeRole.districtId ?? null,
            campusId: activeRole.campusId ?? null,
            teacherId: activeRole.teacherId ?? null,
        };
        localStorage.setItem(this.userKey, JSON.stringify(session));
        return session;
    }

    private ensureFlatMirrors(session: AuthUserData): void {
        const active = session.activeRole;
        if (!active) {
            return;
        }
        session.roleName = active.roleName;
        session.userRoleAssignmentId = active.userRoleAssignmentId;
        session.stateId = active.stateId ?? null;
        session.districtId = active.districtId ?? null;
        session.campusId = active.campusId ?? null;
        session.teacherId = active.teacherId ?? null;
    }

    private sessionFromTokenOnly(): AuthUserData | null {
        const token = this.getToken();
        if (!token) {
            return null;
        }

        const jwt = this.decodeToken(token);
        if (!jwt) {
            return null;
        }

        const activeRole: AuthRoleItemDto = {
            userRoleAssignmentId: 0,
            roleId: roleIdFromName(jwt.role) ?? 0,
            roleName: jwt.role,
            stateId: null,
            districtId: null,
            campusId: null,
            teacherId: null,
        };

        return {
            userId: Number(jwt.sub),
            email: jwt.email,
            displayName: jwt.email,
            token,
            activeRole,
            roles: [activeRole],
            roleName: jwt.role,
            userRoleAssignmentId: null,
            stateId: null,
            districtId: null,
            campusId: null,
            teacherId: null,
        };
    }

    private decodeToken(token: string): JwtPayload | null {
        try {
            const payload = token.split('.')[1] ?? '';
            const base64 = payload.replace(/-/g, '+').replace(/_/g, '/');
            const padded = base64.padEnd(base64.length + ((4 - (base64.length % 4)) % 4), '=');
            return JSON.parse(atob(padded)) as JwtPayload;
        } catch {
            return null;
        }
    }
}
