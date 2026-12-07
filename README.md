# Grupo NE

Repositorio de desarrollo para el sistema de mantenimiento automotriz de Grupo NE.

El entorno local esta preparado para ejecutar el frontend Angular, la API `grupone`, MongoDB, Keycloak y la base PostgreSQL usada por Keycloak. El `docker-compose.yml` vive en la raiz del repositorio y levanta todos los servicios integrados.

## Requisitos

- Docker
- Docker Compose
- Java 21 y Maven solo si quieres ejecutar la API fuera de Docker
- Node.js 20 y npm 10 solo si quieres ejecutar el frontend fuera de Docker

## Levantar Todos los Servicios

Desde la raiz del repositorio:

```bash
docker compose up -d
```

La API y el frontend se reconstruyen automaticamente cada vez que se ejecuta `docker compose up -d`, porque los servicios `grupone-api` y `grupone-frontend` usan `pull_policy: build`.

Si necesitas forzar que Docker recree los contenedores y publique el build mas reciente del frontend:

```bash
docker compose up -d --build --force-recreate
```

Si sospechas que el navegador esta mostrando una version anterior del frontend, reconstruye la imagen sin cache y recrea el contenedor:

```bash
docker compose build --no-cache grupone-frontend
docker compose up -d --force-recreate grupone-frontend
```

El frontend Docker genera archivos JS/CSS con hash en el nombre y Nginx puede cachearlos por largo plazo. Si tu navegador ya habia cacheado bundles antiguos sin hash, haz un hard refresh despues de recrear el contenedor.

Para ver el estado de los servicios:

```bash
docker compose ps
```

Para ver logs:

```bash
docker compose logs -f
```

Para detener el entorno:

```bash
docker compose down
```

## Servicios y URLs

| Servicio | URL / Puerto | Uso |
| --- | --- | --- |
| Frontend Grupo NE | `http://localhost:4200` | Aplicacion Angular |
| API Grupo NE | `http://localhost:8080` | Backend Spring Boot |
| Swagger UI | `http://localhost:8080/swagger-ui.html` | Documentacion interactiva de la API |
| OpenAPI JSON | `http://localhost:8080/api-docs` | Especificacion OpenAPI |
| Estado de salud | `http://localhost:8080/actuator/health` | Estado de la API |
| Keycloak | `http://localhost:8081` | Servidor de identidad |
| Consola admin Keycloak | `http://localhost:8081` | Usuario `admin`, contrasena `admin` |
| MongoDB | `localhost:27017` | Base de datos de la aplicacion |
| Mailpit | `http://localhost:8025` | Bandeja de prueba con los correos enviados a los clientes (SMTP en el puerto 1025) |

## Keycloak

El realm local se llama `grupone` y se importa desde:

```text
keycloak/import/realm-grupone.json
```

La importacion se aplica cuando Keycloak inicia con una base de datos nueva. Si ya existe informacion persistida en `keycloak/postgres/data`, Keycloak conserva los datos existentes y no vuelve a aplicar cambios del realm import. En ese caso, actualiza el cliente desde la consola admin o recrea la data local si no necesitas conservarla.

Cliente publico para pruebas y para la futura aplicacion web:

```text
maintenance-web
```

El cliente `maintenance-web` acepta `http://localhost:4200/*` como redirect URI y `http://localhost:4200` como web origin para el frontend Angular.

Cliente de referencia para la API:

```text
maintenance-backend
```

## Usuarios Demo

| Usuario | Contrasena | Rol |
| --- | --- | --- |
| `viewer` | `viewer123` | `viewer` |
| `manager` | `manager123` | `manager` |
| `admin` | `admin123` | `admin` |

## Probar Autenticacion

Obtener un token con el usuario `admin`:

```bash
ACCESS_TOKEN=$(curl -s -X POST 'http://localhost:8081/realms/grupone/protocol/openid-connect/token' \
  -H 'Content-Type: application/x-www-form-urlencoded' \
  -d 'client_id=maintenance-web' \
  -d 'grant_type=password' \
  -d 'username=admin' \
  -d 'password=admin123' \
  | node -pe "JSON.parse(require('fs').readFileSync(0, 'utf8')).access_token")
```

