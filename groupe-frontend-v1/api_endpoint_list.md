# Especificacion de API del Panel Grupo NE

Este documento resume los endpoints del backend REST usados por el frontend Angular.

## Configuracion Base

- URL base: `http://localhost:8080/api/v1`
- Autenticacion real: Bearer token emitido por Keycloak `http://localhost:8081`, realm `grupone`, cliente `maintenance-web`
- Content-Type: `application/json`
- Accept: `*/*`

## Modelos TypeScript

```typescript
export interface Vehicle {
  id: string;
  plate: string;
  brand: string;
  model: string;
  year: number;
  currentMileage: number;
  status: string;
}

export interface SparePart {
  id: string;
  sku: string;
  name: string;
  category: string;
  stock: number;
  minStock: number;
  unitCost: number;
}

export interface MaintenanceRecord {
  id: string;
  vehicleId: string;
  type: 'PREVENTIVE' | 'PREDICTIVE' | 'CORRECTIVE';
  components?: string[];
  mechanic?: string;
  failureDescription?: string;
  parts?: { sparePartId: string; quantity: number }[];
  inventoryApplied?: boolean;
  plannedDate: string;
  completedDate: string;
  mileageAtService: number;
  totalCost: number;
  sparePartIds: string[];
  status: string;
  notes: string;
  createdAt: string;
}

export interface Alert {
  id: string;
  title: string;
  message: string;
  vehicleId: string;
  maintenanceRecordId: string;
  severity: string;
  status: 'OPEN' | 'RESOLVED' | string;
  createdAt: string;
  resolvedAt: string;
}

export interface DashboardSummary {
  totalVehicles: number;
  totalMaintenanceRecords: number;
  plannedMaintenances: number;
  inProgressMaintenances: number;
  completedMaintenances: number;
  lowStockParts: number;
  totalAlerts: number;
}
```

## Endpoints

### Vehiculos (`/vehicles`)

| Metodo | Ruta | Cuerpo | Respuesta |
| --- | --- | --- | --- |
| `GET` | `/vehicles` | No aplica | `Vehicle[]` |
| `GET` | `/vehicles/{id}` | No aplica | `Vehicle` |
| `POST` | `/vehicles` | `Vehicle` sin `id` | `Vehicle` |
| `PUT` | `/vehicles/{id}` | `Vehicle` | `Vehicle` |
| `DELETE` | `/vehicles/{id}` | No aplica | `void` |

Al guardar, la marca y el modelo se escriben con la grafía del catálogo ("toyota" → "Toyota", "hilux" → "Hilux") y la patente en mayúsculas.

El vehículo acepta `ownerId` (cliente propietario); el campo `owner` toma el nombre del cliente.

### Clientes (`/customers`)

| Metodo | Ruta | Cuerpo | Respuesta |
| --- | --- | --- | --- |
| `GET` | `/customers?search=` | No aplica | `Customer[]` ordenados por nombre |
| `GET` | `/customers/{id}` | No aplica | `Customer` |
| `GET` | `/customers/{id}/vehicles` | No aplica | `Vehicle[]` del cliente |
| `POST` | `/customers` | `{ name, customerType: NATURAL\|COMPANY, documentId?, contactName?, email?, phone?, address?, notifyEmail, notifyWhatsapp, notes? }` | `Customer` (manager/admin) |
| `PUT` | `/customers/{id}` | Igual que `POST` | `Customer` |
| `DELETE` | `/customers/{id}` | No aplica | `void` (admin; rechaza si tiene vehículos) |

### Avisos a clientes (`/notifications`)

| Metodo | Ruta | Cuerpo | Respuesta |
| --- | --- | --- | --- |
| `GET` | `/notifications?customerId=&vehicleId=&status=&channel=&from=&to=` | No aplica | `CustomerNotification[]` del más reciente al más antiguo |
| `GET` | `/notifications/status` | No aplica | `{ mailConfigured }` |
| `POST` | `/notifications/run` | No aplica | `{ evaluatedVehicles, sent, simulated, failed, skippedNoContact }` (manager/admin) |
| `POST` | `/notifications/vehicles/{vehicleId}/email` | No aplica | `CustomerNotification` (mecánico, manager, admin) |
| `POST` | `/notifications/vehicles/{vehicleId}/whatsapp` | No aplica | `{ customerName, phone, message, url }` con el enlace `wa.me` (mecánico, manager, admin) |

