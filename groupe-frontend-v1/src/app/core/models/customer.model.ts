/** Cliente propietario de vehículos (GET /customers) */
export interface Customer {
  id: string;
  name: string;
  /** Cédula o RIF */
  documentId?: string | null;
  /** NATURAL (persona) o COMPANY (empresa) */
  customerType: 'NATURAL' | 'COMPANY';
  contactName?: string | null;
  email?: string | null;
  /** Teléfono internacional, solo dígitos (584141234567) */
  phone?: string | null;
  address?: string | null;
  notifyEmail: boolean;
  notifyWhatsapp: boolean;
  notes?: string | null;
  createdAt?: string;
}

/** Teléfono legible: 584141234567 -> +58 414-1234567 */
export function formatPhone(phone?: string | null): string {
  if (!phone) return '';
  if (phone.startsWith('58') && phone.length === 12) {
    return `+58 ${phone.slice(2, 5)}-${phone.slice(5)}`;
  }
  return `+${phone}`;
}

export const MOCK_CUSTOMERS: Customer[] = [
  {
    id: 'c1', name: 'Transporte Los Andes C.A.', documentId: 'J-40123456-7', customerType: 'COMPANY',
    contactName: 'María González', email: 'logistica@losandes.example.com', phone: '584141234567',
    address: 'Caracas', notifyEmail: true, notifyWhatsapp: true
  },
  {
    id: 'c2', name: 'Carlos Rodríguez', documentId: 'V-12345678', customerType: 'NATURAL',
    email: 'carlos.rodriguez@example.com', phone: '584241112233', notifyEmail: true, notifyWhatsapp: true
  }
];
