import { CommonModule } from '@angular/common';
import { ChangeDetectorRef, Component, DestroyRef, OnInit } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router, RouterModule } from '@angular/router';
import { Store } from '@ngrx/store';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { distinctUntilChanged, filter, map, take } from 'rxjs/operators';
import { combineLatest, forkJoin, Observable } from 'rxjs';

import { environment } from '../../../environments/environment';
import { AuthService } from '../../core/services/auth.service';
import { DistrictContextService } from '../../core/services/district-context.service';
import type { Campus, CampusCategory } from '../../core/models/simplify-api.model';
import { LayoutSharedModule } from '../../shared/layout-shared.module';

interface CampusNavGroup {
    key: string;
    name: string;
    campuses: Campus[];
}

@Component({
    selector: 'sidebar',
    templateUrl: './sidebar.component.html',
    standalone: true,
    imports: [CommonModule, RouterModule, TranslateModule, LayoutSharedModule],
})
export class SidebarComponent implements OnInit {
    readonly enableDevSandbox = environment.enableDevSandbox;
    active = false;
    store: any;
    activeDropdown: string[] = [];
    parentDropdown: string = '';

    constructor(
        public translate: TranslateService,
        public storeData: Store<any>,
        public router: Router,
        readonly authService: AuthService,
        readonly districtContext: DistrictContextService,
        private cdr: ChangeDetectorRef,
        private destroyRef: DestroyRef,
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

    /**
     * CAMPUSES accordion data, derived reactively from the service subjects. Using the async
     * pipe (instead of a getter + manual markForCheck) means the list renders correctly
     * regardless of when categories/campuses finish loading, and never goes stale.
     */
    readonly campusNavGroups$: Observable<CampusNavGroup[]> = combineLatest([
        this.districtContext.campusCategories$,
        this.districtContext.campuses$,
    ]).pipe(map(([categories, campuses]) => this.buildCampusNavGroups(categories, campuses)));

    ngOnInit() {
        this.districtContext.bootstrapReady$
            .pipe(
                filter((ready) => ready),
                take(1),
                takeUntilDestroyed(this.destroyRef),
            )
            .subscribe(() => {
                this.loadCampusNav();
            });

        /**
         * Reload campus nav whenever the active district changes (including once bootstrap
         * resolves it on a fresh reload). Route-independent so the CAMPUSES section is
         * populated on every screen, not just /dashboard.
         */
        this.districtContext.selection$
            .pipe(
                map((selection) => selection.districtId),
                distinctUntilChanged(),
                takeUntilDestroyed(this.destroyRef),
            )
            .subscribe(() => {
                this.loadCampusNav();
            });

        this.router.events
            .pipe(
                filter((event): event is NavigationEnd => event instanceof NavigationEnd),
                takeUntilDestroyed(this.destroyRef),
            )
            .subscribe(() => {
                this.syncCampusAccordionFromRoute();
            });

        this.loadCampusNav();
        this.syncCampusAccordionFromRoute();
    }

    /** Loads campuses + categories for the CAMPUSES accordion (cheap no-op when already loaded). */
    private loadCampusNav(): void {
        if (!this.authService.isLoggedIn()) {
            return;
        }
        forkJoin([
            this.districtContext.ensureDistrictCampuses(),
            this.districtContext.ensureCampusCategories(),
        ]).subscribe(() => {
            this.expandPrincipalCampusGroup();
            this.syncCampusAccordionFromRoute();
            this.cdr.markForCheck();
        });
    }

    /** Principal sees one category — keep the CAMPUSES accordion open. */
    private expandPrincipalCampusGroup(): void {
        if (!this.authService.isPrincipalRole()) {
            return;
        }
        this.campusNavGroups$.pipe(take(1)).subscribe((groups) => {
            if (groups.length === 1) {
                this.activeDropdown = [groups[0].key];
            }
        });
    }

    /** Groups campuses under their category for the CAMPUSES accordion. */
    private buildCampusNavGroups(
        categories: CampusCategory[],
        campuses: Campus[],
    ): CampusNavGroup[] {
        const scopedCampuses = this.districtContext.filterCampusesForActiveRole(campuses);
        const scopedCategories = this.districtContext.filterCategoriesForActiveRole(
            categories,
            campuses,
        );
        if (!scopedCategories.length || !scopedCampuses.length) {
            return [];
        }
        const sortedCategories = [...scopedCategories].sort((a, b) => {
            const rankA = this.categorySortRank(a.categoryName, a.categoryCode);
            const rankB = this.categorySortRank(b.categoryName, b.categoryCode);
            if (rankA !== rankB) {
                return rankA - rankB;
            }
            return (a.categoryName ?? '').localeCompare(b.categoryName ?? '');
        });
        return sortedCategories
            .map((cat) => ({
                key: `cat-${cat.campusCategoryId}`,
                name: cat.categoryName?.trim() || cat.categoryCode || 'Campuses',
                campuses: scopedCampuses
                    .filter((c) => c.campusCategoryId === cat.campusCategoryId)
                    .sort((a, b) => a.campusName.localeCompare(b.campusName)),
            }))
            .filter((g) => g.campuses.length > 0);
    }

    /** Sidebar category order: Elementary first, then Early Childhood, High, Middle. */
    private categorySortRank(name?: string, code?: string): number {
        const label = `${name ?? ''} ${code ?? ''}`.toLowerCase();
        if (label.includes('elementary')) {
            return 0;
        }
        if (label.includes('early childhood')) {
            return 1;
        }
        if (label.includes('high')) {
            return 2;
        }
        if (label.includes('middle')) {
            return 3;
        }
        return 99;
    }

    campusRouteSlug(campus: Campus): string {
        return this.districtContext.campusRouteSlug(campus);
    }

    /**
     * When the route is `/dashboard/campus/:slug`, expand the CAMPUSES accordion group
     * that contains that school so the active campus is visible in the sidebar.
     */
    private syncCampusAccordionFromRoute(): void {
        const pathname = this.router.url.split('?')[0];
        const match = pathname.match(/^\/dashboard\/campus\/([^/]+)(?:\/teacher\/[^/]+)?$/);
        if (!match) {
            return;
        }

        const slug = decodeURIComponent(match[1]).toLowerCase();
        const campuses = this.districtContext.campuses;
        if (!campuses.length) {
            return;
        }

        const campus = campuses.find((c) => this.campusRouteSlug(c) === slug);
        if (!campus) {
            return;
        }

        const groupKey = `cat-${campus.campusCategoryId}`;
        if (!this.activeDropdown.includes(groupKey)) {
            this.activeDropdown = [...this.activeDropdown, groupKey];
            this.cdr.markForCheck();
        }

        queueMicrotask(() => {
            const activeLink = document.querySelector('.sidebar ul.sub-menu a.active');
            activeLink?.scrollIntoView({ block: 'nearest', behavior: 'smooth' });
        });
    }

    toggleMobileMenu() {
        if (window.innerWidth < 1024) {
            this.storeData.dispatch({ type: 'toggleSidebar' });
        }
    }

    toggleAccordion(name: string, parent?: string) {
        if (name.startsWith('cat-') && !this.activeDropdown.includes(name)) {
            forkJoin([
                this.districtContext.ensureDistrictCampuses(),
                this.districtContext.ensureCampusCategories(),
            ]).subscribe(() => this.cdr.markForCheck());
        }
        if (this.activeDropdown.includes(name)) {
            this.activeDropdown = this.activeDropdown.filter((d) => d !== name);
        } else {
            this.activeDropdown.push(name);
        }
    }

    signOut(): void {
        this.authService.logout();
        this.toggleMobileMenu();
        void this.router.navigateByUrl('/auth/login');
    }
}