Llamar un endpoint protegido:

```bash
curl 'http://localhost:8080/api/v1/vehicles' \
  -H "Authorization: Bearer $ACCESS_TOKEN"
```

Una llamada sin token a `/api/v1/**` debe responder `401`.

## Usar el Frontend

Abre `http://localhost:4200`. En modo real, la aplicacion redirige a Keycloak y vuelve al dashboard despues del inicio de sesion.

Usuarios demo para el frontend:

| Usuario | Contrasena |
| --- | --- |
| `viewer` | `viewer123` |
| `manager` | `manager123` |
| `admin` | `admin123` |

## Usar Swagger con Keycloak

Swagger UI esta configurado para aceptar tokens JWT.

1. Abre `http://localhost:8080/swagger-ui.html`.
2. Obtiene un token desde Keycloak usando el ejemplo anterior.
3. Presiona el boton `Authorize` en Swagger UI.
4. Pega el token en el campo `bearerAuth`.
5. Ejecuta los endpoints protegidos desde Swagger.

Pega solo el valor del `access_token`. Swagger agrega el prefijo `Bearer` automaticamente.

## Roles y Permisos

La API valida tokens JWT emitidos por Keycloak mediante un servidor de recursos OAuth2.

Permisos actuales:

- `GET /api/v1/**`: `viewer`, `manager` o `admin`
- `POST /api/v1/**`: `manager` o `admin`
- `PUT /api/v1/**`: `manager` o `admin`
- `PATCH /api/v1/**`: `manager` o `admin`
- `DELETE /api/v1/**`: `admin`

Rutas publicas en desarrollo:

- `/actuator/health`
- `/actuator/info`
- `/api-docs/**`
- `/swagger-ui.html`
- `/swagger-ui/**`


## Funcionalidades del Panel (Capítulo IV)

| Módulo | Historia | Dónde |
| --- | --- | --- |
| Usuarios y roles (Keycloak) | HU-01, HU-02 | Opciones → Usuarios (solo `admin`) |
| Vehículos con combustible, propietario e historial de kilometraje | HU-03, HU-04 | Flota → Vehículos → detalle |
| Órdenes de mantenimiento con componentes, mecánico, falla y repuestos con cantidad | HU-05, HU-06, HU-07 | Flota → Mantenimiento |
| Planes de mantenimiento por componente y parámetros del modelo | HU-08 | Flota → Planes de Mantenimiento |
| Predicción del próximo mantenimiento e índice de riesgo | HU-09, HU-10 | Monitoreo → Analítica, Panel de Control, detalle del vehículo |
| Alertas automáticas (próximo, vencido, riesgo alto, stock mínimo) | HU-11 | Monitoreo → Alertas y campana de la barra superior |
| Dashboard de KPI (disponibilidad, MTBF, MTTR, % planificado, frecuencia de fallas) | HU-12 | Panel de Control |
| Reportes PDF y Excel (mantenimientos, indicadores, consumo de repuestos) | HU-13 | Monitoreo → Reportes |
| Asistente de IA (ChatGPT) con los datos de la flota | — | Monitoreo → Asistente IA |
| Catálogo de marcas y modelos de vehículos (autocompletado) | HU-03 | Flota → Vehículos → Agregar/Editar |
| Kardex valorizado de repuestos (costo promedio ponderado) | HU-07 | Flota → Repuestos → icono de kardex / Movimientos |
| Precisión del modelo predictivo (backtesting y matriz de confusión) | HU-09, HU-10 | Monitoreo → Precisión del Modelo |
| Datos de prueba con todos los escenarios | — | Configuración → Datos de prueba (solo `admin`) |
| Clientes propietarios de vehículos | — | Flota → Clientes; selector en el formulario del vehículo |
| Avisos al cliente por mantenimiento próximo o vencido (correo automático y WhatsApp) | HU-11 | Monitoreo → Avisos a clientes; detalle del vehículo; menú de cada alerta |
| EOQ clásico, punto de reorden y semáforo de inventario | HU-07 | Flota → Planificación EOQ; columna Semáforo en Repuestos |
| Consumo de repuestos por vehículos recurrentes (entradas/salidas, rotación, ABC) | HU-07, HU-13 | Flota → Planificación EOQ → pestaña de consumo |

