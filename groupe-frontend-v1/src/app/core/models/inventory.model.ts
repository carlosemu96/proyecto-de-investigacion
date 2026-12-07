export type StockStatus = 'RED' | 'YELLOW' | 'GREEN';

/** EOQ, punto de reorden y semáforo de un repuesto (GET /inventory/planning) */
export interface PartPlanning {
  sparePartId: string;
  sku: string;
  name: string;
  category: string;
  brand?: string | null;
  stock: number;
  minStock: number;
  unitCost: number;
  hasDemand: boolean;
  consumedUnits: number;
  analysisDays: number;
  /** D: demanda anual */
  annualDemand: number;
  /** d: demanda diaria */
  dailyDemand: number;
  demandStdDev: number;
  /** L: tiempo de entrega (días) */
  leadTimeDays: number;
  /** S: costo por pedido */
  orderCost: number;
  /** H: costo anual de mantener una unidad */
  holdingCost: number;
  /** Q*: lote económico */
  eoq: number | null;
  ordersPerYear: number | null;
  cycleDays: number | null;
  safetyStock: number;
  reorderPoint: number;
  yellowLimit: number;
  coverageDays: number | null;
  daysUntilReorder: number | null;
  reorderDate: string | null;
  annualOrderingCost: number | null;
  annualHoldingCost: number | null;
  annualTotalCost: number | null;
  suggestedOrder: number;
  status: StockStatus;
  statusLabel: string;
  recommendation: string;
}

export interface InventorySettings {
  orderCost: number;
  holdingRate: number;
  defaultLeadTimeDays: number;
  serviceLevel: number;
  analysisDays: number;
}

export interface VehicleUsage {
  rank: number;
  vehicleId: string;
  plate: string;
  vehicleLabel: string;
  owner?: string | null;
  orders: number;
  corrective: number;
  preventive: number;
  partsUnits: number;
  partsCost: number;
  recurrent: boolean;
}

export interface PartConsumption {
  sparePartId: string;
  sku: string;
  name: string;
  category: string;
  brand?: string | null;
  stock: number;
  entries: number;
  entriesValue: number;
  exits: number;
  exitsValue: number;
  consumedInOrders: number;
  consumedByRecurrent: number;
  recurrentShare: number;
  vehiclesUsing: number;
  topVehicles: string[];
  averageStock: number | null;
  rotation: number | null;
  daysOfInventory: number | null;
  abcClass: 'A' | 'B' | 'C';
  valueShare: number;
  stockStatus: StockStatus | null;
  eoq: number | null;
  reorderPoint: number;
}

export interface AbcClass {
  abcClass: 'A' | 'B' | 'C';
  parts: number;
  partsShare: number;
  value: number;
  valueShare: number;
}

export interface ConsumptionAnalysis {
  from: string;
  to: string;
  topVehicles: number;
  totalOrders: number;
  recurrentOrders: number;
  recurrentOrdersShare: number;
  vehicles: VehicleUsage[];
  parts: PartConsumption[];
  abc: AbcClass[];
}

/** Colores y textos del semáforo */
export const STOCK_STATUS: Record<StockStatus, { label: string; dot: string; chip: string; help: string }> = {
  RED: {
    label: 'Pedir ya', dot: 'bg-red-500', chip: 'bg-red-100 text-red-800',
    help: 'El stock está en el punto de reorden o por debajo: hay que pedir ahora'
  },
  YELLOW: {
    label: 'Preparar pedido', dot: 'bg-amber-400', chip: 'bg-amber-100 text-amber-800',
    help: 'Llegará al punto de reorden dentro de un tiempo de entrega'
  },
  GREEN: {
    label: 'Suficiente', dot: 'bg-green-500', chip: 'bg-green-100 text-green-800',
    help: 'Stock por encima de la zona de reposición'
  }
};
