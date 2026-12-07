package com.grupone.maintenance.service;

import com.grupone.maintenance.dto.PartPlanning;
import com.grupone.maintenance.model.Customer;
import com.grupone.maintenance.model.CustomerNotification;
import com.grupone.maintenance.model.NotificationChannel;
import com.grupone.maintenance.model.NotificationStatus;
import com.grupone.maintenance.model.MaintenancePlan;
import com.grupone.maintenance.model.MaintenanceRecord;
import com.grupone.maintenance.model.MaintenanceType;
import com.grupone.maintenance.model.MileageReading;
import com.grupone.maintenance.model.MovementType;
import com.grupone.maintenance.model.SparePart;
import com.grupone.maintenance.model.UsedPart;
import com.grupone.maintenance.model.Vehicle;
import com.grupone.maintenance.repository.AlertRepository;
import com.grupone.maintenance.repository.CustomerNotificationRepository;
import com.grupone.maintenance.repository.CustomerRepository;
import com.grupone.maintenance.repository.MaintenancePlanRepository;
import com.grupone.maintenance.repository.MaintenanceRecordRepository;
import com.grupone.maintenance.repository.PredictionRepository;
import com.grupone.maintenance.repository.SparePartRepository;
import com.grupone.maintenance.repository.StockMovementRepository;
import com.grupone.maintenance.repository.VehicleRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * Genera un conjunto de datos de prueba con 18 meses de historia que cubre los
 * escenarios del sistema: uso alto y bajo, servicios puntuales, tardios y
 * anticipados, vencimientos por kilometraje y por tiempo, fallas frecuentes,
 * vehiculos sin historial o sin lecturas, ordenes en curso, planificadas
 * vencidas, canceladas y heredadas, y un kardex con compras a distintos
 * precios, consumos, devoluciones y ajustes.
 *
 * <p>Todo lo generado se identifica con el prefijo {@code DEMO-} (patente de
 * los vehiculos y SKU de los repuestos) y se puede eliminar sin tocar los
 * datos reales. La generacion es determinista (semilla fija) y relativa a la
 * fecha actual, por lo que siempre produce los mismos escenarios.</p>
 */
@Service
public class DemoDataService {

    public static final String PREFIX = "DEMO-";
    private static final Logger log = LoggerFactory.getLogger(DemoDataService.class);
    private static final int HISTORY_DAYS = 540;
    private static final double LABOR_COST = 25.0;
    private static final String[] MECHANICS = {"Luis Pérez", "Carlos Rojas", "Ana Torres", "José Medina"};
    private static final String[] SUPPLIERS = {"Repuestos El Llanero C.A.", "Distribuidora Autoparts 2000",
            "Importadora Lubrimax"};
    private static final String[][] FAILURES = {
            {"Sistema de frenos", "Ruido metálico al frenar; pastillas cristalizadas"},
            {"Suspensión y dirección", "Golpeteo en tren delantero; amortiguador con fuga"},
            {"Sistema eléctrico", "Vehículo no enciende; batería descargada"},
            {"Correas y mangueras", "Chirrido en arranque; correa de accesorios fisurada"},
            {"Sistema de refrigeración", "Recalentamiento en ruta; fuga en manguera superior"}};

    private final VehicleRepository vehicleRepository;
    private final MaintenanceRecordRepository recordRepository;
    private final MaintenancePlanRepository planRepository;
    private final SparePartRepository sparePartRepository;
    private final StockMovementRepository movementRepository;
    private final AlertRepository alertRepository;
    private final PredictionRepository predictionRepository;
    private final StockMovementService stockMovementService;
    private final PredictiveJobs predictiveJobs;
    private final CustomerRepository customerRepository;
    private final CustomerNotificationRepository notificationRepository;
    private final InventorySettingsService inventorySettingsService;
    private final Clock clock;

    public DemoDataService(VehicleRepository vehicleRepository,
                           MaintenanceRecordRepository recordRepository,
                           MaintenancePlanRepository planRepository,
                           SparePartRepository sparePartRepository,
                           StockMovementRepository movementRepository,
                           AlertRepository alertRepository,
                           PredictionRepository predictionRepository,
                           StockMovementService stockMovementService,
                           PredictiveJobs predictiveJobs,
                           CustomerRepository customerRepository,
                           CustomerNotificationRepository notificationRepository,
                           InventorySettingsService inventorySettingsService,
                           Clock clock) {
        this.vehicleRepository = vehicleRepository;
        this.recordRepository = recordRepository;
        this.planRepository = planRepository;
        this.sparePartRepository = sparePartRepository;
        this.movementRepository = movementRepository;
        this.alertRepository = alertRepository;
        this.predictionRepository = predictionRepository;
        this.stockMovementService = stockMovementService;
        this.predictiveJobs = predictiveJobs;
        this.customerRepository = customerRepository;
        this.notificationRepository = notificationRepository;
        this.inventorySettingsService = inventorySettingsService;
        this.clock = clock;
    }

