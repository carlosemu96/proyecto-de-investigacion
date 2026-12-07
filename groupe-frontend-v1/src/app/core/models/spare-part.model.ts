/** Spare part / inventory item returned by the API */
export interface SparePart {
  id: string;
  /** Stock keeping unit code (se guarda en mayúsculas) */
  sku: string;
  name: string;
  /** Código de categoría del catálogo, p. ej. FILTERS, BRAKES, ENGINE */
  category: string;
  /** Marca del catálogo estandarizado (nombre canónico) */
  brand?: string;
  /** Current stock quantity */
  stock: number;
  /** Minimum acceptable stock before alert is triggered */
  minStock: number;
  /** Unit cost in local currency */
  unitCost: number;
  /** Tiempo de entrega del proveedor en días (opcional; si falta se usa el general) */
  leadTimeDays?: number | null;
}

/** Categoría del catálogo estandarizado */
export interface PartCategoryOption {
  code: string;
  label: string;
}

/** Marca del catálogo estandarizado */
export interface Brand {
  id: string;
  name: string;
  normalizedKey?: string;
  active: boolean;
}

/** Catálogo de categorías (igual al enum PartCategory del backend) */
export const PART_CATEGORIES: PartCategoryOption[] = [
  { code: 'FILTERS', label: 'Filtros' },
  { code: 'FLUIDS', label: 'Lubricantes y fluidos' },
  { code: 'BRAKES', label: 'Frenos' },
  { code: 'ENGINE', label: 'Motor' },
  { code: 'IGNITION', label: 'Encendido' },
  { code: 'ELECTRICAL', label: 'Sistema eléctrico' },
  { code: 'SUSPENSION', label: 'Suspensión y dirección' },
  { code: 'TIRES', label: 'Neumáticos' },
  { code: 'TRANSMISSION', label: 'Transmisión' },
  { code: 'COOLING', label: 'Refrigeración' },
  { code: 'BELTS', label: 'Correas y mangueras' },
  { code: 'BODY', label: 'Carrocería y accesorios' },
  { code: 'OTHER', label: 'Otros' }
];

/** Etiqueta en español de un código de categoría (o el texto original si no está en el catálogo) */
export function categoryLabel(code: string | null | undefined): string {
  if (!code) return '';
  return PART_CATEGORIES.find(c => c.code === code)?.label ?? code;
}

/** Clave de comparación: ignora mayúsculas, acentos, espacios y guiones (igual que el backend) */
export function brandKey(value: string | null | undefined): string {
  return (value ?? '')
    .normalize('NFD')
    .replace(/[̀-ͯ]/g, '')
    .toLowerCase()
    .replace(/[^a-z0-9]/g, '');
}

/** Mock spare parts for UI development */
export const MOCK_SPARE_PARTS: SparePart[] = [
  { id: '1', sku: 'FLT-001', name: 'Filtro de aceite', category: 'FILTERS', brand: 'Mann-Filter', stock: 15, minStock: 10, unitCost: 8.50 },
  { id: '2', sku: 'BRK-001', name: 'Juego de pastillas de freno', category: 'BRAKES', brand: 'Brembo', stock: 4, minStock: 6, unitCost: 45.00 },
  { id: '3', sku: 'ENG-001', name: 'Bujía', category: 'IGNITION', brand: 'NGK', stock: 30, minStock: 20, unitCost: 5.00 },
  { id: '4', sku: 'TRS-001', name: 'Aceite de transmisión', category: 'FLUIDS', brand: 'Castrol', stock: 2, minStock: 5, unitCost: 22.00 },
  { id: '5', sku: 'AIR-001', name: 'Filtro de aire', category: 'FILTERS', brand: 'Bosch', stock: 12, minStock: 8, unitCost: 12.75 }
];

export const MOCK_BRANDS: Brand[] = [
  'ACDelco', 'Bosch', 'Brembo', 'Bridgestone', 'Castrol', 'Champion', 'Dayco', 'Denso', 'Febi Bilstein', 'Fram',
  'Gates', 'Genérico', 'Goodyear', 'KYB', 'Mann-Filter', 'Michelin', 'Mobil', 'Monroe', 'Moog', 'Mopar',
  'Motorcraft', 'NGK', 'Pirelli', 'Purolator', 'Shell', 'SKF', 'Toyota Genuine Parts', 'TRW', 'Valvoline', 'Wix'
].map((name, i) => ({ id: String(i + 1), name, normalizedKey: brandKey(name), active: true }));