### Modelo predictivo

Implementado en `grupone/src/main/java/com/grupone/maintenance/service/PredictiveModel.java` y `PredictionService.java`:

1. Tasa de uso `u` (km/día) por regresión lineal de mínimos cuadrados sobre las lecturas de kilometraje y los km de las órdenes.
2. Días restantes `d = mín[(Km − Ka)/u ; Di − Dt]` por componente, según el plan de mantenimiento.
3. `MTBF = tiempo de operación / número de fallas` y disponibilidad `A = MTBF / (MTBF + MTTR) × 100`.
4. Índice de riesgo `IR = w1·C + w2·Ff` (C = intervalo consumido, Ff = fallas normalizadas), clasificado en bajo, medio o alto con umbrales configurables (por defecto 0,60 y 0,85).

Las predicciones y las alertas se recalculan al registrar kilometraje u órdenes, al cambiar planes o parámetros, al iniciar la API y todos los días a las 6:00 (`APP_PREDICTION_CRON`). Al iniciar por primera vez se crean ocho planes de mantenimiento de referencia.

Al marcar una orden como **Completada** se descuentan los repuestos del inventario (una sola vez), se actualiza el kilometraje del vehículo y se recalculan las predicciones.


## Repuestos: marcas y categorías estandarizadas

- **Marcas:** cada repuesto debe tener una marca del catálogo (`brands`). Al iniciar se cargan 30 marcas de referencia (Bosch, Mann-Filter, NGK, Brembo, etc.). El sistema no permite marcas duplicadas que solo difieran en mayúsculas, acentos, espacios o guiones ("BOSCH", "bosch " y "Bosch" son la misma marca). Al escribir "bosch" en el formulario se guarda "Bosch". Supervisores y administradores pueden agregar marcas desde el formulario ("Agregar … al catálogo") o desde Inventario → **Marcas**, donde también se renombran (los repuestos se actualizan solos), se desactivan o se eliminan (solo si no están en uso).
- **Categorías:** catálogo fijo (Filtros, Frenos, Motor, Lubricantes y fluidos, Encendido, Sistema eléctrico, Suspensión y dirección, Neumáticos, Transmisión, Refrigeración, Correas y mangueras, Carrocería y accesorios, Otros). Se aceptan sinónimos ("filtros", "FILTERS", "cauchos" → Neumáticos) y al iniciar se convierten las categorías existentes escritas a mano.
- **Inventario:** filtros por varias categorías a la vez (con el número de repuestos de cada una), por marca, búsqueda por nombre, SKU o marca, y opción "Solo stock bajo".
- **Reportes por repuesto:** en Reportes elija un repuesto en "Repuesto (producto)". Así puede generar el PDF o Excel de ese producto (órdenes en que se usó, vehículos, cantidades, costo y existencias) y filtrar la vista previa de órdenes. El reporte de consumo de repuestos también se puede acotar por categoría.
- **Fechas:** los selectores usan calendario en español, formato dd/mm/aaaa (también se puede escribir) y semana desde el lunes. Los periodos (Panel de Control y Reportes) se eligen con un calendario de rango y atajos: Hoy, Últimos 7/30 días, Este mes, Mes anterior, Últimos 3/6 meses, Este año y Año anterior.

## Vehículos: catálogo de marcas y modelos

Al agregar o editar un vehículo, el campo **Marca** muestra las 46 marcas del catálogo (`catalog/vehicle-catalog.json`, 381 modelos) y se puede escribir para filtrar. Al elegir una marca, el campo **Modelo** muestra solo los modelos de esa marca (por ejemplo, Toyota → Hilux, Corolla, Fortuner, Land Cruiser…) y también se filtra escribiendo. Si el modelo no está en la lista se puede escribir igual. Al guardar, el sistema usa la grafía oficial ("toyota hilux" → "Toyota Hilux") y la patente en mayúsculas.

