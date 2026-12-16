import { HttpClient } from '@angular/common/http';
import { Service, inject } from '@angular/core';
import { Observable, tap } from 'rxjs';
import { AuthResponse } from '../models/auth';

const TOKEN_KEY = 'token';
const ACCOUNT_ID_KEY = 'accountId';
const ACCOUNT_NAME_KEY = 'accountName';

@Service()
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = 'http://localhost:8080/auth/login';

  login(email: string): Observable<AuthResponse> {
    return this.http.post<AuthResponse>(this.apiUrl, { email }).pipe(
      tap((response) => {
        localStorage.setItem(TOKEN_KEY, response.token);
        localStorage.setItem(ACCOUNT_ID_KEY, response.accountId);
        localStorage.setItem(ACCOUNT_NAME_KEY, response.name);
      }),
    );
  }

  getToken(): string | null {
    return localStorage.getItem(TOKEN_KEY);
  }

  getAccountId(): string | null {
    return localStorage.getItem(ACCOUNT_ID_KEY);
  }

  getAccountName(): string | null {
    return localStorage.getItem(ACCOUNT_NAME_KEY);
  }

  isLoggedIn(): boolean {
    return this.getToken() !== null;
  }

  logout(): void {
    localStorage.removeItem(TOKEN_KEY);
    localStorage.removeItem(ACCOUNT_ID_KEY);
    localStorage.removeItem(ACCOUNT_NAME_KEY);
  }
}
