package com.grupone.maintenance.service;

import com.grupone.maintenance.exception.ResourceNotFoundException;
import com.grupone.maintenance.model.Customer;
import com.grupone.maintenance.model.CustomerNotification;
import com.grupone.maintenance.model.NotificationChannel;
import com.grupone.maintenance.model.NotificationStatus;
import com.grupone.maintenance.model.Prediction;
import com.grupone.maintenance.model.PredictionSettings;
import com.grupone.maintenance.model.Vehicle;
import com.grupone.maintenance.repository.CustomerNotificationRepository;
import com.grupone.maintenance.repository.CustomerRepository;
import com.grupone.maintenance.repository.PredictionRepository;
import com.grupone.maintenance.repository.VehicleRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.NumberFormat;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Avisa a los clientes propietarios cuando un vehiculo tiene mantenimiento
 * proximo o vencido segun el modelo predictivo.
 *
 * <ul>
 *   <li><b>Correo automatico:</b> se envia al evaluar las predicciones (diariamente
 *       y con cada cambio). Un componente proximo se avisa una sola vez por ciclo;
 *       uno vencido se recuerda cada {@code reminderDays} dias.</li>
 *   <li><b>WhatsApp:</b> se genera un enlace wa.me con el mensaje ya redactado para
 *       que el operador lo envie desde su telefono.</li>
 * </ul>
 */
@Service
public class CustomerNotificationService {

    private static final Logger log = LoggerFactory.getLogger(CustomerNotificationService.class);
    private static final List<NotificationStatus> DELIVERED = List.of(NotificationStatus.SENT, NotificationStatus.SIMULATED);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final CustomerNotificationRepository notificationRepository;
    private final CustomerRepository customerRepository;
    private final VehicleRepository vehicleRepository;
    private final PredictionRepository predictionRepository;
    private final PredictionSettingsService settingsService;
    private final MailGateway mailGateway;
    private final Clock clock;
    private final boolean enabled;
    private final int reminderDays;
    private final String companyName;
    private final String companyPhone;

    public CustomerNotificationService(CustomerNotificationRepository notificationRepository,
                                       CustomerRepository customerRepository,
                                       VehicleRepository vehicleRepository,
                                       PredictionRepository predictionRepository,
                                       PredictionSettingsService settingsService,
                                       MailGateway mailGateway,
                                       Clock clock,
                                       @Value("${app.notifications.enabled:true}") boolean enabled,
                                       @Value("${app.notifications.reminder-days:7}") int reminderDays,
                                       @Value("${app.notifications.company-name:Grupo NE}") String companyName,
                                       @Value("${app.notifications.company-phone:}") String companyPhone) {
        this.notificationRepository = notificationRepository;
        this.customerRepository = customerRepository;
        this.vehicleRepository = vehicleRepository;
        this.predictionRepository = predictionRepository;
        this.settingsService = settingsService;
        this.mailGateway = mailGateway;
        this.clock = clock;
        this.enabled = enabled;
        this.reminderDays = Math.max(1, reminderDays);
        this.companyName = companyName;
        this.companyPhone = companyPhone;
    }

    /** Componente que requiere aviso. */
    record DueItem(Prediction prediction, boolean overdue, String dedupKey) {
    }

    /** Resultado de una evaluacion automatica. */
    public record RunSummary(int evaluatedVehicles, int sent, int simulated, int failed, int skippedNoContact) {
    }

    /** Enlace de WhatsApp listo para abrir. */
    public record WhatsappMessage(String customerName, String phone, String message, String url) {
    }

    // ------------------------------------------------------------ evaluacion automatica

    /** Revisa todas las predicciones y envia por correo los avisos nuevos. */
    public RunSummary notifyDueMaintenance() {
        if (!enabled) {
            return new RunSummary(0, 0, 0, 0, 0);
        }
        PredictionSettings settings = settingsService.get();
        LocalDate today = LocalDate.now(clock);
        Map<String, List<Prediction>> byVehicle = predictionRepository.findAll().stream()
                .collect(Collectors.groupingBy(Prediction::getVehicleId, LinkedHashMap::new, Collectors.toList()));
        int sent = 0;
        int simulated = 0;
        int failed = 0;
        int noContact = 0;
        int evaluated = 0;
        for (Map.Entry<String, List<Prediction>> entry : byVehicle.entrySet()) {
            Vehicle vehicle = vehicleRepository.findById(entry.getKey()).orElse(null);
            if (vehicle == null || vehicle.getOwnerId() == null || "INACTIVE".equalsIgnoreCase(vehicle.getStatus())) {
                continue;
            }
            List<DueItem> due = dueItems(entry.getValue(), settings, today).stream()
                    .filter(d -> !notificationRepository.existsByDedupKeysAndStatusIn(d.dedupKey(), DELIVERED))
                    .toList();
            if (due.isEmpty()) {
                continue;
            }
            evaluated++;
            Customer customer = customerRepository.findById(vehicle.getOwnerId()).orElse(null);
            if (customer == null || !Boolean.TRUE.equals(customer.getNotifyEmail()) || isBlank(customer.getEmail())) {
                noContact++;
                continue;
            }
            CustomerNotification n = sendEmail(customer, vehicle, due, true, null);
            switch (n.getStatus()) {
                case SENT -> sent++;
                case SIMULATED -> simulated++;
                default -> failed++;
            }
        }
        if (sent + simulated + failed > 0) {
            log.info("Avisos de mantenimiento a clientes: {} enviados, {} simulados, {} fallidos", sent, simulated, failed);
        }
        return new RunSummary(evaluated, sent, simulated, failed, noContact);
    }

