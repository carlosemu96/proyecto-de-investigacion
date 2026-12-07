/** Plan de mantenimiento por componente (HU-08) */
export interface MaintenancePlan {
  id: string;
  component: string;
  description?: string;
  intervalKm: number;
  intervalDays: number;
  active: boolean;
}

export type RiskLevel = 'LOW' | 'MEDIUM' | 'HIGH';

/** Predicción del próximo mantenimiento de un componente (HU-09 / HU-10) */
export interface Prediction {
  id: string;
  vehicleId: string;
  plate: string;
  vehicleLabel: string;
  component: string;
  planId: string;
  intervalKm: number;
  intervalDays: number;
  lastServiceDate: string;
  lastServiceKm: number;
  basedOnHistory: boolean;
  currentKm: number;
  /** Tasa de uso u (km/día), Ecuación 1 */
  usageKmPerDay: number | null;
  targetKm: number;
  kmRemaining: number;
  /** Días restantes d, Ecuación 2 (negativo = vencido) */
  daysRemaining: number;
  estimatedDate: string;
  estimatedKm: number;
  /** C: porcentaje consumido del intervalo (0-1) */
  intervalConsumed: number;
  /** Ff: frecuencia de fallas normalizada (0-1) */
  failureFrequency: number;
  /** IR = w1·C + w2·Ff, Ecuación 5 */
  riskIndex: number;
  riskLevel: RiskLevel;
  calculatedAt: string;
}

/** Riesgo resumido por vehículo */
export interface VehicleRisk {
  vehicleId: string;
  plate: string;
  label: string;
  riskIndex: number;
  riskLevel: RiskLevel;
  criticalComponent: string;
  nextMaintenanceDate: string | null;
  nextComponent: string;
  usageKmPerDay: number | null;
}

/** Parámetros del modelo predictivo */
export interface PredictionSettings {
  id?: string;
  intervalWeight: number;
  failureWeight: number;
  mediumThreshold: number;
  highThreshold: number;
  upcomingDays: number;
  upcomingKm: number;
}

/** Indicadores clave del dashboard (HU-12) */
export interface KpiResponse {
  from: string;
  to: string;
  vehicles: number;
  totalMaintenances: number;
  totalFailures: number;
  fleetAvailability: number;
  mtbfDays: number;
  mttrDays: number;
  plannedPercentage: number;
  failureFrequency: number;
  totalCost: number;
  highRiskVehicles: number;
  mediumRiskVehicles: number;
  lowRiskVehicles: number;
  monthly: MonthlyPoint[];
  vehicleKpis: VehicleKpi[];
}

export interface MonthlyPoint {
  /** YYYY-MM */
  month: string;
  preventive: number;
  predictive: number;
  corrective: number;
  cost: number;
}

export interface VehicleKpi {
  vehicleId: string;
  plate: string;
  label: string;
  failures: number;
  mtbfDays: number;
  mttrDays: number;
  availability: number;
  riskIndex: number | null;
  riskLevel: RiskLevel | null;
}

export const RISK_LABELS: Record<string, string> = { LOW: 'Bajo', MEDIUM: 'Medio', HIGH: 'Alto' };

/** Clases Tailwind por nivel de riesgo (código de colores verde / amarillo / rojo) */
export const RISK_CLASSES: Record<string, string> = {
  LOW: 'bg-green-100 text-green-800',
  MEDIUM: 'bg-yellow-100 text-yellow-800',
  HIGH: 'bg-red-100 text-red-800'
};

// ── Datos de ejemplo para el modo mock ──────────────────────────────────────

export const MOCK_PLANS: MaintenancePlan[] = [
  { id: '1', component: 'Cambio de aceite y filtros', description: 'Aceite de motor, filtro de aceite y revisión de fluidos', intervalKm: 5000, intervalDays: 180, active: true },
  { id: '2', component: 'Sistema de frenos', description: 'Pastillas, discos y líquido de frenos', intervalKm: 20000, intervalDays: 365, active: true },
  { id: '3', component: 'Neumáticos', description: 'Rotación, alineación y balanceo', intervalKm: 10000, intervalDays: 180, active: true },
  { id: '4', component: 'Sistema eléctrico', description: 'Batería, alternador, luces y sensores', intervalKm: 20000, intervalDays: 365, active: true },
  { id: '5', component: 'Suspensión y dirección', description: 'Amortiguadores, rótulas y terminales', intervalKm: 30000, intervalDays: 365, active: true },
  { id: '6', component: 'Correas y mangueras', description: 'Correa de distribución, accesorios y mangueras', intervalKm: 40000, intervalDays: 730, active: true }
];

function mockDate(offsetDays: number): string {
  const d = new Date();
  d.setDate(d.getDate() + offsetDays);
  return d.toISOString().slice(0, 10);
}

