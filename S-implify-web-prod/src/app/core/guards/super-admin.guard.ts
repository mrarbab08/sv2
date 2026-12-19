import { Injectable } from '@angular/core';
import { CanActivate, Router, UrlTree } from '@angular/router';
import { AuthService } from '../services/auth.service';

/** Blocks user administration for every role except SuperAdmin. */
@Injectable({
    providedIn: 'root',
})
export class SuperAdminGuard implements CanActivate {
    constructor(
        private authService: AuthService,
        private router: Router,
    ) {}

    canActivate(): boolean | UrlTree {
        if (this.authService.isSuperAdminRole()) {
            return true;
        }
        return this.router.createUrlTree(['/dashboard']);
    }
}