    /**
     * Escenario de un vehiculo de prueba.
     *
     * @param serviceFactor   1 = servicio justo al cumplir el intervalo; &gt;1 tardio; &lt;1 anticipado
     * @param stopServicesAgo dias antes de hoy desde los que ya no se registran servicios (genera vencimientos)
     * @param forcedOilAgo    si no es nulo, se registra un cambio de aceite exactamente hace esos dias
     * @param failureEvery    cada cuantos dias (aprox.) ocurre una falla; 0 = solo fallas aleatorias raras
     * @param readingsStopAgo dias antes de hoy desde los que el vehiculo deja de circular
     */
    record Profile(String plate, String brand, String model, int year, String fuel, double kmPerDay,
                   double serviceFactor, int stopServicesAgo, Integer forcedOilAgo, int failureEvery,
                   boolean readings, boolean services, String status, int readingsStopAgo, String scenario) {
    }

    static List<Profile> profiles() {
        return List.of(
                new Profile("DEMO-01", "Toyota", "Hilux", 2022, "Diésel", 150, 1.0, 0, null, 0, true, true, "ACTIVE", 0,
                        "Uso intensivo con servicios puntuales; incluye una orden cancelada y una planificada a futuro"),
                new Profile("DEMO-02", "Toyota", "Corolla", 2021, "Gasolina", 60, 1.0, 120, 75, 0, true, true, "ACTIVE", 0,
                        "Cambio de aceite próximo (90 % del intervalo consumido)"),
                new Profile("DEMO-03", "Chevrolet", "Silverado", 2020, "Gasolina", 180, 1.0, 60, null, 0, true, true, "ACTIVE", 0,
                        "Vencido por kilometraje: alto uso y sin servicios en los últimos 60 días"),
                new Profile("DEMO-04", "Ford", "Ranger", 2019, "Diésel", 15, 1.0, 220, null, 0, true, true, "ACTIVE", 0,
                        "Vencido por tiempo: bajo uso, último servicio hace más de 180 días"),
                new Profile("DEMO-05", "Mitsubishi", "L200", 2018, "Diésel", 110, 1.0, 0, null, 40, true, true, "ACTIVE", 0,
                        "Fallas correctivas frecuentes (alta frecuencia de fallas Ff)"),
                new Profile("DEMO-06", "Hyundai", "Tucson", 2023, "Gasolina", 70, 1.0, 0, null, 0, true, false, "ACTIVE", 0,
                        "Sin historial de servicios: el modelo asume el último múltiplo del intervalo"),
                new Profile("DEMO-07", "Kia", "Rio", 2020, "Gasolina", 55, 1.0, 0, null, 0, false, true, "ACTIVE", 0,
                        "Sin lecturas de odómetro: la tasa de uso sale de los km de las órdenes"),
                new Profile("DEMO-08", "Iveco", "Daily", 2021, "Diésel", 130, 1.0, 0, null, 0, true, true, "MAINTENANCE", 0,
                        "Orden en progreso (en taller)"),
                new Profile("DEMO-09", "Nissan", "Frontier", 2022, "Diésel", 90, 1.0, 0, null, 0, true, true, "ACTIVE", 0,
                        "Orden planificada vencida (fecha pasada sin cerrar)"),
                new Profile("DEMO-10", "Renault", "Duster", 2017, "Gasolina", 45, 1.0, 120, null, 0, true, true, "INACTIVE", 120,
                        "Vehículo inactivo: dejó de circular hace 120 días"),
                new Profile("DEMO-11", "Jeep", "Grand Cherokee", 2019, "Gasolina", 85, 1.3, 0, null, 0, true, true, "ACTIVE", 0,
                        "Servicios siempre tardíos (30 % después del intervalo): sesgo positivo"),
                new Profile("DEMO-12", "Chery", "Tiggo 4", 2023, "Gasolina", 65, 0.75, 0, null, 0, true, true, "ACTIVE", 0,
                        "Servicios siempre anticipados (25 % antes del intervalo) e incluye una orden heredada"));
    }

    /** Repuesto de prueba con sus parametros de reposicion. */
    record PartSpec(String sku, String name, String category, String brand, double cost, int initialStock,
                    int minStock, int reorderQty, String componentKey, int quantityPerService) {
    }

    static List<PartSpec> partSpecs() {
        return List.of(
                new PartSpec("DEMO-FLT-ACE", "Filtro de aceite", "FILTERS", "Bosch", 8.5, 20, 6, 24, "aceite", 1),
                new PartSpec("DEMO-ACE-5W30", "Aceite 5W-30 sintético (galón)", "FLUIDS", "Mobil", 28.0, 30, 8, 40, "aceite", 2),
                new PartSpec("DEMO-PAS-FRE", "Juego de pastillas de freno delanteras", "BRAKES", "Brembo", 45.0, 8, 6, 10, "freno", 1),
                new PartSpec("DEMO-FLT-AIR", "Filtro de aire de motor", "FILTERS", "Mann-Filter", 12.0, 10, 3, 12, "aire", 1),
                new PartSpec("DEMO-BAT-12V", "Batería 12V 75Ah", "ELECTRICAL", null, 95.0, 4, 2, 4, "electrico", 1),
                new PartSpec("DEMO-AMO-DEL", "Amortiguador delantero", "SUSPENSION", "Monroe", 60.0, 6, 2, 6, "suspension", 2),
                new PartSpec("DEMO-COR-DIS", "Kit de correa de distribución", "BELTS", "Gates", 38.0, 4, 1, 4, "correa", 1),
                new PartSpec("DEMO-BUJ-IRI", "Bujía de iridio", "IGNITION", "NGK", 7.5, 24, 8, 24, null, 0));
    }