Estados: `SENT`, `SIMULATED` (sin servidor SMTP), `FAILED` (se reintenta en la siguiente revisión) y `MANUAL` (WhatsApp generado).

### Inventario EOQ y consumo (`/inventory`)

| Metodo | Ruta | Cuerpo | Respuesta |
| --- | --- | --- | --- |
| `GET` | `/inventory/planning?status=RED\|YELLOW\|GREEN&category=` | No aplica | `PartPlanning[]`: d, D, EOQ, SS, ROP, límite amarillo, cobertura, pedido sugerido, costo anual, semáforo y recomendación |
| `GET` | `/inventory/planning/{sparePartId}` | No aplica | `PartPlanning` |
| `GET` | `/inventory/settings` | No aplica | `{ orderCost, holdingRate, defaultLeadTimeDays, serviceLevel, analysisDays }` |
| `PUT` | `/inventory/settings` | Igual que `GET` | Parámetros guardados (solo admin) |
| `GET` | `/inventory/consumption?from=&to=&top=10` | No aplica | `ConsumptionAnalysis`: vehículos por órdenes (recurrentes), entradas/salidas, consumo de los recurrentes, rotación y ABC por repuesto |

### Catálogo de vehículos (`/vehicle-catalog`)

| Metodo | Ruta | Cuerpo | Respuesta |
| --- | --- | --- | --- |
| `GET` | `/vehicle-catalog` | No aplica | `[{ brand, models: string[] }]` (46 marcas, 381 modelos) |
| `GET` | `/vehicle-catalog/models?brand=Toyota` | No aplica | `string[]` modelos de la marca (ignora mayúsculas y acentos) |

### Repuestos (`/spare-parts`)

| Metodo | Ruta | Cuerpo | Respuesta |
| --- | --- | --- | --- |
| `GET` | `/spare-parts` | No aplica | `SparePart[]` |
| `GET` | `/spare-parts/{id}` | No aplica | `SparePart` |
| `GET` | `/spare-parts/low-stock` | No aplica | `SparePart[]` |
| `POST` | `/spare-parts` | `SparePart` sin `id` | `SparePart` |
| `PUT` | `/spare-parts/{id}` | `SparePart` | `SparePart` |
| `PATCH` | `/spare-parts/{id}/stock?delta={number}` | No aplica | `SparePart` |
| `DELETE` | `/spare-parts/{id}` | No aplica | `void` (también borra su kardex) |
| `GET` | `/spare-parts/{id}/kardex?from=&to=` | No aplica | `KardexResponse` (saldo inicial, entradas, salidas, saldo final, costo promedio y movimientos) |
| `POST` | `/spare-parts/{id}/movements` | `{ type, quantity, unitCost?, date?, reference?, supplier?, notes? }` | `StockMovement` (manager/admin) |
| `GET` | `/spare-parts/movement-types` | No aplica | `[{ code, label, inbound, manual }]` |

Kardex con **costo promedio ponderado**. Tipos manuales: `PURCHASE` (exige `unitCost`), `ADJUSTMENT_IN`, `SUPPLIER_RETURN`, `ADJUSTMENT_OUT`. Los tipos `INITIAL`, `ORDER_CONSUMPTION` y `ORDER_RETURN` los genera el sistema: al crear el repuesto (saldo inicial), al completar una orden (consumo enlazado a la orden) y al cancelar o eliminar una orden completada (devolución). El `PUT` y el `PATCH .../stock` registran la diferencia de stock como ajuste. Las salidas no pueden superar la existencia y la fecha no puede ser futura ni anterior al último movimiento.

