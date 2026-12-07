import { SparePart } from './spare-part.model';

export type MovementType =
  | 'INITIAL' | 'PURCHASE' | 'ORDER_RETURN' | 'ADJUSTMENT_IN'
  | 'ORDER_CONSUMPTION' | 'SUPPLIER_RETURN' | 'ADJUSTMENT_OUT';

export interface MovementTypeOption {
  code: MovementType;
  label: string;
  inbound: boolean;
  /** Se puede registrar a mano (los demás los genera el sistema) */
  manual: boolean;
}

/** Igual al enum MovementType del backend */
export const MOVEMENT_TYPES: MovementTypeOption[] = [
  { code: 'INITIAL', label: 'Saldo inicial', inbound: true, manual: false },
  { code: 'PURCHASE', label: 'Compra', inbound: true, manual: true },
  { code: 'ORDER_RETURN', label: 'Devolución de orden', inbound: true, manual: false },
  { code: 'ADJUSTMENT_IN', label: 'Ajuste positivo', inbound: true, manual: true },
  { code: 'ORDER_CONSUMPTION', label: 'Consumo en orden', inbound: false, manual: false },
  { code: 'SUPPLIER_RETURN', label: 'Devolución a proveedor', inbound: false, manual: true },
  { code: 'ADJUSTMENT_OUT', label: 'Ajuste negativo', inbound: false, manual: true }
];

export function movementTypeOption(code: string): MovementTypeOption | undefined {
  return MOVEMENT_TYPES.find(t => t.code === code);
}

/** Línea del kardex con el saldo resultante (costo promedio ponderado) */
export interface StockMovement {
  id: string;
  sparePartId: string;
  sku: string;
  partName: string;
  date: string;
  createdAt?: string;
  type: MovementType;
  quantity: number;
  unitCost: number;
  totalCost: number;
  balanceQuantity: number;
  averageCost: number;
  balanceValue: number;
  reference?: string;
  maintenanceRecordId?: string;
  supplier?: string;
  notes?: string;
  user?: string;
}

export interface StockMovementRequest {
  type: MovementType;
  quantity: number;
  unitCost?: number | null;
  date?: string;
  reference?: string;
  supplier?: string;
  notes?: string;
}

export interface KardexResponse {
  part: SparePart;
  from?: string | null;
  to?: string | null;
  openingQuantity: number;
  openingValue: number;
  totalIn: number;
  totalOut: number;
  totalInValue: number;
  totalOutValue: number;
  closingQuantity: number;
  closingAverageCost: number;
  closingValue: number;
  movements: StockMovement[];
}
