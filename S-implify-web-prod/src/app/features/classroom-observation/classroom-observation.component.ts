import { Component, computed, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { DomSanitizer, type SafeResourceUrl } from '@angular/platform-browser';
import { distinctUntilChanged, map } from 'rxjs/operators';
import { environment } from '../../../environments/environment';
import { DistrictContextService } from '../../core/services/district-context.service';

/**
 * Classroom Observation (Aurora v2) — the complete V5 experience runs as a same-origin
 * document inside the portal shell, keeping the S-implify sidebar/topbar while reusing the
 * exact prototype markup, routing, charts, validation and API wiring.
 *
 * The document itself hides its duplicate sidebar/topbar when `embed=1` and uses the V5
 * Classroom Observation API for every figure. No demo records are shipped in the page.
 *
 * The academic year is owned by the portal header (`DistrictContextService.selection$`).
 * This component passes that exact year into the document and recreates the iframe whenever
 * it changes, so the whole module and all of its in-memory state (filters, pagination,
 * dialogs, cached rows) starts clean for the newly selected year.
 */
@Component({
    selector: 'app-classroom-observation',
    standalone: true,
    template: `
        <div class="co-embed">
            @if (frameUrl(); as url) {
                <iframe
                    title="Classroom Observation"
                    [src]="url"
                    loading="eager"
                    referrerpolicy="same-origin"
                ></iframe>
            } @else {
                <div class="co-loading">Loading the selected academic year…</div>
            }
        </div>
    `,
    styles: [
        `
            :host {
                display: block;
            }

            .co-embed {
                width: 100%;
            }

            .co-embed iframe {
                display: block;
                width: 100%;
                height: calc(100dvh - 168px);
                min-height: 620px;
                border: 0;
                border-radius: 14px;
                background: #eef0fa;
            }

            .co-loading {
                display: grid;
                place-items: center;
                height: calc(100dvh - 168px);
                min-height: 620px;
                border-radius: 14px;
                background: #eef0fa;
                color: #5b3df5;
                font-weight: 600;
            }

            @media (max-width: 640px) {
                .co-embed iframe,
                .co-loading {
                    height: calc(100dvh - 150px);
                    min-height: 540px;
                    border-radius: 12px;
                }
            }
        `,
    ],
})
export class ClassroomObservationComponent {
    private readonly sanitizer = inject(DomSanitizer);
    private readonly districtContext = inject(DistrictContextService);

    private readonly academicYearId = toSignal(
        this.districtContext.selection$.pipe(
            map((selection) => selection.academicYearId),
            distinctUntilChanged(),
        ),
        { initialValue: null },
    );

    readonly frameUrl = computed<SafeResourceUrl | null>(() => {
        const year = this.academicYearId();
        if (year == null) return null;

        const query = new URLSearchParams({
            api: environment.apiUrl,
            embed: '1',
            academicYearId: String(year),
        });

        return this.sanitizer.bypassSecurityTrustResourceUrl(
            `assets/classroom-observation.html?${query.toString()}#/`,
        );
    });
}
