import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, of } from 'rxjs';
import { environment } from 'environments/environment';
import { AppUser, AppUserRequest, MOCK_APP_USERS } from '../models/app-user.model';

/** Administración de usuarios y roles en Keycloak a través del backend (HU-02) */
@Injectable({ providedIn: 'root' })
export class AppUserService {
  private apiUrl = `${environment.apiUrl}/users`;

  constructor(private http: HttpClient) {}

  getAll(): Observable<AppUser[]> {
    if (environment.useMockData) return of(MOCK_APP_USERS);
    return this.http.get<AppUser[]>(this.apiUrl);
  }

  create(user: AppUserRequest): Observable<AppUser> {
    if (environment.useMockData) {
      const created: AppUser = { ...user, id: Date.now().toString(), enabled: user.enabled ?? true };
      MOCK_APP_USERS.push(created);
      return of(created);
    }
    return this.http.post<AppUser>(this.apiUrl, user);
  }

  update(id: string, user: AppUserRequest): Observable<AppUser> {
    if (environment.useMockData) {
      const existing = MOCK_APP_USERS.find(u => u.id === id);
      if (existing) Object.assign(existing, { ...user, password: undefined });
      return of(existing ?? MOCK_APP_USERS[0]);
    }
    return this.http.put<AppUser>(`${this.apiUrl}/${id}`, user);
  }

  setEnabled(id: string, enabled: boolean): Observable<AppUser> {
    if (environment.useMockData) {
      const existing = MOCK_APP_USERS.find(u => u.id === id) ?? MOCK_APP_USERS[0];
      existing.enabled = enabled;
      return of(existing);
    }
    return this.http.patch<AppUser>(`${this.apiUrl}/${id}/enabled?enabled=${enabled}`, null);
  }
}