export const MOCK_PREDICTIONS: Prediction[] = [
  { id: 'p1', vehicleId: '4', plate: 'GHI-1123', vehicleLabel: 'Chevrolet Silverado', component: 'Cambio de aceite y filtros', planId: '1', intervalKm: 5000, intervalDays: 180, lastServiceDate: mockDate(-150), lastServiceKm: 83500, basedOnHistory: true, currentKm: 88000, usageKmPerDay: 30, targetKm: 88500, kmRemaining: 500, daysRemaining: 16, estimatedDate: mockDate(16), estimatedKm: 88480, intervalConsumed: 0.9, failureFrequency: 1, riskIndex: 0.93, riskLevel: 'HIGH', calculatedAt: new Date().toISOString() },
  { id: 'p2', vehicleId: '2', plate: 'XYZ-5678', vehicleLabel: 'Honda Civic', component: 'Sistema de frenos', planId: '2', intervalKm: 20000, intervalDays: 365, lastServiceDate: mockDate(-300), lastServiceKm: 45000, basedOnHistory: true, currentKm: 62000, usageKmPerDay: 56.7, targetKm: 65000, kmRemaining: 3000, daysRemaining: 52, estimatedDate: mockDate(52), estimatedKm: 64950, intervalConsumed: 0.85, failureFrequency: 0.5, riskIndex: 0.75, riskLevel: 'MEDIUM', calculatedAt: new Date().toISOString() },
  { id: 'p3', vehicleId: '3', plate: 'DEF-9101', vehicleLabel: 'Ford Transit', component: 'Neumáticos', planId: '3', intervalKm: 10000, intervalDays: 180, lastServiceDate: mockDate(-90), lastServiceKm: 26000, basedOnHistory: false, currentKm: 31000, usageKmPerDay: 55, targetKm: 36000, kmRemaining: 5000, daysRemaining: 90, estimatedDate: mockDate(90), estimatedKm: 35950, intervalConsumed: 0.5, failureFrequency: 0, riskIndex: 0.35, riskLevel: 'LOW', calculatedAt: new Date().toISOString() },
  { id: 'p4', vehicleId: '1', plate: 'ABC-1234', vehicleLabel: 'Toyota Corolla', component: 'Cambio de aceite y filtros', planId: '1', intervalKm: 5000, intervalDays: 180, lastServiceDate: mockDate(-40), lastServiceKm: 43000, basedOnHistory: true, currentKm: 45000, usageKmPerDay: 50, targetKm: 48000, kmRemaining: 3000, daysRemaining: 60, estimatedDate: mockDate(60), estimatedKm: 48000, intervalConsumed: 0.4, failureFrequency: 0, riskIndex: 0.28, riskLevel: 'LOW', calculatedAt: new Date().toISOString() }
];

export const MOCK_VEHICLE_RISKS: VehicleRisk[] = MOCK_PREDICTIONS.map(p => ({
  vehicleId: p.vehicleId,
  plate: p.plate,
  label: p.vehicleLabel,
  riskIndex: p.riskIndex,
  riskLevel: p.riskLevel,
  criticalComponent: p.component,
  nextMaintenanceDate: p.estimatedDate,
  nextComponent: p.component,
  usageKmPerDay: p.usageKmPerDay
}));

export const MOCK_SETTINGS: PredictionSettings = {
  intervalWeight: 0.7, failureWeight: 0.3, mediumThreshold: 0.6, highThreshold: 0.85, upcomingDays: 7, upcomingKm: 500
};

export const MOCK_KPIS: KpiResponse = {
  from: mockDate(-179), to: mockDate(0), vehicles: 4, totalMaintenances: 12, totalFailures: 3,
  fleetAvailability: 97.4, mtbfDays: 240, mttrDays: 2.5, plannedPercentage: 75, failureFrequency: 0.13,
  totalCost: 2860, highRiskVehicles: 1, mediumRiskVehicles: 1, lowRiskVehicles: 2,
  monthly: [-5, -4, -3, -2, -1, 0].map((m, i) => {
    const d = new Date(); d.setMonth(d.getMonth() + m);
    return {
      month: d.toISOString().slice(0, 7),
      preventive: [2, 1, 2, 1, 2, 1][i], predictive: [0, 1, 0, 1, 1, 1][i], corrective: [1, 0, 1, 0, 1, 0][i],
      cost: [520, 310, 640, 280, 760, 350][i]
    };
  }),
  vehicleKpis: [
    { vehicleId: '4', plate: 'GHI-1123', label: 'Chevrolet Silverado', failures: 2, mtbfDays: 90, mttrDays: 3, availability: 96.77, riskIndex: 0.93, riskLevel: 'HIGH' },
    { vehicleId: '2', plate: 'XYZ-5678', label: 'Honda Civic', failures: 1, mtbfDays: 180, mttrDays: 2, availability: 98.9, riskIndex: 0.75, riskLevel: 'MEDIUM' },
    { vehicleId: '3', plate: 'DEF-9101', label: 'Ford Transit', failures: 0, mtbfDays: 180, mttrDays: 0, availability: 100, riskIndex: 0.35, riskLevel: 'LOW' },
    { vehicleId: '1', plate: 'ABC-1234', label: 'Toyota Corolla', failures: 0, mtbfDays: 180, mttrDays: 0, availability: 100, riskIndex: 0.28, riskLevel: 'LOW' }
  ]
};
