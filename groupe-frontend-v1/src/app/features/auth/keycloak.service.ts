import { Injectable } from '@angular/core';
import Keycloak from 'keycloak-js';
import { environment } from 'environments/environment';

@Injectable({ providedIn: 'root' })
export class KeycloakService {
  private keycloak: Keycloak;

  constructor() {
    this.keycloak = new Keycloak({
      url: environment.keycloakUrl,
      realm: environment.keycloakRealm,
      clientId: environment.keycloakClientId
    });
  }

  async init(): Promise<boolean> {
    try {
      const authenticated = await this.keycloak.init({
        onLoad: 'check-sso',
        checkLoginIframe: false
      });
      return authenticated;
    } catch (error) {
      console.warn('Keycloak init failed — funcionando sin autenticación real', error);
      return false;
    }
  }

  login(): void {
    this.keycloak.login({ redirectUri: window.location.origin + '/dashboard' });
  }

  logout(): void {
    this.keycloak.logout({ redirectUri: window.location.origin + '/auth/login' });
  }

  isLoggedIn(): boolean {
    return !!this.keycloak.authenticated;
  }

  getToken(): string | undefined {
    return this.keycloak.token;
  }

  async getValidToken(): Promise<string | undefined> {
    if (!this.keycloak.authenticated) return undefined;
    try {
      await this.keycloak.updateToken(30);
      return this.keycloak.token;
    } catch {
      this.login();
      return undefined;
    }
  }

  getUsername(): string {
    return this.keycloak.tokenParsed?.['preferred_username'] ?? '';
  }

  /** Roles de realm del usuario autenticado (admin, manager, mechanic, viewer) */
  getRoles(): string[] {
    const parsed = this.keycloak.tokenParsed as { realm_access?: { roles?: string[] } } | undefined;
    return parsed?.realm_access?.roles ?? [];
  }

  hasRole(role: string): boolean {
    return this.getRoles().includes(role);
  }

  getEmail(): string {
    const parsed = this.keycloak.tokenParsed as Record<string, any> | undefined;
    return parsed?.['email'] ?? '';
  }

  /** Datos de la sesión actual tomados del token (inicio y vencimiento) */
  getSessionInfo(): { issuedAt: Date | null; expiresAt: Date | null; emailVerified: boolean } {
    const parsed = this.keycloak.tokenParsed as Record<string, any> | undefined;
    return {
      issuedAt: parsed?.['auth_time'] ? new Date(parsed['auth_time'] * 1000)
        : parsed?.['iat'] ? new Date(parsed['iat'] * 1000) : null,
      expiresAt: parsed?.['exp'] ? new Date(parsed['exp'] * 1000) : null,
      emailVerified: !!parsed?.['email_verified']
    };
  }

  /** Abre la consola de cuenta de Keycloak para editar nombre y correo */
  openAccountConsole(): void {
    this.keycloak.accountManagement();
  }

  /** Flujo de Keycloak para cambiar la contraseña; al terminar vuelve al perfil */
  changePassword(): void {
    this.keycloak.login({ action: 'UPDATE_PASSWORD', redirectUri: window.location.origin + '/profile' });
  }

  getFullName(): string {
    const parsed = this.keycloak.tokenParsed as Record<string, any> | undefined;
    return parsed?.['name'] ?? this.getUsername();
  }
}
