import { CommonModule } from '@angular/common';
import { ChangeDetectorRef, Component, DestroyRef, OnInit } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { DomSanitizer } from '@angular/platform-browser';
import { NavigationEnd, Router, RouterModule } from '@angular/router';
import { catchError, of, switchMap } from 'rxjs';
import { filter, finalize, take, distinctUntilChanged, map } from 'rxjs/operators';
import { Store } from '@ngrx/store';
import { TranslateModule, TranslateService } from '@ngx-translate/core';

import { AppInitializerService } from '../../core/services/app-initializer.service';
import { AuthService } from '../../core/services/auth.service';
import { DistrictContextService } from '../../core/services/district-context.service';
import { StudentMobilityService } from '../../core/services/student-mobility.service';
import { LayoutSharedModule } from '../../shared/layout-shared.module';
import { formatRoleLabel } from '../../core/constants/auth-roles';
import type { StudentQuarterMobilityResponse } from '../../core/models/simplify-api.model';

@Component({
    selector: 'header',
    templateUrl: './header.component.html',
    standalone: true,
    imports: [CommonModule, FormsModule, RouterModule, TranslateModule, LayoutSharedModule],
})
export class HeaderComponent implements OnInit {
    store: any;
    search = false;
    /** Shows a compact spinner until reference data + saved context finish loading. */
    contextToolbarLoading = true;
    /** Quarter dropdown on routes whose analytics are filtered by reporting quarter. */
    showQuarterSelector = false;
    mobilityLoading = false;
    mobility: StudentQuarterMobilityResponse | null = null;
    private readonly quarterSelectorRoutePatterns = [
        /^\/dashboard(\/|$)/,
        /^\/students(\/|$)/,
        /^\/academies\/standards-matrix$/,
        /^\/data-uploads$/,
        /^\/attendance\/individual$/,
        /^\/individual-attendance$/,
    ];
    private routerSub?: { unsubscribe(): void };
    notifications = [
        {
            id: 1,
            profile: 'user-profile.jpeg',
            message: '<strong class="text-sm mr-1">John Doe</strong>invite you to <strong>Prototyping</strong>',
            time: '45 min ago',
        },
        {
            id: 2,
            profile: 'profile-34.jpeg',
            message: '<strong class="text-sm mr-1">Adam Nolan</strong>mentioned you to <strong>UX Basics</strong>',
            time: '9h Ago',
        },
        {
            id: 3,
            profile: 'profile-16.jpeg',
            message: '<strong class="text-sm mr-1">Anna Morgan</strong>Upload a file',
            time: '9h Ago',
        },
    ];
    messages = [
        {
            id: 1,
            image: this.sanitizer.bypassSecurityTrustHtml(
                `<span class="grid place-content-center w-9 h-9 rounded-full bg-success-light dark:bg-success text-success dark:text-success-light"><svg xmlns="http://www.w3.org/2000/svg" class="w-5 h-5" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round"><path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"></path></svg></span>`,
            ),
            title: 'Congratulations!',
            message: 'Your OS has been updated.',
            time: '1hr',
        },
        {
            id: 2,
            image: this.sanitizer.bypassSecurityTrustHtml(
                `<span class="grid place-content-center w-9 h-9 rounded-full bg-info-light dark:bg-info text-info dark:text-info-light"><svg xmlns="http://www.w3.org/2000/svg" class="w-5 h-5" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="10"></circle><line x1="12" y1="16" x2="12" y2="12"></line><line x1="12" y1="8" x2="12.01" y2="8"></line></svg></span>`,
            ),
            title: 'Did you know?',
            message: 'You can switch between artboards.',
            time: '2hr',
        },
        {
            id: 3,
            image: this.sanitizer.bypassSecurityTrustHtml(
                `<span class="grid place-content-center w-9 h-9 rounded-full bg-danger-light dark:bg-danger text-danger dark:text-danger-light"><svg xmlns="http://www.w3.org/2000/svg" class="w-5 h-5" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round"><line x1="18" y1="6" x2="6" y2="18"></line><line x1="6" y1="6" x2="18" y2="18"></line></svg></span>`,
            ),
            title: 'Something went wrong!',
            message: 'Send Report',
            time: '2days',
        },
        {
            id: 4,
            image: this.sanitizer.bypassSecurityTrustHtml(
                `<span class="grid place-content-center w-9 h-9 rounded-full bg-warning-light dark:bg-warning text-warning dark:text-warning-light"><svg xmlns="http://www.w3.org/2000/svg" class="w-5 h-5" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="10"></circle><line x1="12" y1="8" x2="12" y2="12"></line><line x1="12" y1="16" x2="12.01" y2="16"></line></svg></span>`,
            ),
            title: 'Warning',
            message: 'Your password strength is low.',
            time: '5days',
        },
    ];

    constructor(
        public translate: TranslateService,
        public storeData: Store<any>,
        public router: Router,
        private appSetting: AppInitializerService,
        private sanitizer: DomSanitizer,
        readonly authService: AuthService,
        readonly districtContext: DistrictContextService,
        private mobilityApi: StudentMobilityService,
        private destroyRef: DestroyRef,
        private cdr: ChangeDetectorRef,
    ) {
        this.initStore();
    }

    async initStore() {
        this.storeData
            .select((d: any) => d.index)
            .subscribe((d: any) => {
                this.store = d;
            });
    }

