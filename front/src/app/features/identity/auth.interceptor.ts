import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { AgencyAuthService } from './agency-auth.service';
import { AuthService } from './auth.service';

export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const authService = inject(AuthService);
  const agencyAuthService = inject(AgencyAuthService);

  // Les deux jetons peuvent coexister dans localStorage (ex. client et agence testés dans le
  // même navigateur) : se baser uniquement sur lequel est présent ferait toujours gagner le
  // jeton client, même pour les requêtes du tableau de bord agence. On choisit donc en priorité
  // selon la section de l'app à l'origine de la requête.
  const isAgencyRoute = inject(Router).url.startsWith('/agence');
  const token = isAgencyRoute
    ? (agencyAuthService.getToken() ?? authService.getToken())
    : (authService.getToken() ?? agencyAuthService.getToken());

  if (!token) {
    return next(req);
  }

  return next(
    req.clone({
      setHeaders: { Authorization: `Bearer ${token}` },
    }),
  );
};