    /** Tiempo de entrega del proveedor de cada repuesto de prueba (dias); la bujia usa el general. */
    static final Map<String, Integer> LEAD_TIMES = Map.of(
            "DEMO-FLT-ACE", 5, "DEMO-ACE-5W30", 7, "DEMO-PAS-FRE", 10, "DEMO-FLT-AIR", 7,
            "DEMO-BAT-12V", 15, "DEMO-AMO-DEL", 20, "DEMO-COR-DIS", 12);

    /**
     * Cliente de prueba y patentes de sus vehiculos. Cubre empresa con flota,
     * persona natural, cliente sin telefono, sin correo y sin aviso por correo.
     */
    record CustomerSpec(String document, String name, String type, String contact, String email, String phone,
                        boolean notifyEmail, String scenario, List<String> plates) {
    }

    static List<CustomerSpec> customerSpecs() {
        return List.of(
                new CustomerSpec("DEMO-J-40123456-7", "Transporte Los Andes C.A.", "COMPANY", "María González",
                        "logistica@losandes.example.com", "04141234567", true,
                        "Empresa con flota de alto uso", List.of("DEMO-01", "DEMO-03", "DEMO-05")),
                new CustomerSpec("DEMO-V-12345678", "Carlos Rodríguez", "NATURAL", null,
                        "carlos.rodriguez@example.com", "04241112233", true,
                        "Persona natural con un vehículo", List.of("DEMO-02")),
                new CustomerSpec("DEMO-J-41234567-0", "Distribuidora El Sol C.A.", "COMPANY", "Pedro Salas",
                        "operaciones@elsol.example.com", "04127654321", true,
                        "Empresa de reparto", List.of("DEMO-04", "DEMO-08", "DEMO-09")),
                new CustomerSpec("DEMO-V-18765432", "Ana Martínez", "NATURAL", null,
                        "ana.martinez@example.com", null, true,
                        "Sin teléfono: solo recibe correo", List.of("DEMO-06", "DEMO-07")),
                new CustomerSpec("DEMO-V-9876543", "José Pérez", "NATURAL", null,
                        null, "04161239876", true,
                        "Sin correo: solo WhatsApp (y su vehículo está inactivo)", List.of("DEMO-10")),
                new CustomerSpec("DEMO-J-30987654-1", "Constructora Horizonte C.A.", "COMPANY", "Luisa Ramírez",
                        "compras@horizonte.example.com", "04269876543", false,
                        "No desea avisos por correo: solo WhatsApp", List.of("DEMO-11", "DEMO-12")),
                new CustomerSpec("DEMO-J-50111222-3", "Taxi Express Caracas C.A.", "COMPANY", "Ramón Díaz",
                        "flota@taxiexpress.example.com", "04143334455", true,
                        "Cliente nuevo: aún sin vehículos registrados", List.of()),
                new CustomerSpec("DEMO-V-20456789", "Luis Fernández", "NATURAL", null,
                        "luis.fernandez@example.com", "04245556677", true,
                        "Cliente nuevo: aún sin vehículos registrados", List.of()),
                new CustomerSpec("DEMO-J-29876543-2", "Agropecuaria Los Llanos C.A.", "COMPANY", "Carmen Rivas",
                        null, null, true,
                        "Sin datos de contacto (no se le puede avisar)", List.of()));
    }

    public Map<String, Object> status() {
        long vehicles = demoVehicles().size();
        long parts = demoParts().size();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("loaded", vehicles > 0 || parts > 0);
        result.put("vehicles", vehicles);
        result.put("parts", parts);
        result.put("customers", demoCustomers().size());
        result.put("customerScenarios", customerSpecs().stream()
                .map(c -> Map.of("name", c.name(), "scenario", c.scenario(), "plates", String.join(", ", c.plates())))
                .toList());
        result.put("scenarios", profiles().stream()
                .map(p -> Map.of("plate", p.plate(), "vehicle", p.brand() + " " + p.model(), "scenario", p.scenario()))
                .toList());
        return result;
    }