    ngOnInit() {
        this.watchBootstrapReady();
        this.setActiveDropdown();
        this.updateQuarterSelectorVisibility(this.router.url);
        this.routerSub = this.router.events.subscribe((event) => {
            if (event instanceof NavigationEnd) {
                this.setActiveDropdown();
                this.updateQuarterSelectorVisibility(event.urlAfterRedirects);
            }
        });
        this.districtContext.selection$
            .pipe(
                map((s) => s.districtId ?? null),
                distinctUntilChanged(),
                takeUntilDestroyed(this.destroyRef),
            )
            .subscribe(() => this.loadQuartersIfNeeded());

        this.districtContext.selection$
            .pipe(
                distinctUntilChanged(
                    (a, b) =>
                        a.districtId === b.districtId &&
                        a.academicYearId === b.academicYearId &&
                        a.quarterCode === b.quarterCode,
                ),
                switchMap((sel) => {
                    const districtId = sel.districtId;
                    const academicYearId = sel.academicYearId;
                    const quarterCode = sel.quarterCode?.trim();
                    if (districtId == null || academicYearId == null || !quarterCode) {
                        this.mobility = null;
                        this.mobilityLoading = false;
                        this.cdr.markForCheck();
                        return of(null);
                    }
                    this.mobilityLoading = true;
                    this.cdr.markForCheck();
                    return this.mobilityApi
                        .postQuarterComparison(
                            { districtId, academicYearId, quarterCode },
                            { skipErrorRedirect: true },
                        )
                        .pipe(catchError(() => of(null)));
                }),
                takeUntilDestroyed(this.destroyRef),
            )
            .subscribe((data) => {
                this.mobility = data;
                this.mobilityLoading = false;
                this.cdr.markForCheck();
            });
    }

    get mobilityIncomingDisplay(): string {
        return this.formatMobilityCount(this.mobility?.incomingStudents);
    }

    get mobilityOutgoingDisplay(): string {
        return this.formatMobilityCount(this.mobility?.outgoingStudents);
    }

    get mobilityTotalStudentsDisplay(): string {
        return this.formatMobilityCount(this.mobility?.totalStudents);
    }

    private formatMobilityCount(value: number | null | undefined): string {
        if (value == null || !Number.isFinite(Number(value))) {
            return '—';
        }
        return Number(value).toLocaleString();
    }

    private loadQuartersIfNeeded(): void {
        if (!this.showQuarterSelector || this.districtContext.selection.districtId == null) {
            return;
        }
        this.districtContext.ensureDistrictQuarters().subscribe(() => this.cdr.markForCheck());
    }

    private updateQuarterSelectorVisibility(url: string): void {
        const path = url.split('?')[0].split('#')[0];
        const visible = this.quarterSelectorRoutePatterns.some((pattern) => pattern.test(path));
        this.showQuarterSelector = visible;
        this.loadQuartersIfNeeded();
        this.cdr.markForCheck();
    }

    setActiveDropdown() {
        const selector = document.querySelector('ul.horizontal-menu a[routerLink="' + window.location.pathname + '"]');
        if (selector) {
            selector.classList.add('active');
            const all: any = document.querySelectorAll('ul.horizontal-menu .nav-link.active');
            for (let i = 0; i < all.length; i++) {
                all[0]?.classList.remove('active');
            }
            const ul: any = selector.closest('ul.sub-menu');
            if (ul) {
                let ele: any = ul.closest('li.menu').querySelectorAll('.nav-link');
                if (ele) {
                    ele = ele[0];
                    setTimeout(() => {
                        ele?.classList.add('active');
                    });
                }
            }
        }
    }

    removeNotification(value: number) {
        this.notifications = this.notifications.filter((d) => d.id !== value);
    }

    removeMessage(value: number) {
        this.messages = this.messages.filter((d) => d.id !== value);
    }

    changeLanguage(item: any) {
        this.translate.use(item.code);
        this.appSetting.toggleLanguage(item);
        if (this.store.locale?.toLowerCase() === 'ae') {
            this.storeData.dispatch({ type: 'toggleRTL', payload: 'rtl' });
        } else {
            this.storeData.dispatch({ type: 'toggleRTL', payload: 'ltr' });
        }
        window.location.reload();
    }

    signOut(): void {
        this.authService.logout();
        // Route navigation is handled by the menu item's `routerLink`.
    }

    /** Logged-in user from auth storage / JWT. */
    get currentUser() {
        return this.authService.getCurrentUser();
    }

    get userDisplayName(): string {
        const u = this.currentUser;
        if (!u) {
            return 'User';
        }
        const name = u.displayName?.trim();
        if (name) {
            return name;
        }
        const local = u.email?.split('@')[0]?.trim();
        return local || 'User';
    }

    get userEmail(): string {
        return this.currentUser?.email ?? '';
    }

    get activeRoleLabel(): string {
        const role = this.authService.getActiveRole();
        return role ? formatRoleLabel(role) : this.currentUser?.roleName ?? '';
    }

    get showRoleSwitcher(): boolean {
        return this.authService.hasMultipleRoles();
    }

    goToRoleSelection(): void {
        this.router.navigate(['/auth/select-role']);
    }

    /** First letter of the user's first name (or email local-part). */
    get userInitial(): string {
        const firstName = this.userDisplayName.split(/\s+/)[0] ?? '';
        const letter = firstName[0] ?? this.userEmail[0] ?? '?';
        return letter.toUpperCase();
    }

    private watchBootstrapReady(): void {
        if (this.districtContext.bootstrapLoaded) {
            this.contextToolbarLoading = false;
            this.loadQuartersIfNeeded();
            return;
        }
        this.contextToolbarLoading = true;
        this.districtContext.bootstrapReady$
            .pipe(
                filter((ready) => ready),
                take(1),
                finalize(() => {
                    this.contextToolbarLoading = false;
                    this.cdr.markForCheck();
                }),
            )
            .subscribe(() => {
                this.loadQuartersIfNeeded();
                this.cdr.markForCheck();
            });
    }
}
