import { CommonModule } from '@angular/common';
import { Component, DestroyRef, OnDestroy, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router, RouterModule } from '@angular/router';
import { Store } from '@ngrx/store';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { filter, switchMap } from 'rxjs/operators';
import { of } from 'rxjs';

import { AppInitializerService } from '../../core/services/app-initializer.service';
import { AuthService } from '../../core/services/auth.service';
import { DistrictContextService } from '../../core/services/district-context.service';
import { LayoutSharedModule } from '../../shared/layout-shared.module';
import { FooterComponent } from '../footer/footer.component';
import { HeaderComponent } from '../header/header.component';
import { SidebarComponent } from '../sidebar/sidebar.component';
import { ThemeCustomizerComponent } from '../theme-customizer/theme-customizer.component';

@Component({
    selector: 'app-layout',
    templateUrl: './app-layout.component.html',
    standalone: true,
    imports: [
        CommonModule,
        RouterModule,
        TranslateModule,
        LayoutSharedModule,
        SidebarComponent,
        HeaderComponent,
        FooterComponent,
        ThemeCustomizerComponent,
    ],
})
export class AppLayout implements OnInit, OnDestroy {
    private readonly destroyRef = inject(DestroyRef);

    store: any = {};
    showTopButton = false;

    private animationElement: Element | null = null;

    private readonly onWindowScroll = (): void => {
        this.showTopButton =
            document.body.scrollTop > 50 || document.documentElement.scrollTop > 50;
    };

    private readonly onAnimationEnd = (): void => {
        this.service.changeAnimation('remove');
    };

    constructor(
        public translate: TranslateService,
        public storeData: Store<any>,
        private service: AppInitializerService,
        private router: Router,
        private districtContext: DistrictContextService,
        private auth: AuthService,
    ) {
        this.initStore();
    }

    ngOnInit(): void {
        this.districtContext
            .initialize()
            .pipe(
                switchMap(() => {
                    if (this.auth.hasFixedDistrictFromActiveRole()) {
                        return this.districtContext.syncToActiveRole();
                    }
                    return of(undefined);
                }),
                switchMap(() => {
                    if (!this.districtContext.shouldRedirectToRoleDashboard(this.router.url)) {
                        return of(null);
                    }
                    return this.districtContext.ensureRoleDashboardRoute();
                }),
                takeUntilDestroyed(this.destroyRef),
            )
            .subscribe((route) => {
                if (route?.length) {
                    void this.router.navigate(route, { replaceUrl: true });
                }
            });
        this.initAnimation();
        window.addEventListener('scroll', this.onWindowScroll);
    }

    ngOnDestroy(): void {
        window.removeEventListener('scroll', this.onWindowScroll);
        this.animationElement?.removeEventListener('animationend', this.onAnimationEnd);
        this.animationElement = null;
    }

    private initAnimation(): void {
        this.service.changeAnimation();
        this.router.events
            .pipe(
                filter((event): event is NavigationEnd => event instanceof NavigationEnd),
                takeUntilDestroyed(this.destroyRef),
            )
            .subscribe(() => {
                this.service.changeAnimation();
            });

        this.router.events
            .pipe(
                filter((event): event is NavigationEnd => event instanceof NavigationEnd),
                switchMap(() => {
                    if (!this.districtContext.shouldRedirectToRoleDashboard(this.router.url)) {
                        return of(null);
                    }
                    return this.districtContext.ensureRoleDashboardRoute();
                }),
                takeUntilDestroyed(this.destroyRef),
            )
            .subscribe((route) => {
                if (route?.length) {
                    void this.router.navigate(route, { replaceUrl: true });
                }
            });

        this.animationElement = document.querySelector('.animation');
        this.animationElement?.addEventListener('animationend', this.onAnimationEnd);
    }

    private initStore(): void {
        this.storeData
            .select((d: any) => d.index)
            .pipe(takeUntilDestroyed(this.destroyRef))
            .subscribe((d: any) => {
                this.store = d;
            });
    }

    goToTop(): void {
        document.body.scrollTop = 0;
        document.documentElement.scrollTop = 0;
    }
}