    /** Componentes del vehiculo con mantenimiento vencido o proximo y su clave de deduplicacion. */
    List<DueItem> dueItems(List<Prediction> predictions, PredictionSettings settings, LocalDate today) {
        List<DueItem> items = new ArrayList<>();
        for (Prediction p : predictions) {
            long days = p.getDaysRemaining() != null ? p.getDaysRemaining() : Long.MAX_VALUE;
            long km = p.getKmRemaining() != null ? p.getKmRemaining() : Long.MAX_VALUE;
            boolean overdue = days < 0 || km < 0;
            boolean upcoming = !overdue && (days <= settings.getUpcomingDays() || km <= settings.getUpcomingKm());
            if (!overdue && !upcoming) {
                continue;
            }
            String cycle = p.getVehicleId() + ":" + p.getComponent() + ":" + p.getTargetKm();
            String key = overdue
                    ? "OVERDUE:" + cycle + ":" + Math.floorDiv(today.toEpochDay(), reminderDays)
                    : "UPCOMING:" + cycle;
            items.add(new DueItem(p, overdue, key));
        }
        items.sort(Comparator.comparing((DueItem d) -> !d.overdue())
                .thenComparing(d -> d.prediction().getDaysRemaining(), Comparator.nullsLast(Comparator.naturalOrder())));
        return items;
    }

    // ------------------------------------------------------------ envios a pedido

    /** Envia ahora el correo del vehiculo (aunque ya se haya avisado). */
    public CustomerNotification sendEmailNow(String vehicleId, String username) {
        Vehicle vehicle = vehicle(vehicleId);
        Customer customer = owner(vehicle);
        if (isBlank(customer.getEmail())) {
            throw new IllegalArgumentException("El cliente " + customer.getName() + " no tiene correo registrado");
        }
        List<DueItem> items = itemsForManualMessage(vehicle);
        return sendEmail(customer, vehicle, items, false, username);
    }

    /** Genera el mensaje y el enlace de WhatsApp del vehiculo y deja constancia. */
    public WhatsappMessage whatsapp(String vehicleId, String username) {
        Vehicle vehicle = vehicle(vehicleId);
        Customer customer = owner(vehicle);
        if (isBlank(customer.getPhone())) {
            throw new IllegalArgumentException("El cliente " + customer.getName() + " no tiene teléfono registrado");
        }
        List<DueItem> items = itemsForManualMessage(vehicle);
        String message = whatsappText(customer, vehicle, items);
        String url = "https://wa.me/" + customer.getPhone() + "?text="
                + URLEncoder.encode(message, StandardCharsets.UTF_8).replace("+", "%20");

        CustomerNotification n = base(customer, vehicle, items, NotificationChannel.WHATSAPP, false, username);
        n.setRecipient("+" + customer.getPhone());
        n.setBody(message);
        n.setWhatsappUrl(url);
        n.setStatus(NotificationStatus.MANUAL);
        notificationRepository.save(n);
        return new WhatsappMessage(customer.getName(), customer.getPhone(), message, url);
    }

