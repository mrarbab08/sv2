import { Routes } from '@angular/router';

export const ADMIN_ROUTES: Routes = [
    {
        path: 'data-uploads',
        loadComponent: () =>
            import('./pages/data-uploads/data-uploads.component').then((m) => m.DataUploadsComponent),
        data: { title: 'Data uploads' },
    },
    {
        path: 'user-setups',
        loadComponent: () =>
            import('./pages/user-setups/user-setups.component').then((m) => m.UserSetupsComponent),
        data: { title: 'Setups' },
    },
];
