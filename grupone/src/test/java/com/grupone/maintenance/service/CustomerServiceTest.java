package com.grupone.maintenance.service;

import com.grupone.maintenance.model.Customer;
import com.grupone.maintenance.model.Vehicle;
import com.grupone.maintenance.repository.CustomerRepository;
import com.grupone.maintenance.repository.VehicleRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CustomerServiceTest {

    private final CustomerRepository customers = mock(CustomerRepository.class);
    private final VehicleRepository vehicles = mock(VehicleRepository.class);
    private final CustomerService service = new CustomerService(customers, vehicles, Clock.systemDefaultZone());

    @Test
    void venezuelanLocalPhonesAreConvertedToInternationalFormat() {
        assertThat(CustomerService.normalizePhone("0414-123.45.67")).isEqualTo("584141234567");
        assertThat(CustomerService.normalizePhone("+58 412 765 4321")).isEqualTo("584127654321");
        assertThat(CustomerService.normalizePhone("4241112233")).isEqualTo("584241112233");
        assertThat(CustomerService.normalizePhone("  ")).isNull();
    }

    @Test
    void createNormalizesContactData() {
        when(customers.save(any(Customer.class))).thenAnswer(inv -> inv.getArgument(0));
        Customer c = new Customer();
        c.setName("  Ana   Pérez ");
        c.setDocumentId(" v-12345678 ");
        c.setEmail(" Ana@Correo.COM ");
        c.setPhone("0414 1234567");

        Customer saved = service.create(c);

        assertThat(saved.getName()).isEqualTo("Ana Pérez");
        assertThat(saved.getDocumentId()).isEqualTo("V-12345678");
        assertThat(saved.getEmail()).isEqualTo("ana@correo.com");
        assertThat(saved.getPhone()).isEqualTo("584141234567");
    }

    @Test
    void documentMustBeUnique() {
        Customer other = new Customer();
        other.setId("x");
        other.setName("Otro");
        when(customers.findByDocumentId("V-1")).thenReturn(Optional.of(other));
        Customer c = new Customer();
        c.setName("Nuevo");
        c.setDocumentId("V-1");

        assertThatThrownBy(() -> service.create(c)).hasMessageContaining("Ya existe");
    }

    @Test
    void customerWithVehiclesCannotBeDeleted() {
        Customer c = new Customer();
        c.setId("c1");
        when(customers.findById("c1")).thenReturn(Optional.of(c));
        when(vehicles.findByOwnerId("c1")).thenReturn(List.of(new Vehicle()));

        assertThatThrownBy(() -> service.delete("c1")).hasMessageContaining("vehículo");
    }
}
