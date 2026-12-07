export type NotificationChannel = 'EMAIL' | 'WHATSAPP';
export type NotificationStatus = 'SENT' | 'SIMULATED' | 'FAILED' | 'MANUAL';

/** Aviso de mantenimiento enviado (o generado) para un cliente */
export interface CustomerNotification {
  id: string;
  customerId: string;
  customerName: string;
  vehicleId: string;
  plate: string;
  vehicleLabel: string;
  channel: NotificationChannel;
  status: NotificationStatus;
  /** OVERDUE | UPCOMING | MIXED */
  reason: string;
  components: string[];
  recipient: string;
  subject?: string;
  body: string;
  whatsappUrl?: string;
  error?: string;
  automatic: boolean;
  requestedBy?: string;
  createdAt: string;
}

export interface NotificationRunSummary {
  evaluatedVehicles: number;
  sent: number;
  simulated: number;
  failed: number;
  skippedNoContact: number;
}

export interface WhatsappMessage {
  customerName: string;
  phone: string;
  message: string;
  url: string;
}

export const NOTIFICATION_STATUS_LABELS: Record<NotificationStatus, string> = {
  SENT: 'Enviado',
  SIMULATED: 'Simulado (sin servidor de correo)',
  FAILED: 'Fallido',
  MANUAL: 'WhatsApp generado'
};

export const NOTIFICATION_REASON_LABELS: Record<string, string> = {
  OVERDUE: 'Vencido',
  UPCOMING: 'Próximo',
  MIXED: 'Vencido y próximo'
};
