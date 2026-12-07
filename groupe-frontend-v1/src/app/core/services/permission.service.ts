import { Injectable } from '@angular/core';
import { environment } from 'environments/environment';
import { KeycloakService } from '../../features/auth/keycloak.service';

/**
 * Permisos de la interfaz según los roles de Keycloak:
 * admin (Administrador), manager (Supervisor), mechanic (Mecánico), viewer (Consulta).
 * Replica las reglas del backend para ocultar acciones no permitidas.
 */
@Injectable({ providedIn: 'root' })
export class PermissionService {
  constructor(private keycloak: KeycloakService) {}

  private has(...roles: string[]): boolean {
    if (environment.useMockData) return true;
    return roles.some(role => this.keycloak.hasRole(role));
  }

  isAdmin(): boolean {
    return this.has('admin');
  }

  /** Crear/editar vehículos, repuestos y recalcular predicciones */
  canManage(): boolean {
    return this.has('admin', 'manager');
  }

  /** Registrar órdenes de mantenimiento y kilometraje, atender alertas */
  canOperate(): boolean {
    return this.has('admin', 'manager', 'mechanic');
  }

  canDelete(): boolean {
    return this.has('admin');
  }

  roleLabel(): string {
    if (environment.useMockData) return 'Administrador';
    if (this.keycloak.hasRole('admin')) return 'Administrador';
    if (this.keycloak.hasRole('manager')) return 'Supervisor';
    if (this.keycloak.hasRole('mechanic')) return 'Mecánico';
    return 'Consulta';
  }
}
