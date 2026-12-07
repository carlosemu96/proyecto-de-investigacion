# Datos de prueba

Los datos de prueba se generan desde **Configuración → Datos de prueba** (rol `admin`) o con la API:

```bash
curl -X POST   -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/v1/demo-data   # generar o regenerar
curl -X DELETE -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/v1/demo-data   # eliminar
curl           -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/v1/demo-data   # estado y escenarios
```

- **Alcance:** 12 vehículos, 9 clientes, 8 repuestos, unos 290 avisos a clientes y unos 280 registros de mantenimiento a lo largo de 18 meses (540 días hasta la fecha actual).
- **Identificación:** todo usa el prefijo `DEMO-` (patentes, SKU y documento de los clientes). Eliminar los datos de prueba borra solo esos vehículos, clientes y repuestos con sus órdenes, alertas, predicciones, avisos y movimientos de kardex. Los datos reales no se modifican.
- **Reproducibilidad:** la generación es determinista (semilla fija) y relativa al día en que se ejecuta. Regenerar produce siempre los mismos escenarios, desplazados a la fecha actual.
- **Al terminar:** se recalculan las predicciones y las alertas, y se envían los avisos de mantenimiento a los clientes. Con Docker los correos llegan a Mailpit: `http://localhost:8025`.

## Cómo se simula la historia

1. Cada vehículo recorre diariamente su uso promedio con una variación aleatoria de ±15 %.
2. Se registra una lectura de odómetro por semana.
3. Para cada plan de mantenimiento activo se registra un servicio preventivo en cuanto se cumple el intervalo, en km o en días. El intervalo se multiplica por el factor del perfil: 1 = puntual, 1,3 = tardío, 0,75 = anticipado.
4. Las fallas correctivas ocurren con la frecuencia del perfil. En los demás vehículos son raras y aleatorias (aproximadamente 2 en 18 meses).
5. Las órdenes se procesan en orden cronológico. Cada orden completada descuenta sus repuestos en el kardex.
6. Cuando el stock queda por debajo del mínimo, se registra antes una compra de reposición. Los precios suben alrededor de 3,5 % en cada compra, así que el costo promedio ponderado va cambiando.

## Vehículos

| Patente | Vehículo | Uso (km/día) | Escenario | Qué se ve en el sistema |
| --- | --- | --- | --- | --- |
| DEMO-01 | Toyota Hilux 2022 | 150 | Uso intensivo, servicios puntuales. Incluye una orden **cancelada** y una orden **planificada a futuro** | Muchos servicios y buena precisión del modelo; la orden cancelada no descuenta inventario |
| DEMO-02 | Toyota Corolla 2021 | 60 | Cambio de aceite hace 75 días y sin servicios en los últimos 120 días | Cambio de aceite **próximo** (≈ 90 % del intervalo, unos 500 km restantes) |
| DEMO-03 | Chevrolet Silverado 2020 | 180 | Uso alto y sin servicios en los últimos 60 días | **Vencido por kilometraje** y alerta de riesgo |
| DEMO-04 | Ford Ranger 2019 | 15 | Uso bajo y sin servicios en los últimos 220 días | **Vencido por tiempo**, aunque no alcanzó los km |
| DEMO-05 | Mitsubishi L200 2018 | 110 | Una falla correctiva cada 40 días aproximadamente | Frecuencia de fallas máxima de la flota (Ff = 1), MTBF bajo, riesgo elevado |
| DEMO-06 | Hyundai Tucson 2023 | 70 | Solo lecturas de odómetro, **sin historial de servicios** | El modelo asume el último múltiplo del intervalo |
| DEMO-07 | Kia Rio 2020 | 55 | **Sin lecturas de odómetro** | La tasa de uso se calcula con los km de las órdenes |
| DEMO-08 | Iveco Daily 2021 | 130 | Estado "En mantenimiento" con una orden **en progreso** | La orden en curso no descuenta inventario hasta completarse |
| DEMO-09 | Nissan Frontier 2022 | 90 | Orden **planificada vencida** (hace 10 días, sin cerrar) | Aparece en órdenes vencidas |
| DEMO-10 | Renault Duster 2017 | 45 | **Inactivo**: dejó de circular hace 120 días | Sin lecturas recientes |
| DEMO-11 | Jeep Grand Cherokee 2019 | 85 | Servicios siempre **tardíos** (30 % después del intervalo) | Errores positivos en la precisión del modelo |
| DEMO-12 | Chery Tiggo 4 2023 | 65 | Servicios siempre **anticipados** (25 % antes del intervalo) e incluye un **registro heredado** que solo guarda los IDs de los repuestos | Riesgo bajo y errores negativos; compatibilidad con datos antiguos |

