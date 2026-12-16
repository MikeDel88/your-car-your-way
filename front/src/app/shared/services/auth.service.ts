import { HttpClient } from '@angular/common/http';
import { Service, inject } from '@angular/core';
import { Observable, tap } from 'rxjs';
import { AuthResponse } from '../models/auth';

const TOKEN_KEY = 'token';

@Service()
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = 'http://localhost:8080/auth/login';

  login(email: string): Observable<AuthResponse> {
    return this.http
      .post<AuthResponse>(this.apiUrl, { email })
      .pipe(tap((response) => localStorage.setItem(TOKEN_KEY, response.token)));
  }

  getToken(): string | null {
    return localStorage.getItem(TOKEN_KEY);
  }

  isLoggedIn(): boolean {
    return this.getToken() !== null;
  }

  logout(): void {
    localStorage.removeItem(TOKEN_KEY);
  }
}
