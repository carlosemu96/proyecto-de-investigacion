/** Usuario del sistema administrado en Keycloak (HU-02) */
export interface AppUser {
  id: string;
  username: string;
  email: string;
  firstName: string;
  lastName: string;
  enabled: boolean;
  /** admin | manager | mechanic | viewer */
  role: string;
}

export interface AppUserRequest {
  username: string;
  email: string;
  firstName: string;
  lastName: string;
  password?: string;
  role: string;
  enabled?: boolean;
}

export const ROLE_LABELS: Record<string, string> = {
  admin: 'Administrador',
  manager: 'Supervisor',
  mechanic: 'Mecánico',
  viewer: 'Consulta'
};

export const MOCK_APP_USERS: AppUser[] = [
  { id: '1', username: 'admin', email: 'admin@grupone.local', firstName: 'Demo', lastName: 'Admin', enabled: true, role: 'admin' },
  { id: '2', username: 'manager', email: 'manager@grupone.local', firstName: 'Demo', lastName: 'Supervisor', enabled: true, role: 'manager' },
  { id: '3', username: 'mecanico', email: 'mecanico@grupone.local', firstName: 'Demo', lastName: 'Mecánico', enabled: true, role: 'mechanic' },
  { id: '4', username: 'viewer', email: 'viewer@grupone.local', firstName: 'Demo', lastName: 'Viewer', enabled: true, role: 'viewer' }
];
