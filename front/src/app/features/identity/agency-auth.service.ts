import { HttpClient } from '@angular/common/http';
import { Service, inject } from '@angular/core';
import { Observable, tap } from 'rxjs';
import { AgencyAuthResponse } from './agency-auth.model';

const AGENCY_TOKEN_KEY = 'agencyToken';
const AGENCY_ID_KEY = 'agencyId';
const AGENCY_NAME_KEY = 'agencyName';

@Service()
export class AgencyAuthService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = 'http://localhost:8080/auth/agency-login';

  login(email: string): Observable<AgencyAuthResponse> {
    return this.http.post<AgencyAuthResponse>(this.apiUrl, { email }).pipe(
      tap((response) => {
        localStorage.setItem(AGENCY_TOKEN_KEY, response.token);
        localStorage.setItem(AGENCY_ID_KEY, response.agencyId);
        localStorage.setItem(AGENCY_NAME_KEY, response.agencyName);
      }),
    );
  }

  getToken(): string | null {
    return localStorage.getItem(AGENCY_TOKEN_KEY);
  }

  getAgencyId(): string | null {
    return localStorage.getItem(AGENCY_ID_KEY);
  }

  getAgencyName(): string | null {
    return localStorage.getItem(AGENCY_NAME_KEY);
  }

  isLoggedIn(): boolean {
    return this.getToken() !== null;
  }

  logout(): void {
    localStorage.removeItem(AGENCY_TOKEN_KEY);
    localStorage.removeItem(AGENCY_ID_KEY);
    localStorage.removeItem(AGENCY_NAME_KEY);
  }
}
