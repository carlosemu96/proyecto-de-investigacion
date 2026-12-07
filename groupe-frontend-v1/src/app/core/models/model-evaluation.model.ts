/** Resultado del backtesting del modelo predictivo (GET /model-evaluation) */
export interface ModelEvaluation {
  generatedAt: string;
  from?: string | null;
  to?: string | null;
  leadDays: number;
  horizonDays: number;
  riskThreshold: 'MEDIUM' | 'HIGH';
  regression: RegressionMetrics;
  byComponent: ComponentMetrics[];
  errorDistribution: ErrorBucket[];
  classification: ClassificationMetrics;
  samples: EvaluationSample[];
  interpretation: string[];
}

export interface RegressionMetrics {
  samples: number;
  maeDays: number | null;
  rmseDays: number | null;
  medianAbsDays: number | null;
  biasDays: number | null;
  within7: number | null;
  within15: number | null;
  within30: number | null;
  kmSamples: number;
  maeKm: number | null;
  rmseKm: number | null;
  biasKm: number | null;
  precisionScore: number | null;
}

export interface ComponentMetrics {
  component: string;
  samples: number;
  maeDays: number | null;
  biasDays: number | null;
  within15: number | null;
  maeKm: number | null;
}

export interface ErrorBucket {
  label: string;
  from: number;
  to: number;
  count: number;
}

export interface ClassificationMetrics {
  evaluations: number;
  truePositives: number;
  falsePositives: number;
  trueNegatives: number;
  falseNegatives: number;
  precision: number | null;
  recall: number | null;
  specificity: number | null;
  accuracy: number | null;
  f1: number | null;
}

export interface EvaluationSample {
  vehicleId: string;
  plate: string;
  vehicleLabel: string;
  component: string;
  previousService: string;
  asOf: string;
  estimatedDate: string;
  actualDate: string;
  errorDays: number;
  targetKm: number | null;
  actualKm: number | null;
  errorKm: number | null;
  riskIndex: number | null;
  riskLevel: string | null;
  maintenanceType: string | null;
}

export interface ModelEvaluationOptions {
  from?: string;
  to?: string;
  vehicleId?: string;
  leadDays?: number;
  horizonDays?: number;
  threshold?: 'MEDIUM' | 'HIGH';
}

/** Ejemplo para el modo sin backend (cifras obtenidas con los datos de prueba) */
export const MOCK_MODEL_EVALUATION: ModelEvaluation = {
  generatedAt: new Date().toISOString(),
  leadDays: 30,
  horizonDays: 30,
  riskThreshold: 'MEDIUM',
  regression: {
    samples: 186, maeDays: 8.1, rmseDays: 22.68, medianAbsDays: 2, biasDays: -4.92,
    within7: 83.87, within15: 87.63, within30: 93.01, kmSamples: 185, maeKm: 514.85, rmseKm: 1493.86,
    biasKm: -114.15, precisionScore: 87.63
  },
  byComponent: [
    { component: 'Cambio de aceite y filtros', samples: 91, maeDays: 4.67, biasDays: -2.52, within15: 90.11, maeKm: 285.64 },
    { component: 'Neumáticos', samples: 39, maeDays: 6.44, biasDays: -2.85, within15: 87.18, maeKm: 637.67 },
    { component: 'Filtro de aire', samples: 23, maeDays: 20.65, biasDays: -16.13, within15: 78.26, maeKm: 639.23 },
    { component: 'Sistema eléctrico', samples: 13, maeDays: 12.23, biasDays: -1.15, within15: 84.62, maeKm: 886.77 },
    { component: 'Sistema de frenos', samples: 11, maeDays: 8.45, biasDays: -8.27, within15: 90.91, maeKm: 520.82 }
  ],
  errorDistribution: [
    { label: '< -60', from: -100000, to: -61, count: 6 },
    { label: '-60 a -31', from: -60, to: -31, count: 4 },
    { label: '-30 a -16', from: -30, to: -16, count: 9 },
    { label: '-15 a -8', from: -15, to: -8, count: 1 },
    { label: '±7', from: -7, to: 7, count: 156 },
    { label: '8 a 15', from: 8, to: 15, count: 6 },
    { label: '16 a 30', from: 16, to: 30, count: 0 },
    { label: '31 a 60', from: 31, to: 60, count: 3 },
    { label: '> 60', from: 61, to: 100000, count: 1 }
  ],
  classification: {
    evaluations: 1416, truePositives: 97, falsePositives: 192, trueNegatives: 981, falseNegatives: 146,
    precision: 33.56, recall: 39.92, specificity: 83.63, accuracy: 76.13, f1: 36.46
  },
  samples: [],
  interpretation: [
    'Datos de ejemplo del modo sin backend. Cargue los datos de prueba en Configuración para calcular las métricas reales.'
  ]
};