## Clientes propietarios

| Cliente | Tipo | Vehículos | Escenario de avisos |
| --- | --- | --- | --- |
| Transporte Los Andes C.A. | Empresa (contacto: María González) | DEMO-01, DEMO-03, DEMO-05 | Flota de alto uso: recibe correo y WhatsApp |
| Carlos Rodríguez | Persona natural | DEMO-02 | Recibe el aviso de cambio de aceite próximo y de componentes vencidos |
| Distribuidora El Sol C.A. | Empresa (contacto: Pedro Salas) | DEMO-04, DEMO-08, DEMO-09 | Empresa de reparto: recibe el aviso de vencido por tiempo |
| Ana Martínez | Persona natural | DEMO-06, DEMO-07 | **Sin teléfono**: solo correo (el botón de WhatsApp queda desactivado) |
| José Pérez | Persona natural | DEMO-10 | **Sin correo**: solo WhatsApp. Su vehículo está inactivo y no recibe avisos automáticos |
| Constructora Horizonte C.A. | Empresa (contacto: Luisa Ramírez) | DEMO-11, DEMO-12 | **No desea correos**: solo WhatsApp |
| Taxi Express Caracas C.A. | Empresa (contacto: Ramón Díaz) | — | Cliente nuevo, aún sin vehículos |
| Luis Fernández | Persona natural | — | Cliente nuevo, aún sin vehículos |
| Agropecuaria Los Llanos C.A. | Empresa (contacto: Carmen Rivas) | — | **Sin correo ni teléfono**: no se le puede avisar |

Los correos usan dominios `example.com`, que están reservados y no corresponden a personas reales.

### Historial de avisos (Monitoreo → Avisos a clientes)

Se generan unos **290 avisos** repartidos en los 18 meses:

- **Antes de cada servicio preventivo:** entre 5 y 9 días antes, se le avisó al propietario.
  - Por correo automático, si acepta correos.
  - Por WhatsApp, enviado por el usuario `manager`, si solo acepta WhatsApp.
- **Correos fallidos:** algunos fallaron (por ejemplo, "Buzón del destinatario lleno") y se reenviaron con éxito al día siguiente.
- **Servicios tardíos (DEMO-11):** el aviso llegó 30 días antes y hubo recordatorios semanales de **vencido** hasta que se atendió.
- **Hoy:** la revisión automática agrega los avisos de los vehículos con mantenimiento próximo o vencido.

Resultado aproximado: unos 200 correos enviados, unos 75 WhatsApp generados, alrededor de 12 fallidos y los avisos de hoy. El estado de los avisos de hoy depende del correo: "Enviado" con servidor de correo (con Docker, Mailpit) y "Simulado" sin él.

## Repuestos y kardex

| SKU | Repuesto | Categoría | Marca | Escenario |
| --- | --- | --- | --- | --- |
| DEMO-FLT-ACE | Filtro de aceite | Filtros | Bosch | Alta rotación: muchas compras y consumos |
| DEMO-ACE-5W30 | Aceite 5W-30 sintético (galón) | Lubricantes y fluidos | Mobil | 2 unidades por servicio; el costo promedio sube con cada compra |
| DEMO-PAS-FRE | Pastillas de freno delanteras | Frenos | Brembo | Devolución a proveedor por lote defectuoso; termina con **stock bajo** (2 con mínimo 6) |
| DEMO-FLT-AIR | Filtro de aire de motor | Filtros | Mann-Filter | Ajuste negativo por merma; termina **sin existencia** |
| DEMO-BAT-12V | Batería 12V 75Ah | Sistema eléctrico | — | **Sin marca** (dato heredado por corregir) |
| DEMO-AMO-DEL | Amortiguador delantero | Suspensión y dirección | Monroe | Devolución a proveedor de una unidad defectuosa |
| DEMO-COR-DIS | Kit de correa de distribución | Correas y mangueras | Gates | Ajuste positivo por conteo físico |
| DEMO-BUJ-IRI | Bujía de iridio | Encendido | NGK | Solo saldo inicial, sin movimientos |

Todos los repuestos empiezan con un movimiento de **saldo inicial** el primer día de la historia. Las compras de reposición llevan número de factura y proveedor.

