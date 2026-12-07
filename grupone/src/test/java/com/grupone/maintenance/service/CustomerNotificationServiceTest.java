package com.grupone.maintenance.service;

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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Avisos de mantenimiento proximo/vencido al cliente propietario. */
class CustomerNotificationServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 6, 30);

    private final CustomerNotificationRepository notifications = mock(CustomerNotificationRepository.class);
    private final CustomerRepository customers = mock(CustomerRepository.class);
    private final VehicleRepository vehicles = mock(VehicleRepository.class);
    private final PredictionRepository predictions = mock(PredictionRepository.class);
    private final PredictionSettingsService settings = mock(PredictionSettingsService.class);
    private final MailGateway mail = mock(MailGateway.class);
    private final CustomerNotificationService service = new CustomerNotificationService(notifications, customers,
            vehicles, predictions, settings, mail,
            Clock.fixed(TODAY.atStartOfDay(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault()),
            true, 7, "Grupo NE", "+58 412-0000000");

    private Customer customer;
    private Vehicle vehicle;

    @BeforeEach
    void setUp() {
        when(settings.get()).thenReturn(new PredictionSettings());
        when(notifications.save(any(CustomerNotification.class))).thenAnswer(inv -> inv.getArgument(0));
        customer = new Customer();
        customer.setId("c1");
        customer.setName("Carlos Rodríguez");
        customer.setEmail("carlos@example.com");
        customer.setPhone("584241112233");
        customer.setNotifyEmail(true);
        vehicle = new Vehicle();
        vehicle.setId("v1");
        vehicle.setPlate("AB123CD");
        vehicle.setBrand("Toyota");
        vehicle.setModel("Corolla");
        vehicle.setStatus("ACTIVE");
        vehicle.setOwnerId("c1");
        when(vehicles.findById("v1")).thenReturn(Optional.of(vehicle));
        when(customers.findById("c1")).thenReturn(Optional.of(customer));
    }

    @Test
    void upcomingMaintenanceIsEmailedOnceToTheOwner() {
        when(predictions.findAll()).thenReturn(List.of(prediction(5, 300)));
        when(mail.send(anyString(), anyString(), anyString(), anyString())).thenReturn(true);

        CustomerNotificationService.RunSummary first = service.notifyDueMaintenance();

        assertThat(first.sent()).isEqualTo(1);
        ArgumentCaptor<CustomerNotification> saved = ArgumentCaptor.forClass(CustomerNotification.class);
        verify(notifications).save(saved.capture());
        CustomerNotification n = saved.getValue();
        assertThat(n.getStatus()).isEqualTo(NotificationStatus.SENT);
        assertThat(n.getChannel()).isEqualTo(NotificationChannel.EMAIL);
        assertThat(n.getReason()).isEqualTo("UPCOMING");
        assertThat(n.getSubject()).contains("Mantenimiento próximo").contains("AB123CD");
        assertThat(n.getBody()).contains("Carlos Rodríguez").contains("Cambio de aceite").contains("faltan 5 días");
        assertThat(n.getDedupKeys()).containsExactly("UPCOMING:v1:Cambio de aceite:50000");

        when(notifications.existsByDedupKeysAndStatusIn(eq("UPCOMING:v1:Cambio de aceite:50000"), anyCollection()))
                .thenReturn(true);
        assertThat(service.notifyDueMaintenance().sent()).isZero();
    }

    @Test
    void withoutMailServerTheNoticeIsRecordedAsSimulated() {
        when(predictions.findAll()).thenReturn(List.of(prediction(-3, -150)));
        when(mail.send(anyString(), anyString(), anyString(), anyString())).thenReturn(false);

        CustomerNotificationService.RunSummary summary = service.notifyDueMaintenance();

        assertThat(summary.simulated()).isEqualTo(1);
        ArgumentCaptor<CustomerNotification> saved = ArgumentCaptor.forClass(CustomerNotification.class);
        verify(notifications).save(saved.capture());
        assertThat(saved.getValue().getReason()).isEqualTo("OVERDUE");
        assertThat(saved.getValue().getBody()).contains("VENCIDO").contains("excedido por 150 km");
    }

    @Test
    void ownersWhoDeclinedEmailAreNotContacted() {
        customer.setNotifyEmail(false);
        when(predictions.findAll()).thenReturn(List.of(prediction(5, 300)));

        CustomerNotificationService.RunSummary summary = service.notifyDueMaintenance();

        assertThat(summary.skippedNoContact()).isEqualTo(1);
        verify(mail, never()).send(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void vehiclesWithTimeLeftOrWithoutOwnerAreIgnored() {
        vehicle.setOwnerId(null);
        when(predictions.findAll()).thenReturn(List.of(prediction(5, 300)));
        assertThat(service.notifyDueMaintenance().evaluatedVehicles()).isZero();

        vehicle.setOwnerId("c1");
        when(predictions.findAll()).thenReturn(List.of(prediction(90, 4000)));
        assertThat(service.notifyDueMaintenance().evaluatedVehicles()).isZero();
        verify(notifications, never()).save(any());
    }

    @Test
    void overdueRemindersRepeatEveryReminderPeriod() {
        Prediction p = prediction(-3, -150);
        String today = service.dueItems(List.of(p), new PredictionSettings(), TODAY).get(0).dedupKey();
        String nextPeriod = service.dueItems(List.of(p), new PredictionSettings(), TODAY.plusDays(7)).get(0).dedupKey();

        assertThat(today).startsWith("OVERDUE:");
        assertThat(nextPeriod).isNotEqualTo(today);
    }

    @Test
    void whatsappLinkContainsThePhoneAndTheEncodedMessage() {
        when(predictions.findByVehicleId("v1")).thenReturn(List.of(prediction(5, 300)));

        CustomerNotificationService.WhatsappMessage msg = service.whatsapp("v1", "admin");

        assertThat(msg.url()).startsWith("https://wa.me/584241112233?text=");
        assertThat(msg.url()).doesNotContain(" ").doesNotContain("+");
        assertThat(msg.message()).contains("Toyota Corolla").contains("AB123CD").contains("Cambio de aceite");
        ArgumentCaptor<CustomerNotification> saved = ArgumentCaptor.forClass(CustomerNotification.class);
        verify(notifications).save(saved.capture());
        assertThat(saved.getValue().getStatus()).isEqualTo(NotificationStatus.MANUAL);
        assertThat(saved.getValue().getChannel()).isEqualTo(NotificationChannel.WHATSAPP);
    }

    private static Prediction prediction(long days, long km) {
        Prediction p = new Prediction();
        p.setVehicleId("v1");
        p.setPlate("AB123CD");
        p.setVehicleLabel("Toyota Corolla");
        p.setComponent("Cambio de aceite");
        p.setTargetKm(50_000L);
        p.setDaysRemaining(days);
        p.setKmRemaining(km);
        p.setEstimatedDate(TODAY.plusDays(days));
        return p;
    }
}
