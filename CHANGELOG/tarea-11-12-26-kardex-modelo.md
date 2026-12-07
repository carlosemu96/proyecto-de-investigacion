PROBLEMA:
Al registrar un vehículo la marca y el modelo eran texto libre. El inventario solo guardaba la existencia actual de cada repuesto, sin historial de entradas, salidas ni costo. Tampoco había forma de medir qué tan preciso es el modelo predictivo ni datos de prueba que cubrieran todos los escenarios.

RESOLUCION:
- **Catálogo de vehículos** (46 marcas, 381 modelos):
  - La marca se elige del catálogo con autocompletado; el modelo se filtra según la marca elegida y se puede escribir.
  - La marca y el modelo se guardan con la grafía oficial y la patente en mayúsculas.
  - Endpoints /vehicle-catalog y /vehicle-catalog/models.
- **Kardex valorizado** con costo promedio ponderado (colección stock_movements):
  - Tipos de movimiento: saldo inicial, compra, devolución de orden, ajuste positivo, consumo en orden, devolución a proveedor y ajuste negativo.
  - Al completar una orden se registra el consumo enlazado a la orden; al cancelarla o eliminarla los repuestos regresan al inventario.
  - Las ediciones de stock quedan como ajustes.
  - Validaciones: no se admiten salidas mayores que la existencia ni fechas futuras o anteriores al último movimiento.
  - Saldo inicial automático para los repuestos existentes.
  - Detalle de kardex con filtro de periodo, registro de compras, devoluciones y ajustes, bitácora general de movimientos y reporte de kardex en PDF y Excel.
- **Evaluación del modelo predictivo** (backtesting), con pantalla "Precisión del Modelo" y reporte PDF/Excel:
  - Se recalcula la predicción con los datos disponibles 30 días antes de cada servicio real y se mide el error: MAE, RMSE, mediana, sesgo, % dentro de ±7/15/30 días, MAE en km y resultados por componente.
  - Se arma una matriz de confusión mensual del nivel de riesgo frente a las intervenciones reales: precisión, recall, especificidad, exactitud y F1.
- **Datos de prueba** (solo administrador, prefijo DEMO-): 12 vehículos y 8 repuestos con 18 meses de historia que cubren:
  - Uso alto y bajo.
  - Servicios puntuales, tardíos y anticipados.
  - Vencimientos por km y por tiempo.
  - Fallas frecuentes.
  - Vehículo sin historial, sin lecturas, en taller, con orden vencida e inactivo.
  - Orden cancelada y registro heredado.
  - Stock bajo, stock en cero, repuesto sin marca, devoluciones y ajustes.
- **Pruebas unitarias** nuevas: StockMovementServiceTest y ModelEvaluationServiceTest. También se amplió MaintenanceRecordServiceTest (consumo y devolución por orden).

RESULTADO:
- Registrar un vehículo es más rápido y los datos quedan uniformes.
- Cada repuesto tiene trazabilidad completa de entradas y salidas, con su valor de inventario.
- La precisión del modelo predictivo se puede medir y documentar en el Capítulo IV. Con los datos de prueba: MAE de 8,1 días y 87,6 % de aciertos dentro de ±15 días.
