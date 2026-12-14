import { CommonModule } from '@angular/common';
import { ChangeDetectorRef, Component, OnDestroy, OnInit } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterModule, NavigationEnd } from '@angular/router';
import { Subscription, forkJoin } from 'rxjs';
import { filter, finalize, take, distinctUntilChanged, map } from 'rxjs/operators';
import { Store } from '@ngrx/store';

import { NgSelectModule } from '@ng-select/ng-select';

import { DistrictContextService } from '../../core/services/district-context.service';
import { AuthService } from '../../core/services/auth.service';
import type { GrowthFilters } from '../../core/models/simplify-api.model';
import { EMPTY_GROWTH_FILTERS } from '../../core/models/simplify-api.model';
import { LayoutSharedModule } from '../../shared/layout-shared.module';

/** Local working copy of growth filters; only pushed to the service when "Search" is clicked. */
type GrowthFiltersDraft = GrowthFilters;

@Component({
    selector: 'setting',
    templateUrl: './theme-customizer.component.html',
    standalone: true,
    imports: [CommonModule, FormsModule, RouterModule, LayoutSharedModule, NgSelectModule],
})
export class ThemeCustomizerComponent implements OnInit, OnDestroy {
    store: any;
    showCustomizer = false;
    /** Gear + filter panel only on growth dashboard / campus views. */
    showFilterGear = false;
    /** Shows a compact spinner until reference data + saved context finish loading. */
    contextToolbarLoading = true;

    /** Editable copy of dashboard "Search Filters"; applied to the service on Search. */
    filtersDraft: GrowthFiltersDraft = {
        ...EMPTY_GROWTH_FILTERS,
        grades: [],
        subjects: [],
    };

    gradeOptions: { value: string; label: string }[] = [];
    subjectOptions: { value: string; label: string }[] = [];

    /**
     * Static option lists for filter values that don't have dedicated reference APIs.
     * Values are sent verbatim to /api/growth/* endpoints.
     */
    readonly emergentBilingualOptions = [
        { value: 'First Year of Monitoring', label: 'First Year of Monitoring' },
        { value: 'Second Year of Monitoring', label: 'Second Year of Monitoring' },
        { value: 'Currently Emergent Bilingual', label: 'Currently Emergent Bilingual' },
        {
            value: 'Other Non-Emergent Bilingual Student',
            label: 'Other Non-Emergent Bilingual Student',
        },
    ];

    readonly ethnicityOptions = [
        { value: 'Asian', label: 'Asian' },
        { value: 'American Indian/Alaskan Native', label: 'American Indian/Alaskan Native' },
        { value: 'Hispanic', label: 'Hispanic' },
        { value: 'Two or More Races', label: 'Two or More Races' },
        { value: 'Black/African American', label: 'Black/African American' },
        { value: 'Native Hawaiian/Pacific Islander', label: 'Native Hawaiian/Pacific Islander' },
        { value: 'White', label: 'White' },
    ];

    readonly testLanguageOptions = [
        { value: 'ENGLISH', label: 'English' },
        { value: 'SPANISH', label: 'Spanish' },
    ];

    readonly tristateBoolOptions: { value: boolean | null; label: string }[] = [
        { value: true, label: 'Yes' },
        { value: false, label: 'No' },
    ];

    private contextSub?: Subscription;
    private routerSub?: Subscription;

    /** Routes where growth search filters apply (district overview + campus drill-down). */
    private readonly filterGearRoutePatterns = [/^\/dashboard(\/|$)/];

    constructor(
        public storeData: Store<any>,
        public router: Router,
        readonly districtContext: DistrictContextService,
        readonly auth: AuthService,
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

    ngOnInit(): void {
        this.updateFilterGearVisibility(this.router.url);
        this.routerSub = this.router.events
            .pipe(filter((e): e is NavigationEnd => e instanceof NavigationEnd))
            .subscribe((e) => this.updateFilterGearVisibility(e.urlAfterRedirects));

        this.watchBootstrapReady();

        /** Keep the local draft in sync if filters are changed elsewhere (e.g. Reset, restore). */
        this.contextSub = this.districtContext.growthFilters$.subscribe((f) => {
            if (!this.showCustomizer) {
                this.syncFiltersDraft(f);
            }
            this.cdr.markForCheck();
        });

        this.contextSub.add(
            this.districtContext.selection$
                .pipe(
                    map((s) => s.districtId ?? null),
                    distinctUntilChanged(),
                )
                .subscribe(() => this.loadFilterReferenceData()),
        );
    }

    /** Grades and subjects for the filter gear panel. */
    private loadFilterReferenceData(): void {
        if (!this.showFilterGear || this.districtContext.selection.districtId == null) {
            return;
        }
        forkJoin([
            this.districtContext.ensureGrades(),
            this.districtContext.ensureDistrictFilterData(),
        ]).subscribe(() => {
            this.refreshFilterOptions();
            this.cdr.markForCheck();
        });
    }

    private syncFiltersDraft(f: GrowthFilters): void {
        this.filtersDraft = {
            ...f,
            grades: [...f.grades],
            subjects: [...f.subjects],
        };
    }

    private refreshFilterOptions(): void {
        this.gradeOptions = this.districtContext.grades.map((g) => ({
            value: g.gradeCode,
            label: g.gradeName || g.gradeCode,
        }));
        this.subjectOptions = this.districtContext.subjects.map((s) => ({
            value: s.subjectCode,
            label: s.subjectName || s.subjectCode,
        }));
    }

    ngOnDestroy(): void {
        this.contextSub?.unsubscribe();
        this.routerSub?.unsubscribe();
    }

    private updateFilterGearVisibility(url: string): void {
        const path = url.split('?')[0].split('#')[0];
        const visible = this.filterGearRoutePatterns.some((pattern) => pattern.test(path));
        if (this.showFilterGear === visible) {
            if (visible) {
                this.loadFilterReferenceData();
            }
            return;
        }
        this.showFilterGear = visible;
        if (!visible) {
            this.showCustomizer = false;
        } else {
            this.loadFilterReferenceData();
        }
        this.cdr.markForCheck();
    }

    toggleCustomizer(): void {
        this.showCustomizer = !this.showCustomizer;
        if (this.showCustomizer) {
            this.syncFiltersDraft(this.districtContext.growthFilters);
            this.refreshFilterOptions();
            this.cdr.markForCheck();
        }
    }

    /** Push the local draft to the service so dashboards re-fetch with the new filters. */
    applyFilters(): void {
        this.districtContext.setGrowthFilters({
            ...this.filtersDraft,
            grades: [...this.filtersDraft.grades],
            subjects: [...this.filtersDraft.subjects],
        });
        this.showCustomizer = false;
    }

    /** Clear local draft + clear saved filters on the service in one go. */
    resetFilters(): void {
        this.filtersDraft = {
            ...EMPTY_GROWTH_FILTERS,
            grades: [],
            subjects: [],
        };
        this.districtContext.resetGrowthFilters();
    }

    private watchBootstrapReady(): void {
        if (this.districtContext.bootstrapLoaded) {
            this.contextToolbarLoading = false;
            this.loadFilterReferenceData();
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
                this.loadFilterReferenceData();
                this.cdr.markForCheck();
            });
    }

    reloadRoute() {
        window.location.reload();
        this.showCustomizer = true;
    }
}
