import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';

import { AuthService } from '../services/auth.service';

/** Waits for the session to be resumed from the refresh cookie on a cold deep link. */
export const authGuard: CanActivateFn = async (_route, state) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  await auth.restore();
  return auth.isLoggedIn() ? true : router.createUrlTree(['/login'], { queryParams: { next: state.url } });
};

/** UX only: the API checks the admin role itself on every call. */
export const adminGuard: CanActivateFn = async () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  await auth.restore();
  return auth.isAdmin() ? true : router.createUrlTree(['/map']);
};
