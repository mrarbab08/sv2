import { Injectable } from '@angular/core';
import { CanActivate, Router, UrlTree } from '@angular/router';
import { AuthService } from '../services/auth.service';

/** Blocks Classroom Observation for a Principal whose assignment disabled it. */
@Injectable({
    providedIn: 'root',
})
export class ClassroomObservationAccessGuard implements CanActivate {
    constructor(
        private authService: AuthService,
        private router: Router,
    ) {}

    canActivate(): boolean | UrlTree {
        if (this.authService.canAccessClassroomObservation()) {
            return true;
        }
        return this.router.createUrlTree(['/dashboard']);
    }
}