## Kardex de repuestos

Cada repuesto tiene un kardex valorizado con el método de **costo promedio ponderado**:

- **Entradas:** saldo inicial (al crear el repuesto), compras (con costo unitario, factura y proveedor), devoluciones de órdenes y ajustes positivos.
- **Salidas:** consumo en órdenes (al completarlas; queda enlazado a la orden), devoluciones a proveedor y ajustes negativos.
- Cada movimiento guarda el saldo en unidades, el costo promedio y el valor del inventario resultante. Una compra recalcula el promedio: `(saldo × promedio + cantidad × costo) / (saldo + cantidad)`; las salidas se valorizan al promedio vigente.
- Al cancelar o eliminar una orden completada, los repuestos regresan al inventario con un movimiento de devolución.
- Editar el stock de un repuesto o usar el ajuste rápido registra un ajuste; con existencias, el costo unitario lo fija el kardex.
- No se permiten salidas mayores que la existencia ni fechas futuras o anteriores al último movimiento.
- Los repuestos creados antes de esta versión reciben su saldo inicial automáticamente al iniciar la API.

En **Repuestos**, el icono de kardex de cada fila abre el detalle con filtro de periodo, resumen (saldo inicial, entradas, salidas, saldo final, costo promedio), el registro de movimientos y la descarga en PDF o Excel. El botón **Movimientos** muestra la bitácora de todos los repuestos.

## Precisión del modelo predictivo

**Monitoreo → Precisión del Modelo** mide el modelo con el historial (backtesting):

1. **Error de estimación:** para cada servicio preventivo o predictivo que tenga un servicio anterior del mismo componente, se "retrocede el reloj" a una fecha de corte (por defecto 30 días antes), se recalcula la predicción usando solo los datos que existían en ese momento y se compara con el servicio real. Se informan MAE, RMSE, mediana del error absoluto, sesgo, porcentaje de aciertos dentro de ±7, ±15 y ±30 días, error en kilómetros y los resultados por componente.
2. **Matriz de confusión:** el primer día de cada mes se calcula el riesgo de cada vehículo y componente; una alerta (riesgo medio o alto, según el umbral elegido) es correcta si el componente recibió un servicio o una reparación dentro del horizonte (por defecto 30 días). Se informan precisión, recall, especificidad, exactitud y F1.

Con los datos de prueba se obtiene, por ejemplo: 186 servicios evaluados, MAE de 8,1 días, mediana de 2 días, 87,6 % de aciertos dentro de ±15 días y MAE de 515 km. El reporte "Precisión del modelo" (PDF/Excel) está en Reportes.

## Clientes y avisos de mantenimiento

**Flota → Clientes** registra a los propietarios: persona natural o empresa, cédula o RIF, persona de contacto, correo, teléfono móvil y si desean avisos por correo o por WhatsApp. El teléfono se guarda en formato internacional (`0414-1234567` se guarda como `584141234567`). En el formulario del vehículo se elige el **cliente propietario** con un buscador.

**Avisos automáticos por correo:**

- Cada vez que se recalculan las predicciones (a diario a las 6:00, al iniciar la API y con cada cambio de órdenes o kilometraje), el sistema revisa los componentes **vencidos** o **próximos**. Usa los mismos umbrales del modelo: 7 días o 500 km por defecto.
- Si hay alguno, envía un correo al propietario con la tabla de componentes, lo que falta (o el exceso) y la fecha estimada.
- **Cuándo se repite:** un componente próximo se avisa una sola vez por ciclo de mantenimiento; uno vencido se vuelve a recordar cada 7 días (`APP_NOTIFICATIONS_REMINDER_DAYS`).
- **Cuándo no se envía:** no se avisa por los vehículos inactivos ni a los clientes que no desean correos.