En la simulación, la reposición histórica se hacía cuando el stock bajaba del mínimo: así se trabajaba antes del EOQ. Cada repuesto tiene su tiempo de entrega: 5 días el filtro de aceite, 7 el aceite y el filtro de aire, 10 las pastillas, 15 la batería, 20 los amortiguadores y 12 la correa. La bujía usa el general, de 7 días.

### Semáforo y EOQ resultantes

Con los parámetros por defecto (S = 20 $, i = 25 %, nivel de servicio 95 %):

| Repuesto | Semáforo | Stock | d (u/día) | EOQ | SS | ROP | Lectura |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Filtro de aire | 🔴 Rojo | 0 | 0,07 | 17 | 2 | 3 | Sin existencia: pedir de inmediato |
| Pastillas de freno | 🔴 Rojo | 2 | 0,05 | 8 | 2 | 6 | Bajo el punto de reorden |
| Batería 12V | 🔴 Rojo | 3 | 0,05 | 6 | 2 | 3 | En el punto de reorden; además, **sin marca** |
| Amortiguador | 🔴 Rojo | 5 | 0,08 | 8 | 4 | 6 | Entrega lenta (20 días): necesita más stock de seguridad |
| Filtro de aceite | 🟡 Amarillo | 7 | 0,18 | 34 | 2 | 6 | Llegará al punto de reorden en unos 5 días |
| Aceite 5W-30 | 🟢 Verde | 26 | 0,37 | 26 | 4 | 8 | Cobertura de unos 70 días |
| Correa de distribución | 🟢 Verde | 5 | 0,03 | 7 | 1 | 2 | Baja rotación |
| Bujía de iridio | 🟢 Verde | 24 | 0 | — | 0 | 8 | Sin consumo: el semáforo usa el stock mínimo |

Los cuatro repuestos en rojo generan la alerta de reposición con el pedido sugerido.

### Consumo por vehículos recurrentes

Los 5 vehículos con más órdenes del último año son DEMO-03, DEMO-01, DEMO-08, DEMO-05 y DEMO-12. Concentran el **65 %** de las órdenes y alrededor de dos tercios del consumo de casi todos los repuestos.

La clasificación ABC por valor consumido queda así:

- **Clase A, 86 % del valor:** aceite, batería, amortiguador y pastillas.
- **Clase B, 10 %:** filtros de aceite y de aire.
- **Clase C, 4 %:** correa y bujía.

## Resultados de referencia de la precisión del modelo

Con los datos de prueba y los parámetros por defecto (corte 30 días antes, horizonte de 30 días, umbral MEDIO):

| Métrica | Valor |
| --- | --- |
| Servicios evaluados | 186 |
| MAE (fecha) | 8,1 días |
| Mediana del error absoluto | 2 días |
| RMSE | 22,7 días |
| Sesgo | −4,9 días |
| Aciertos dentro de ±7 / ±15 / ±30 días | 83,9 % / 87,6 % / 93,0 % |
| MAE (kilometraje) | 515 km |
| Matriz de confusión (VP / FP / VN / FN) | 97 / 192 / 981 / 146 |
| Precisión / Recall / Especificidad / Exactitud / F1 | 33,6 % / 39,9 % / 83,6 % / 76,1 % / 36,5 % |

Por componente, el cambio de aceite y filtros (91 servicios) tiene un MAE de 4,7 días y un 90,1 % de aciertos dentro de ±15 días.

### Lectura

**Estimación de fechas.** El modelo estima bien las fechas de los componentes de alta frecuencia. Los errores grandes vienen de los vehículos con servicios tardíos o anticipados (DEMO-11 y DEMO-12): son desviaciones del mantenimiento real frente al plan, no del cálculo de la tasa de uso.

**Alertas con umbral MEDIO.**
- Con Ff = 0, el índice de riesgo solo alcanza el nivel medio cuando el intervalo consumido supera aproximadamente el 86 %, porque `IR = 0,7 · C ≥ 0,60`.
- Por eso la alerta suele aparecer pocos días antes del servicio.
- Las intervenciones que ocurren más temprano en el horizonte de 30 días quedan como falsos negativos, de ahí el recall moderado.

**Umbral ALTO.** Sube la especificidad, pero casi no genera alertas.

**Cómo aumentar el recall.** Se puede bajar el umbral medio o el peso `w1` en los parámetros del modelo y medir de nuevo el efecto en esta misma pantalla.

> Las cifras pueden variar ligeramente según la fecha en que se generen los datos, porque la historia se calcula hacia atrás desde el día actual.