    /** Elimina los datos de prueba anteriores y genera el conjunto completo. */
    public Map<String, Object> load() {
        removeDemoData();
        LocalDate today = LocalDate.now(clock);
        LocalDate start = today.minusDays(HISTORY_DAYS);
        Random random = new Random(20260512L);
        List<MaintenancePlan> plans = planRepository.findByActiveTrue();
        if (plans.isEmpty()) {
            throw new IllegalStateException("No hay planes de mantenimiento activos para generar los datos de prueba");
        }

        // 1. Repuestos con su saldo inicial al comienzo de la historia.
        Map<String, SparePart> parts = new LinkedHashMap<>();
        Map<String, PartSpec> specs = new HashMap<>();
        for (PartSpec spec : partSpecs()) {
            SparePart part = new SparePart();
            part.setSku(spec.sku());
            part.setName(spec.name());
            part.setCategory(spec.category());
            part.setBrand(spec.brand());
            part.setStock(0);
            part.setMinStock(spec.minStock());
            part.setUnitCost(spec.cost());
            part.setLeadTimeDays(LEAD_TIMES.get(spec.sku()));
            part = sparePartRepository.save(part);
            stockMovementService.register(part, new StockMovementService.Movement(MovementType.INITIAL,
                    spec.initialStock(), spec.cost(), start, "Inventario inicial", null, null,
                    "Datos de prueba", "demo"));
            parts.put(spec.sku(), part);
            specs.put(spec.sku(), spec);
        }

        // 2. Clientes propietarios.
        Map<String, Customer> ownerByPlate = new HashMap<>();
        for (CustomerSpec spec : customerSpecs()) {
            Customer c = new Customer();
            c.setDocumentId(spec.document());
            c.setName(spec.name());
            c.setCustomerType(spec.type());
            c.setContactName(spec.contact());
            c.setEmail(spec.email());
            c.setPhone(CustomerService.normalizePhone(spec.phone()));
            c.setNotifyEmail(spec.notifyEmail());
            c.setNotifyWhatsapp(true);
            c.setAddress("Caracas, Venezuela");
            c.setNotes("Datos de prueba: " + spec.scenario());
            c.setCreatedAt(Instant.now(clock));
            Customer saved = customerRepository.save(c);
            spec.plates().forEach(plate -> ownerByPlate.put(plate, saved));
        }

        // 3. Vehiculos con su historia simulada dia a dia.
        List<MaintenanceRecord> timeline = new ArrayList<>();
        Map<String, Vehicle> vehicles = new LinkedHashMap<>();
        int index = 0;
        for (Profile profile : profiles()) {
            Vehicle vehicle = simulate(profile, index++, plans, parts, start, today, random, timeline,
                    ownerByPlate.get(profile.plate()));
            vehicles.put(vehicle.getId(), vehicle);
        }
        addScenarioOrders(vehicles, plans, parts, today, timeline);

        // 4. Ordenes en orden cronologico con su consumo de inventario (y compras cuando hace falta).
        timeline.sort(Comparator.comparing(MaintenanceRecords::eventDate)
                .thenComparing(MaintenanceRecord::getVehicleId));
        Map<String, Integer> purchases = new HashMap<>();
        for (MaintenanceRecord record : timeline) {
            boolean consumes = MaintenanceRecords.isCompleted(record) && Boolean.TRUE.equals(record.getInventoryApplied())
                    && record.getParts() != null && !record.getParts().isEmpty();
            record.setTotalCost(cost(record, parts));
            MaintenanceRecord saved = recordRepository.save(record);
            if (!consumes) {
                continue;
            }
            for (UsedPart used : saved.getParts()) {
                SparePart part = byId(parts, used.getSparePartId());
                PartSpec spec = specs.get(part.getSku());
                while (part.getStock() - used.getQuantity() < spec.minStock()) {
                    int n = purchases.merge(part.getSku(), 1, Integer::sum);
                    double price = spec.cost() * (1 + 0.035 * n + (random.nextDouble() - 0.5) * 0.04);
                    stockMovementService.register(part, new StockMovementService.Movement(MovementType.PURCHASE,
                            spec.reorderQty(), StockMovementService.round(price), saved.getCompletedDate(),
                            "FAC-" + (10_000 + random.nextInt(89_999)), null, SUPPLIERS[n % SUPPLIERS.length],
                            "Reposición por stock mínimo", "demo"));
                }
                stockMovementService.register(part, new StockMovementService.Movement(MovementType.ORDER_CONSUMPTION,
                        used.getQuantity(), null, saved.getCompletedDate(),
                        "OT-" + saved.getId().substring(Math.max(0, saved.getId().length() - 6)).toUpperCase(Locale.ROOT),
                        saved.getId(), null, null, saved.getMechanic()));
            }
        }

        // 5. Escenarios de inventario al dia de hoy.
        SparePart pads = parts.get("DEMO-PAS-FRE");
        if (pads.getStock() > 2) {
            stockMovementService.register(pads, new StockMovementService.Movement(MovementType.SUPPLIER_RETURN,
                    pads.getStock() - 2, null, today, "NC-4471", null, SUPPLIERS[0],
                    "Lote con defecto de fabricación (stock bajo)", "demo"));
        }
        SparePart air = parts.get("DEMO-FLT-AIR");
        if (air.getStock() > 0) {
            stockMovementService.register(air, new StockMovementService.Movement(MovementType.ADJUSTMENT_OUT,
                    air.getStock(), null, today, "AJ-0091", null, null,
                    "Merma por humedad en almacén (sin existencia)", "demo"));
        }
        SparePart belt = parts.get("DEMO-COR-DIS");
        stockMovementService.register(belt, new StockMovementService.Movement(MovementType.ADJUSTMENT_IN, 1, null,
                today, "AJ-0092", null, null, "Conteo físico: unidad no registrada", "demo"));
        SparePart shock = parts.get("DEMO-AMO-DEL");
        if (shock.getStock() > 0) {
            stockMovementService.register(shock, new StockMovementService.Movement(MovementType.SUPPLIER_RETURN, 1,
                    null, today, "NC-4472", null, SUPPLIERS[1], "Amortiguador con fuga de fábrica", "demo"));
        }
        // Filtro de aceite en zona amarilla del semaforo (llegara al punto de reorden en un tiempo de entrega).
        SparePart oilFilter = parts.get("DEMO-FLT-ACE");
        PartPlanning plan = InventoryPlanningService.plan(oilFilter,
                movementRepository.findBySparePartIdOrderByCreatedAtAsc(oilFilter.getId()),
                inventorySettingsService.get(), today);
        if (oilFilter.getStock() > plan.yellowLimit()) {
            stockMovementService.register(oilFilter, new StockMovementService.Movement(MovementType.ADJUSTMENT_OUT,
                    oilFilter.getStock() - plan.yellowLimit(), null, today, "AJ-0093", null, null,
                    "Conteo físico: faltante (queda en zona amarilla)", "demo"));
        }

        // 6. Historial de avisos a clientes (18 meses) antes de la revision automatica de hoy.
        int historyNotices = notificationHistory(timeline, vehicles, ownerByPlate, today, new Random(99L));

        predictiveJobs.run();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("vehicles", vehicles.size());
        result.put("maintenanceRecords", timeline.size());
        result.put("spareParts", parts.size());
        result.put("customers", customerSpecs().size());
        result.put("historicalNotifications", historyNotices);
        result.put("customerNotifications", notificationRepository.findAll().stream()
                .filter(n -> vehicles.containsKey(n.getVehicleId())).count());
        result.put("stockMovements", parts.values().stream()
                .mapToLong(p -> movementRepository.findBySparePartIdOrderByCreatedAtAsc(p.getId()).size()).sum());
        result.put("from", start);
        result.put("to", today);
        log.info("Datos de prueba generados: {}", result);
        return result;
    }