**WhatsApp:** en el detalle del vehículo, o en el menú de una alerta, el botón **Avisar por WhatsApp** abre `wa.me` con el mensaje ya redactado para enviarlo desde el teléfono de la empresa. El botón **Enviar aviso por correo** envía el correo en ese momento.

**Monitoreo → Avisos a clientes** muestra el historial con el mensaje completo, el estado (enviado, simulado, fallido o WhatsApp generado) y el botón **Revisar y enviar ahora**.

**Servidor de correo:**

- Con `docker compose` los correos van a **Mailpit**; se ven en `http://localhost:8025` y no salen a internet.
- Para correo real se definen las variables `SPRING_MAIL_*` en `.env`; `.env.example` trae un ejemplo con Gmail.
- Si se ejecuta sin servidor de correo, los avisos quedan registrados como "simulados".

## Inventario: EOQ, punto de reorden y semáforo

**Flota → Planificación EOQ** aplica el modelo de **lote económico de pedido clásico (Harris-Wilson) con reposición inmediata**:

| Símbolo | Significado | Cálculo |
| --- | --- | --- |
| d | Demanda diaria | Consumo en órdenes (menos devoluciones) ÷ días analizados (365 por defecto) |
| D | Demanda anual | d × 365 |
| S | Costo de emitir un pedido | Parámetro (20 $ por defecto) |
| H | Costo anual de mantener una unidad | i × costo promedio (i = 25 % por defecto) |
| Q* | **Lote económico** | √(2·D·S / H) |
| N, T | Pedidos al año y días entre pedidos | D / Q*, 365 / N |
| SS | Stock de seguridad | z·σd·√L (z según el nivel de servicio, 95 % por defecto) |
| ROP | **Punto de reorden** | d·L + SS (nunca menor que el stock mínimo); L = tiempo de entrega del repuesto o el general |
| CT | Costo anual | (D/Q*)·S + (Q*/2 + SS)·H |

**Semáforo** (también aparece como columna y filtro en **Repuestos**):

- 🔴 **Rojo – Pedir ya:** el stock está en el punto de reorden o por debajo. Genera la alerta de reposición con el pedido sugerido (EOQ).
- 🟡 **Amarillo – Preparar pedido:** stock ≤ ROP + d·L, es decir, llegará al punto de reorden dentro de un tiempo de entrega.
- 🟢 **Verde – Suficiente:** por encima de la zona de reposición.
- **Sin consumo registrado:** rojo si el stock está en el mínimo o por debajo; amarillo hasta un 50 % por encima del mínimo.

Los parámetros (S, i, L general, nivel de servicio, días de historial) los cambia el administrador en la misma pantalla. Cada repuesto puede tener su propio tiempo de entrega en su formulario.

**Consumo por vehículos recurrentes** (segunda pestaña):

- **Vehículos:** se ordenan por cantidad de órdenes en el periodo; los N primeros (10 por defecto) son los recurrentes.
- **Entradas y salidas de cada repuesto:** según el kardex.
- **Consumo de los recurrentes:** cuánto del consumo corresponde a esos vehículos y cuáles lo usan más.
- **Rotación:** salidas ÷ stock promedio.
- **Clasificación ABC** por valor consumido: A hasta el 80 % acumulado, B hasta el 95 %, C el resto.

Ambas vistas tienen reporte PDF y Excel.

## Datos de prueba

En **Configuración → Datos de prueba** (solo administrador) se generan 12 vehículos, 9 clientes (con unos 290 avisos de historial) y 8 repuestos con 18 meses de historia que cubren todos los escenarios: uso alto y bajo, servicios puntuales, tardíos y anticipados, vencimientos por kilometraje y por tiempo, fallas frecuentes, vehículo sin historial, sin lecturas, en taller, con orden vencida, inactivo, orden cancelada, registro heredado y un kardex con compras a distintos precios, consumos, devoluciones y ajustes. Todo usa el prefijo `DEMO-` y se puede eliminar sin tocar los datos reales. La descripción de cada escenario está en [`docs/datos-de-prueba.md`](docs/datos-de-prueba.md).

