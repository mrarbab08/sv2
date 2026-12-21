import { HttpContextToken } from '@angular/common/http';

/**
 * Set on requests whose failure is handled locally (for example optional
 * background widgets). The error interceptor still reports the error, but it
 * does not navigate away from the current page on 401/403.
 */
export const SKIP_ERROR_REDIRECT = new HttpContextToken<boolean>(() => false);