    public List<CustomerNotification> findAll(String customerId, String vehicleId, NotificationStatus status,
                                              NotificationChannel channel, LocalDate from, LocalDate to) {
        return notificationRepository.findAll().stream()
                .filter(n -> isBlank(customerId) || customerId.equals(n.getCustomerId()))
                .filter(n -> isBlank(vehicleId) || vehicleId.equals(n.getVehicleId()))
                .filter(n -> status == null || n.getStatus() == status)
                .filter(n -> channel == null || n.getChannel() == channel)
                .filter(n -> from == null || (n.getCreatedAt() != null
                        && !n.getCreatedAt().atZone(clock.getZone()).toLocalDate().isBefore(from)))
                .filter(n -> to == null || (n.getCreatedAt() != null
                        && !n.getCreatedAt().atZone(clock.getZone()).toLocalDate().isAfter(to)))
                .sorted(Comparator.comparing(CustomerNotification::getCreatedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    public boolean isMailConfigured() {
        return mailGateway.isConfigured();
    }

    // ------------------------------------------------------------ construccion de mensajes

    private CustomerNotification sendEmail(Customer customer, Vehicle vehicle, List<DueItem> items, boolean automatic,
                                           String username) {
        CustomerNotification n = base(customer, vehicle, items, NotificationChannel.EMAIL, automatic, username);
        n.setRecipient(customer.getEmail());
        n.setSubject(subject(vehicle, items));
        n.setBody(emailText(customer, vehicle, items));
        try {
            boolean delivered = mailGateway.send(customer.getEmail(), n.getSubject(), n.getBody(),
                    emailHtml(customer, vehicle, items));
            n.setStatus(delivered ? NotificationStatus.SENT : NotificationStatus.SIMULATED);
        } catch (RuntimeException ex) {
            n.setStatus(NotificationStatus.FAILED);
            n.setError(ex.getMessage());
            log.warn("Aviso al cliente {} no enviado: {}", customer.getName(), ex.getMessage());
        }
        return notificationRepository.save(n);
    }

    private CustomerNotification base(Customer customer, Vehicle vehicle, List<DueItem> items,
                                      NotificationChannel channel, boolean automatic, String username) {
        CustomerNotification n = new CustomerNotification();
        n.setCustomerId(customer.getId());
        n.setCustomerName(customer.getName());
        n.setVehicleId(vehicle.getId());
        n.setPlate(vehicle.getPlate());
        n.setVehicleLabel(vehicle.getBrand() + " " + vehicle.getModel());
        n.setChannel(channel);
        n.setReason(reason(items));
        n.setComponents(items.stream().map(i -> i.prediction().getComponent()).toList());
        n.setDedupKeys(automatic ? items.stream().map(DueItem::dedupKey).toList() : new ArrayList<>());
        n.setAutomatic(automatic);
        n.setRequestedBy(username);
        n.setCreatedAt(Instant.now(clock));
        return n;
    }

    /** Para un envio manual: lo vencido/proximo o, si no hay nada, el componente mas cercano. */
    private List<DueItem> itemsForManualMessage(Vehicle vehicle) {
        List<Prediction> predictions = predictionRepository.findByVehicleId(vehicle.getId());
        List<DueItem> items = dueItems(predictions, settingsService.get(), LocalDate.now(clock));
        if (!items.isEmpty()) {
            return items;
        }
        return predictions.stream()
                .min(Comparator.comparing(Prediction::getDaysRemaining, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(p -> List.of(new DueItem(p, false, "INFO:" + p.getVehicleId())))
                .orElseThrow(() -> new IllegalArgumentException("El vehículo aún no tiene predicciones calculadas"));
    }

    private static String reason(List<DueItem> items) {
        boolean overdue = items.stream().anyMatch(DueItem::overdue);
        boolean upcoming = items.stream().anyMatch(i -> !i.overdue());
        return overdue && upcoming ? "MIXED" : overdue ? "OVERDUE" : "UPCOMING";
    }

    String subject(Vehicle vehicle, List<DueItem> items) {
        boolean overdue = items.stream().anyMatch(DueItem::overdue);
        return (overdue ? "Mantenimiento vencido" : "Mantenimiento próximo") + " de su vehículo "
                + vehicle.getBrand() + " " + vehicle.getModel() + " (" + vehicle.getPlate() + ")";
    }

    String emailText(Customer customer, Vehicle vehicle, List<DueItem> items) {
        StringBuilder sb = new StringBuilder();
        sb.append("Estimado(a) ").append(greetingName(customer)).append(":\n\n");
        sb.append("Le informamos el estado de mantenimiento de su vehículo ").append(vehicle.getBrand()).append(' ')
                .append(vehicle.getModel()).append(", placa ").append(vehicle.getPlate()).append(":\n\n");
        for (DueItem item : items) {
            sb.append("- ").append(line(item)).append('\n');
        }
        sb.append("\nLe recomendamos agendar su cita a la brevedad para evitar fallas y mayores costos de reparación.");
        sb.append("\n\nAtentamente,\n").append(companyName);
        if (!isBlank(companyPhone)) {
            sb.append("\nTeléfono: ").append(companyPhone);
        }
        sb.append("\n\nEste aviso fue generado automáticamente por el sistema de mantenimiento predictivo.");
        return sb.toString();
    }

    String emailHtml(Customer customer, Vehicle vehicle, List<DueItem> items) {
        StringBuilder rows = new StringBuilder();
        for (DueItem item : items) {
            Prediction p = item.prediction();
            String color = item.overdue() ? "#b91c1c" : "#b45309";
            String state = item.overdue() ? "Vencido" : "Próximo";
            rows.append("<tr>")
                    .append(td(escape(p.getComponent())))
                    .append(td("<strong style=\"color:" + color + "\">" + state + "</strong>"))
                    .append(td(escape(remaining(p))))
                    .append(td(p.getEstimatedDate() != null ? p.getEstimatedDate().format(DATE) : "-"))
                    .append("</tr>");
        }
        return "<div style=\"font-family:Arial,sans-serif;color:#1f2937;max-width:640px\">"
                + "<h2 style=\"color:#1d4ed8;margin-bottom:4px\">" + escape(companyName) + "</h2>"
                + "<p>Estimado(a) <strong>" + escape(greetingName(customer)) + "</strong>:</p>"
                + "<p>Le informamos el estado de mantenimiento de su vehículo <strong>"
                + escape(vehicle.getBrand() + " " + vehicle.getModel()) + "</strong>, placa <strong>"
                + escape(vehicle.getPlate()) + "</strong>"
                + (vehicle.getCurrentMileage() != null ? " (" + km(vehicle.getCurrentMileage()) + " km)" : "") + ":</p>"
                + "<table style=\"border-collapse:collapse;width:100%;font-size:14px\">"
                + "<tr style=\"background:#eff6ff\">" + th("Componente") + th("Estado") + th("Restante") + th("Fecha estimada") + "</tr>"
                + rows + "</table>"
                + "<p>Le recomendamos agendar su cita a la brevedad para evitar fallas y mayores costos de reparación.</p>"
                + "<p>Atentamente,<br><strong>" + escape(companyName) + "</strong>"
                + (isBlank(companyPhone) ? "" : "<br>Teléfono: " + escape(companyPhone)) + "</p>"
                + "<p style=\"font-size:12px;color:#6b7280\">Aviso generado automáticamente por el sistema de mantenimiento predictivo.</p>"
                + "</div>";
    }

    String whatsappText(Customer customer, Vehicle vehicle, List<DueItem> items) {
        StringBuilder sb = new StringBuilder();
        sb.append("Hola ").append(greetingName(customer)).append(", le saluda ").append(companyName).append(".\n");
        sb.append("Su vehículo *").append(vehicle.getBrand()).append(' ').append(vehicle.getModel())
                .append("* (placa ").append(vehicle.getPlate()).append(") tiene:\n");
        for (DueItem item : items) {
            sb.append("• ").append(line(item)).append('\n');
        }
        sb.append("¿Desea que le agendemos una cita? Responda a este mensaje.");
        return sb.toString();
    }

    private static String line(DueItem item) {
        Prediction p = item.prediction();
        String state = item.overdue() ? "VENCIDO" : (item.dedupKey().startsWith("INFO") ? "próximo servicio" : "PRÓXIMO");
        String date = p.getEstimatedDate() != null ? " (fecha estimada " + p.getEstimatedDate().format(DATE) + ")" : "";
        return p.getComponent() + ": " + state + " - " + remaining(p) + date;
    }

    private static String remaining(Prediction p) {
        long days = p.getDaysRemaining() != null ? p.getDaysRemaining() : 0;
        long kms = p.getKmRemaining() != null ? p.getKmRemaining() : 0;
        if (days < 0 || kms < 0) {
            List<String> parts = new ArrayList<>();
            if (kms < 0) {
                parts.add("excedido por " + km(-kms) + " km");
            }
            if (days < 0) {
                parts.add("vencido hace " + (-days) + " días");
            }
            return String.join(" y ", parts);
        }
        return "faltan " + days + " días o " + km(kms) + " km";
    }

    private static String greetingName(Customer c) {
        return !isBlank(c.getContactName()) ? c.getContactName() : c.getName();
    }

    private static String km(long value) {
        return NumberFormat.getIntegerInstance(new Locale("es", "VE")).format(value);
    }

    private static String td(String content) {
        return "<td style=\"padding:6px 8px;border-bottom:1px solid #e5e7eb\">" + content + "</td>";
    }

    private static String th(String content) {
        return "<th style=\"padding:6px 8px;text-align:left\">" + content + "</th>";
    }

    private static String escape(String value) {
        return value == null ? "" : value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private Vehicle vehicle(String vehicleId) {
        return vehicleRepository.findById(vehicleId)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found: " + vehicleId));
    }

    private Customer owner(Vehicle vehicle) {
        if (vehicle.getOwnerId() == null) {
            throw new IllegalArgumentException("El vehículo " + vehicle.getPlate() + " no tiene cliente propietario asignado");
        }
        return customerRepository.findById(vehicle.getOwnerId())
                .orElseThrow(() -> new IllegalArgumentException("El cliente propietario ya no existe"));
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