    /** Elimina vehiculos y repuestos DEMO- con sus ordenes, alertas, predicciones y movimientos. */
    public Map<String, Object> removeDemoData() {
        List<Vehicle> vehicles = demoVehicles();
        int records = 0;
        for (Vehicle vehicle : vehicles) {
            List<MaintenanceRecord> vehicleRecords = recordRepository.findByVehicleId(vehicle.getId());
            records += vehicleRecords.size();
            recordRepository.deleteAll(vehicleRecords);
            alertRepository.deleteAll(alertRepository.findByVehicleId(vehicle.getId()));
            predictionRepository.deleteByVehicleId(vehicle.getId());
        }
        notificationRepository.deleteByVehicleIdIn(vehicles.stream().map(Vehicle::getId).toList());
        vehicleRepository.deleteAll(vehicles);
        List<SparePart> parts = demoParts();
        List<String> partIds = parts.stream().map(SparePart::getId).toList();
        alertRepository.deleteAll(alertRepository.findAll().stream()
                .filter(a -> a.getSparePartId() != null && partIds.contains(a.getSparePartId()))
                .toList());
        movementRepository.deleteBySparePartIdIn(partIds);
        sparePartRepository.deleteAll(parts);
        List<Customer> customers = demoCustomers();
        customerRepository.deleteAll(customers);
        if (!vehicles.isEmpty()) {
            predictiveJobs.run();
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("vehicles", vehicles.size());
        result.put("maintenanceRecords", records);
        result.put("spareParts", parts.size());
        result.put("customers", customers.size());
        return result;
    }

    // ------------------------------------------------------------ simulacion

    private Vehicle simulate(Profile p, int index, List<MaintenancePlan> plans, Map<String, SparePart> parts,
                             LocalDate start, LocalDate today, Random random, List<MaintenanceRecord> timeline,
                             Customer owner) {
        long km = 18_000L + index * 9_500L;
        Map<String, Long> lastKm = new HashMap<>();
        Map<String, LocalDate> lastDate = new HashMap<>();
        for (MaintenancePlan plan : plans) {
            // Estado inicial escalonado: cada componente arranca con parte del intervalo consumido.
            double consumed = random.nextDouble() * 0.6;
            lastKm.put(plan.getComponent(), Math.max(0, km - Math.round(plan.getIntervalKm() * consumed)));
            lastDate.put(plan.getComponent(), start.minusDays(Math.round(plan.getIntervalDays() * consumed * 0.5)));
        }

        Vehicle vehicle = new Vehicle();
        vehicle.setPlate(p.plate());
        vehicle.setBrand(p.brand());
        vehicle.setModel(p.model());
        vehicle.setYear(p.year());
        vehicle.setFuelType(p.fuel());
        vehicle.setStatus(p.status());
        vehicle.setOwner(owner != null ? owner.getName() : "Grupo NE (datos de prueba)");
        vehicle.setOwnerId(owner != null ? owner.getId() : null);
        List<MileageReading> readings = new ArrayList<>();
        if (p.readings()) {
            readings.add(new MileageReading(start, km, "demo"));
        }
        vehicle.setMileageReadings(readings);
        vehicle.setCurrentMileage(km);
        vehicle = vehicleRepository.save(vehicle);

        LocalDate stopDriving = today.minusDays(p.readingsStopAgo());
        LocalDate stopServices = today.minusDays(p.stopServicesAgo());
        LocalDate forcedOil = p.forcedOilAgo() != null ? today.minusDays(p.forcedOilAgo()) : null;
        LocalDate nextFailure = p.failureEvery() > 0 ? start.plusDays(p.failureEvery()) : null;
        String oilComponent = plans.stream().map(MaintenancePlan::getComponent)
                .filter(c -> TextNormalizer.key(c).contains("aceite")).findFirst().orElse(plans.get(0).getComponent());

        for (LocalDate d = start.plusDays(1); !d.isAfter(today); d = d.plusDays(1)) {
            if (!d.isAfter(stopDriving)) {
                km += Math.round(p.kmPerDay() * (0.85 + random.nextDouble() * 0.3));
            }
            if (p.readings() && !d.isAfter(stopDriving)
                    && (ChronoUnit.DAYS.between(start, d) % 7 == 0 || d.equals(today) || d.equals(stopDriving))) {
                readings.add(new MileageReading(d, km, "demo"));
            }

            // Fallas correctivas (frecuentes en el perfil de fallas, raras en el resto).
            boolean failure = nextFailure != null ? !d.isBefore(nextFailure) : random.nextDouble() < 1.0 / 260;
            if (failure && !d.isAfter(stopDriving) && d.isBefore(today.minusDays(3))) {
                String[] f = FAILURES[random.nextInt(FAILURES.length)];
                MaintenanceRecord r = record(vehicle.getId(), MaintenanceType.CORRECTIVE, d, km, List.of(f[0]),
                        parts, random);
                r.setPlannedDate(d.minusDays(random.nextInt(3)));
                r.setFailureDescription(f[1]);
                r.setNotes("Falla reportada por el conductor");
                timeline.add(r);
                if (lastKm.containsKey(f[0])) {
                    lastKm.put(f[0], km);
                    lastDate.put(f[0], d);
                }
                if (nextFailure != null) {
                    nextFailure = d.plusDays(Math.max(10, p.failureEvery() - 10 + random.nextInt(21)));
                }
            }

            if (!p.services()) {
                continue;
            }
            List<String> due = new ArrayList<>();
            if (!d.isAfter(stopServices)) {
                for (MaintenancePlan plan : plans) {
                    String c = plan.getComponent();
                    long kmSince = km - lastKm.get(c);
                    long daysSince = ChronoUnit.DAYS.between(lastDate.get(c), d);
                    if (kmSince >= plan.getIntervalKm() * p.serviceFactor()
                            || daysSince >= plan.getIntervalDays() * p.serviceFactor()) {
                        due.add(c);
                    }
                }
            }
            if (d.equals(forcedOil) && !due.contains(oilComponent)) {
                due.add(oilComponent);
            }
            if (!due.isEmpty()) {
                MaintenanceRecord r = record(vehicle.getId(), MaintenanceType.PREVENTIVE, d, km, due, parts, random);
                r.setNotes("Servicio preventivo según plan");
                timeline.add(r);
                for (String c : due) {
                    lastKm.put(c, km);
                    lastDate.put(c, d);
                }
            }
        }

        if (!p.readings()) {
            // Sin lecturas: el kilometraje actual se conoce solo por la ultima orden.
            String id = vehicle.getId();
            km = timeline.stream()
                    .filter(r -> id.equals(r.getVehicleId()) && r.getMileageAtService() != null)
                    .mapToLong(MaintenanceRecord::getMileageAtService)
                    .max().orElse(km);
        }
        vehicle.setCurrentMileage(km);
        vehicle.setMileageReadings(readings);
        return vehicleRepository.save(vehicle);
    }

    /**
     * Avisos de los ultimos 18 meses: unos 7 dias antes de cada servicio preventivo
     * se aviso al propietario (correo automatico o WhatsApp si no desea correos);
     * los servicios tardios tuvieron ademas recordatorios de vencido. Incluye
     * algunos envios fallidos que se reintentaron al dia siguiente.
     */
    private int notificationHistory(List<MaintenanceRecord> timeline, Map<String, Vehicle> vehicles,
                                    Map<String, Customer> ownerByPlate, LocalDate today, Random random) {
        int count = 0;
        for (MaintenanceRecord r : timeline) {
            Vehicle v = vehicles.get(r.getVehicleId());
            if (v == null || !MaintenanceRecords.isCompleted(r) || r.getType() == MaintenanceType.CORRECTIVE) {
                continue;
            }
            Customer owner = ownerByPlate.get(v.getPlate());
            LocalDate serviceDate = r.getCompletedDate();
            if (owner == null || serviceDate == null || serviceDate.isAfter(today.minusDays(2))) {
                continue;
            }
            boolean late = "DEMO-11".equals(v.getPlate());
            LocalDate noticeDate = serviceDate.minusDays(late ? 30 : 5 + random.nextInt(5));
            List<String> components = r.getComponents() != null ? r.getComponents() : List.of();
            boolean email = Boolean.TRUE.equals(owner.getNotifyEmail()) && owner.getEmail() != null;
            boolean whatsapp = owner.getPhone() != null;
            if (email) {
                if (random.nextInt(15) == 0) {
                    notificationRepository.save(historic(owner, v, components, NotificationChannel.EMAIL,
                            NotificationStatus.FAILED, "UPCOMING", noticeDate, "Buzón del destinatario lleno (552)"));
                    noticeDate = noticeDate.plusDays(1);
                    count++;
                }
                notificationRepository.save(historic(owner, v, components, NotificationChannel.EMAIL,
                        NotificationStatus.SENT, "UPCOMING", noticeDate, null));
                count++;
            } else if (whatsapp) {
                notificationRepository.save(historic(owner, v, components, NotificationChannel.WHATSAPP,
                        NotificationStatus.MANUAL, "UPCOMING", noticeDate, null));
                count++;
            }
            if (late && (email || whatsapp)) {
                // Servicio tardio: recordatorios de vencido cada 7 dias hasta que se atendio.
                for (LocalDate d = serviceDate.minusDays(14); d.isBefore(serviceDate); d = d.plusDays(7)) {
                    notificationRepository.save(historic(owner, v, components,
                            email ? NotificationChannel.EMAIL : NotificationChannel.WHATSAPP,
                            email ? NotificationStatus.SENT : NotificationStatus.MANUAL, "OVERDUE", d, null));
                    count++;
                }
            }
        }
        return count;
    }

    private CustomerNotification historic(Customer owner, Vehicle v, List<String> components,
                                          NotificationChannel channel, NotificationStatus status, String reason,
                                          LocalDate date, String error) {
        CustomerNotification n = new CustomerNotification();
        n.setCustomerId(owner.getId());
        n.setCustomerName(owner.getName());
        n.setVehicleId(v.getId());
        n.setPlate(v.getPlate());
        n.setVehicleLabel(v.getBrand() + " " + v.getModel());
        n.setChannel(channel);
        n.setStatus(status);
        n.setReason(reason);
        n.setComponents(new ArrayList<>(components));
        n.setDedupKeys(new ArrayList<>());
        boolean overdue = "OVERDUE".equals(reason);
        String state = overdue ? "VENCIDO" : "PRÓXIMO";
        String list = String.join(", ", components);
        if (channel == NotificationChannel.EMAIL) {
            n.setRecipient(owner.getEmail());
            n.setSubject((overdue ? "Mantenimiento vencido" : "Mantenimiento próximo") + " de su vehículo "
                    + v.getBrand() + " " + v.getModel() + " (" + v.getPlate() + ")");
            n.setBody("Estimado(a) " + (owner.getContactName() != null ? owner.getContactName() : owner.getName())
                    + ":\n\nSu vehículo " + v.getBrand() + " " + v.getModel() + ", placa " + v.getPlate()
                    + ", tiene mantenimiento " + state + ": " + list
                    + ".\n\nLe recomendamos agendar su cita a la brevedad.\n\nAtentamente,\nGrupo NE");
            n.setAutomatic(true);
        } else {
            n.setRecipient("+" + owner.getPhone());
            n.setBody("Hola " + (owner.getContactName() != null ? owner.getContactName() : owner.getName())
                    + ", le saluda Grupo NE.\nSu vehículo *" + v.getBrand() + " " + v.getModel() + "* (placa "
                    + v.getPlate() + ") tiene mantenimiento " + state + ": " + list
                    + ".\n¿Desea que le agendemos una cita? Responda a este mensaje.");
            n.setWhatsappUrl("https://wa.me/" + owner.getPhone());
            n.setAutomatic(false);
            n.setRequestedBy("manager");
        }
        n.setError(error);
        n.setCreatedAt(date.atTime(7, 30).atZone(clock.getZone()).toInstant());
        return n;
    }

    /** Ordenes especiales: en progreso, planificada vencida, planificada futura, cancelada y heredada. */
    private void addScenarioOrders(Map<String, Vehicle> vehicles, List<MaintenancePlan> plans,
                                   Map<String, SparePart> parts, LocalDate today, List<MaintenanceRecord> timeline) {
        Random random = new Random(7L);
        String oil = plans.stream().map(MaintenancePlan::getComponent)
                .filter(c -> TextNormalizer.key(c).contains("aceite")).findFirst().orElse(plans.get(0).getComponent());
        String brakes = plans.stream().map(MaintenancePlan::getComponent)
                .filter(c -> TextNormalizer.key(c).contains("freno")).findFirst().orElse(oil);
        String air = plans.stream().map(MaintenancePlan::getComponent)
                .filter(c -> TextNormalizer.key(c).contains("aire")).findFirst().orElse(oil);
        for (Vehicle v : vehicles.values()) {
            long km = v.getCurrentMileage();
            switch (v.getPlate()) {
                case "DEMO-01" -> {
                    MaintenanceRecord cancelled = record(v.getId(), MaintenanceType.PREVENTIVE, today.minusDays(200),
                            null, List.of(brakes), parts, random);
                    cancelled.setStatus(MaintenanceRecords.CANCELLED);
                    cancelled.setCompletedDate(null);
                    cancelled.setInventoryApplied(false);
                    cancelled.setNotes("Cancelada: el vehículo salió a ruta antes de la cita");
                    timeline.add(cancelled);
                    MaintenanceRecord planned = record(v.getId(), MaintenanceType.PREDICTIVE, today.plusDays(15),
                            null, List.of(oil), parts, random);
                    planned.setStatus(MaintenanceRecords.PLANNED);
                    planned.setCompletedDate(null);
                    planned.setInventoryApplied(false);
                    planned.setNotes("Programada desde la predicción");
                    timeline.add(planned);
                }
                case "DEMO-08" -> {
                    MaintenanceRecord inProgress = record(v.getId(), MaintenanceType.CORRECTIVE, today.minusDays(2),
                            km, List.of(brakes), parts, random);
                    inProgress.setStatus(MaintenanceRecords.IN_PROGRESS);
                    inProgress.setCompletedDate(null);
                    inProgress.setInventoryApplied(false);
                    inProgress.setFailureDescription("Vibración al frenar en bajada");
                    inProgress.setNotes("En taller: esperando rectificación de discos");
                    timeline.add(inProgress);
                }
                case "DEMO-09" -> {
                    MaintenanceRecord overdue = record(v.getId(), MaintenanceType.PREVENTIVE, today.minusDays(10),
                            null, List.of(oil, air), parts, random);
                    overdue.setStatus(MaintenanceRecords.PLANNED);
                    overdue.setCompletedDate(null);
                    overdue.setInventoryApplied(false);
                    overdue.setNotes("Cita no atendida (orden planificada vencida)");
                    timeline.add(overdue);
                }
                case "DEMO-12" -> {
                    MaintenanceRecord legacy = record(v.getId(), MaintenanceType.PREVENTIVE, today.minusDays(300),
                            null, List.of(air), parts, random);
                    legacy.setSparePartIds(List.of(parts.get("DEMO-FLT-AIR").getId()));
                    legacy.setParts(null);
                    legacy.setInventoryApplied(true);
                    legacy.setNotes("Registro heredado de la versión anterior (solo IDs de repuestos)");
                    timeline.add(legacy);
                }
                default -> {
                }
            }
        }
    }

    private static MaintenanceRecord record(String vehicleId, MaintenanceType type, LocalDate date, Long km,
                                            List<String> components, Map<String, SparePart> parts, Random random) {
        MaintenanceRecord r = new MaintenanceRecord();
        r.setVehicleId(vehicleId);
        r.setType(type);
        r.setPlannedDate(date.minusDays(random.nextInt(2)));
        r.setCompletedDate(date);
        r.setMileageAtService(km);
        r.setStatus(MaintenanceRecords.COMPLETED);
        r.setComponents(new ArrayList<>(components));
        r.setMechanic(MECHANICS[random.nextInt(MECHANICS.length)]);
        r.setCreatedAt(Instant.now());
        List<UsedPart> used = new ArrayList<>();
        for (PartSpec spec : partSpecs()) {
            if (spec.componentKey() == null) {
                continue;
            }
            boolean matches = components.stream().anyMatch(c -> TextNormalizer.key(c).contains(spec.componentKey()));
            if (matches) {
                used.add(new UsedPart(parts.get(spec.sku()).getId(), spec.quantityPerService()));
            }
        }
        r.setParts(used);
        r.setSparePartIds(used.stream().map(UsedPart::getSparePartId).toList());
        r.setInventoryApplied(true);
        return r;
    }

    private static double cost(MaintenanceRecord record, Map<String, SparePart> parts) {
        double total = LABOR_COST;
        if (record.getParts() != null) {
            for (UsedPart used : record.getParts()) {
                total += byId(parts, used.getSparePartId()).getUnitCost() * used.getQuantity();
            }
        }
        return StockMovementService.round(total);
    }

    private static SparePart byId(Map<String, SparePart> parts, String id) {
        return parts.values().stream().filter(p -> p.getId().equals(id)).findFirst()
                .orElseThrow(() -> new IllegalStateException("Repuesto de prueba no encontrado: " + id));
    }

    private List<Vehicle> demoVehicles() {
        return vehicleRepository.findAll().stream()
                .filter(v -> v.getPlate() != null && v.getPlate().toUpperCase(Locale.ROOT).startsWith(PREFIX))
                .toList();
    }

    private List<Customer> demoCustomers() {
        return customerRepository.findAll().stream()
                .filter(c -> c.getDocumentId() != null && c.getDocumentId().toUpperCase(Locale.ROOT).startsWith(PREFIX))
                .toList();
    }

    private List<SparePart> demoParts() {
        return sparePartRepository.findAll().stream()
                .filter(p -> p.getSku() != null && p.getSku().toUpperCase(Locale.ROOT).startsWith(PREFIX))
                .toList();
    }
}