## Asistente de IA (ChatGPT)

El asistente envía a la API de OpenAI la pregunta del usuario junto con un resumen de los datos actuales (KPI, riesgo por vehículo, próximos mantenimientos, alertas abiertas, repuestos con stock bajo).

1. Cree una clave en `https://platform.openai.com/api-keys` (requiere saldo en la cuenta de OpenAI).
2. Copie `.env.example` como `.env` en la raíz del repositorio y complete `OPENAI_API_KEY`.
3. Recree la API: `docker compose up -d --force-recreate grupone-api`.

Sin clave, la pantalla del asistente indica cómo configurarlo y el resto del sistema funciona con normalidad. El modelo por defecto es `gpt-4o-mini` (`OPENAI_MODEL`). El archivo `.env` está en `.gitignore`: no suba la clave al repositorio.

## Roles

| Rol Keycloak | Perfil (Capítulo IV) | Permisos |
| --- | --- | --- |
| `admin` | Administrador (Gerente de Servicios) | Todo, incluidos usuarios, planes, parámetros del modelo y eliminaciones |
| `manager` | Supervisor / Asistente | Vehículos, órdenes, repuestos, alertas, reportes, recalcular predicciones |
| `mechanic` | Mecánico | Consultar, registrar órdenes y kilometraje, atender alertas |
| `viewer` | Consulta | Solo lectura y asistente de IA |

Usuario demo adicional: `mecanico` / `mecanico123`.

## Gestión de Usuarios desde el Panel

La API administra Keycloak con la cuenta de servicio del cliente `maintenance-backend` (secreto `KEYCLOAK_ADMIN_CLIENT_SECRET`, por defecto `grupone-backend-secret`). El archivo `keycloak/import/realm-grupone.json` ya incluye el rol `mechanic`, el usuario `mecanico` y la cuenta de servicio, pero **la importación solo se aplica con una base de datos de Keycloak nueva**. Si ya tiene datos en `keycloak/postgres/data`, configure a mano en `http://localhost:8081` (admin/admin), realm `grupone`:

1. **Realm roles → Create role**: `mechanic`.
2. **Clients → maintenance-backend → Settings**: active *Client authentication* y *Service accounts roles*; guarde.
3. **Credentials**: copie el *Client secret* y colóquelo en `.env` como `KEYCLOAK_ADMIN_CLIENT_SECRET`.
4. **Service accounts roles → Assign role → Filter by clients**: asigne `realm-management` `manage-users`, `view-users`, `query-users` y `view-realm`.
5. Recree la API: `docker compose up -d --force-recreate grupone-api`.

## Persistencia Local

Los datos persistentes quedan fuera de los contenedores:

```text
mongodb/data/
keycloak/postgres/data/
```

Estos directorios estan ignorados por Git para evitar subir datos generados por los servicios. No los borres si quieres conservar la informacion entre reinicios.

## Estructura Relevante

```text
.
├── docker-compose.yml
├── keycloak/
│   ├── import/realm-grupone.json
│   ├── postgres/
│   ├── providers/
│   └── themes/
├── mongodb/
├── groupe-frontend-v1/
│   ├── Dockerfile
│   └── src/
└── grupone/
    ├── Dockerfile
    ├── pom.xml
    └── src/
```

## Notas para Desarrollo

- Ejecuta `docker compose up -d` desde la raiz, no desde `grupone/`.
- La API dentro de Docker se conecta a MongoDB usando `mongodb://mongodb:27017/grupo_ne_maintenance`.
- La validacion JWT usa el emisor publico `http://localhost:8081/realms/grupone` y obtiene las llaves desde Keycloak dentro de la red Docker.
- CORS esta configurado por defecto para `http://localhost:3000`, `http://localhost:4200`, `http://localhost:5173` y `http://localhost:8080`.
- El frontend Docker sirve el build Angular real con Nginx y fallback a `index.html` para rutas SPA.
