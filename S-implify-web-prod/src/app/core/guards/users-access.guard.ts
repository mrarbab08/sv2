import { Injectable } from '@angular/core';
import { CanActivate, Router, UrlTree } from '@angular/router';
import { AuthService } from '../services/auth.service';

/** Blocks the Users List for anyone without the Users feature (Super Admin always has it). */
@Injectable({
    providedIn: 'root',
})
export class UsersAccessGuard implements CanActivate {
    constructor(
        private authService: AuthService,
        private router: Router,
    ) {}

    canActivate(): boolean | UrlTree {
        if (this.authService.canAccessUsers()) {
            return true;
        }
        return this.router.createUrlTree(['/dashboard']);
    }
}