### Movimientos de inventario (`/stock-movements`)

| Metodo | Ruta | Cuerpo | Respuesta |
| --- | --- | --- | --- |
| `GET` | `/stock-movements?from=&to=&type=&sparePartId=&maintenanceRecordId=` | No aplica | `StockMovement[]` del más reciente al más antiguo |

### Registros de Mantenimiento (`/maintenance-records`)

| Metodo | Ruta | Cuerpo | Respuesta |
| --- | --- | --- | --- |
| `GET` | `/maintenance-records?overdue={boolean}` | No aplica | `MaintenanceRecord[]` |
| `GET` | `/maintenance-records/{id}` | No aplica | `MaintenanceRecord` |
| `POST` | `/maintenance-records` | `MaintenanceRecord` | `MaintenanceRecord` |
| `PUT` | `/maintenance-records/{id}` | `MaintenanceRecord` | `MaintenanceRecord` |
| `DELETE` | `/maintenance-records/{id}` | No aplica | `void` |

### Alertas (`/alerts`)

| Metodo | Ruta | Cuerpo | Respuesta |
| --- | --- | --- | --- |
| `GET` | `/alerts?openOnly={boolean}` | No aplica | `Alert[]` |
| `GET` | `/alerts/{id}` | No aplica | `Alert` |
| `POST` | `/alerts` | `Alert` sin `id` | `Alert` |
| `PATCH` | `/alerts/{id}/status?status={string}` | No aplica | `Alert` |
| `DELETE` | `/alerts/{id}` | No aplica | `void` |

### Dashboard (`/dashboard`)

| Metodo | Ruta | Cuerpo | Respuesta |
| --- | --- | --- | --- |
| `GET` | `/dashboard/summary` | No aplica | `DashboardSummary` |
| `GET` | `/dashboard/kpis?from=YYYY-MM-DD&to=YYYY-MM-DD` | No aplica | `KpiResponse` (disponibilidad, MTBF, MTTR, % planificado, frecuencia de fallas, tendencia mensual, KPI por vehiculo) |

### Kilometraje (`/vehicles/{id}/mileage`)

| Metodo | Ruta | Cuerpo | Respuesta |
| --- | --- | --- | --- |
| `GET` | `/vehicles/{id}/mileage` | No aplica | `MileageReading[]` |
| `POST` | `/vehicles/{id}/mileage` | `{ date?, mileage }` | `Vehicle` (rechaza lecturas menores que la anterior) |

### Catalogo de repuestos

| Metodo | Ruta | Cuerpo | Respuesta |
| --- | --- | --- | --- |
| `GET` | `/spare-parts?categories=FILTERS&categories=BRAKES&brand=Bosch` | No aplica | `SparePart[]` filtrados |
| `GET` | `/spare-parts/category-catalog` | No aplica | `{ code, label }[]` |
| `GET` | `/spare-parts/brands` | No aplica | `string[]` marcas en uso |
| `GET` | `/brands?activeOnly={boolean}` | No aplica | `Brand[]` |
| `POST` | `/brands` | `{ name }` | `Brand` (409/400 si ya existe con otra escritura) |
| `PUT` | `/brands/{id}` | `{ name?, active? }` | `Brand` (renombrar actualiza los repuestos) |
| `DELETE` | `/brands/{id}` | No aplica | `void` (solo si no esta en uso) |

`SparePart` incluye `brand` (obligatoria, del catalogo) y `category` (codigo del catalogo).

### Planes de mantenimiento (`/maintenance-plans`)

| Metodo | Ruta | Cuerpo | Respuesta |
| --- | --- | --- | --- |
| `GET` | `/maintenance-plans` | No aplica | `MaintenancePlan[]` |
| `POST` | `/maintenance-plans` | `MaintenancePlan` sin `id` | `MaintenancePlan` (solo admin) |
| `PUT` | `/maintenance-plans/{id}` | `MaintenancePlan` | `MaintenancePlan` (solo admin) |
| `DELETE` | `/maintenance-plans/{id}` | No aplica | `void` (solo admin) |

### Analisis predictivo (`/predictions`)

| Metodo | Ruta | Cuerpo | Respuesta |
| --- | --- | --- | --- |
| `GET` | `/predictions?vehicleId=&level=LOW\|MEDIUM\|HIGH` | No aplica | `Prediction[]` ordenadas por riesgo |
| `GET` | `/predictions/vehicles` | No aplica | `VehicleRisk[]` |
| `POST` | `/predictions/recalculate` | No aplica | `{ predictions, alertsCreated }` |
| `GET` | `/predictions/settings` | No aplica | `PredictionSettings` |
| `PUT` | `/predictions/settings` | `PredictionSettings` | `PredictionSettings` (solo admin) |

### Reportes (`/reports`)

| Metodo | Ruta | Cuerpo | Respuesta |
| --- | --- | --- | --- |
| `GET` | `/reports/{maintenance\|kpis\|parts\|kardex\|model\|inventory\|consumption}?format=pdf\|xlsx&from=&to=&vehicleId=&maintenanceType=&sparePartId=&category=` | No aplica | Archivo PDF o XLSX. `parts` + `sparePartId` = reporte de un solo repuesto; `kardex` exige `sparePartId`; `model` = precisión del modelo predictivo; `inventory` = EOQ y semáforo (acepta `category`); `consumption` = consumo por vehículos recurrentes; `category` acota el consumo |

### Precisión del modelo (`/model-evaluation`)

| Metodo | Ruta | Cuerpo | Respuesta |
| --- | --- | --- | --- |
| `GET` | `/model-evaluation?from=&to=&vehicleId=&leadDays=30&horizonDays=30&threshold=MEDIUM\|HIGH` | No aplica | `ModelEvaluation`: métricas de error (MAE, RMSE, mediana, sesgo, % dentro de ±7/15/30 días, MAE km), métricas por componente, distribución del error, matriz de confusión (VP, FP, VN, FN, precisión, recall, especificidad, exactitud, F1), detalle por servicio e interpretación |

### Datos de prueba (`/demo-data`)

| Metodo | Ruta | Cuerpo | Respuesta |
| --- | --- | --- | --- |
| `GET` | `/demo-data` | No aplica | `{ loaded, vehicles, parts, scenarios[] }` |
| `POST` | `/demo-data` | No aplica | Genera (o regenera) los datos `DEMO-` (solo admin) |
| `DELETE` | `/demo-data` | No aplica | Elimina solo los registros `DEMO-` (solo admin) |

### Asistente de IA (`/ai`)

| Metodo | Ruta | Cuerpo | Respuesta |
| --- | --- | --- | --- |
| `GET` | `/ai/status` | No aplica | `{ configured, model }` |
| `POST` | `/ai/chat` | `{ messages: [{ role: 'user'\|'assistant', content }] }` | `{ reply, model, configured }` |

### Usuarios (`/users`, solo admin)

| Metodo | Ruta | Cuerpo | Respuesta |
| --- | --- | --- | --- |
| `GET` | `/users` | No aplica | `AppUser[]` |
| `GET` | `/users/status` | No aplica | `{ configured, roles }` |
| `POST` | `/users` | `{ username, email, firstName, lastName, password, role }` | `AppUser` |
| `PUT` | `/users/{id}` | `{ username, email, firstName, lastName, password?, role, enabled }` | `AppUser` |
| `PATCH` | `/users/{id}/enabled?enabled={boolean}` | No aplica | `AppUser` |

## Directrices de Integracion Angular

1. Usar `environment.apiUrl` para la URL base.
2. Usar `HttpClient` con `Observable<T>`.
3. En modo real, adjuntar `Authorization: Bearer <token>` desde `KeycloakService`.
4. Enviar `delta` y `status` como query params en los endpoints `PATCH`; no enviar body JSON.
5. En modo real, `/users` usa `/api/v1/users` (administracion de Keycloak); en modo mock usa los datos locales.
