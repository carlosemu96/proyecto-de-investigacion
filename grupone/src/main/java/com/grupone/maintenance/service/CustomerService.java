package com.grupone.maintenance.service;

import com.grupone.maintenance.exception.ResourceNotFoundException;
import com.grupone.maintenance.model.Customer;
import com.grupone.maintenance.model.Vehicle;
import com.grupone.maintenance.repository.CustomerRepository;
import com.grupone.maintenance.repository.VehicleRepository;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Clientes propietarios de vehiculos. */
@Service
public class CustomerService {

    private final CustomerRepository customerRepository;
    private final VehicleRepository vehicleRepository;
    private final Clock clock;

    public CustomerService(CustomerRepository customerRepository, VehicleRepository vehicleRepository, Clock clock) {
        this.customerRepository = customerRepository;
        this.vehicleRepository = vehicleRepository;
        this.clock = clock;
    }

    /** Lista ordenada por nombre; {@code search} filtra por nombre, documento, correo o telefono. */
    public List<Customer> findAll(String search) {
        String q = search == null ? "" : TextNormalizer.key(search);
        return customerRepository.findAll().stream()
                .filter(c -> q.isEmpty()
                        || TextNormalizer.key(c.getName()).contains(q)
                        || TextNormalizer.key(c.getDocumentId()).contains(q)
                        || TextNormalizer.key(c.getEmail()).contains(q)
                        || (c.getPhone() != null && c.getPhone().contains(q)))
                .sorted(Comparator.comparing(c -> TextNormalizer.key(c.getName())))
                .toList();
    }

    public Customer findById(String id) {
        return customerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Cliente no encontrado: " + id));
    }

    public List<Vehicle> vehiclesOf(String customerId) {
        findById(customerId);
        return vehicleRepository.findByOwnerId(customerId);
    }

    public Customer create(Customer customer) {
        standardize(customer);
        ensureUniqueDocument(customer.getDocumentId(), null);
        customer.setId(null);
        customer.setCreatedAt(Instant.now(clock));
        return customerRepository.save(customer);
    }

    public Customer update(String id, Customer updated) {
        Customer existing = findById(id);
        standardize(updated);
        ensureUniqueDocument(updated.getDocumentId(), id);
        existing.setName(updated.getName());
        existing.setDocumentId(updated.getDocumentId());
        existing.setCustomerType(updated.getCustomerType());
        existing.setContactName(updated.getContactName());
        existing.setEmail(updated.getEmail());
        existing.setPhone(updated.getPhone());
        existing.setAddress(updated.getAddress());
        existing.setNotifyEmail(updated.getNotifyEmail());
        existing.setNotifyWhatsapp(updated.getNotifyWhatsapp());
        existing.setNotes(updated.getNotes());
        Customer saved = customerRepository.save(existing);
        // El nombre del propietario se copia en los vehiculos para mostrarlo sin consultas extra.
        for (Vehicle vehicle : vehicleRepository.findByOwnerId(id)) {
            vehicle.setOwner(saved.getName());
            vehicleRepository.save(vehicle);
        }
        return saved;
    }

    /** No se elimina un cliente con vehiculos asignados (primero se reasignan). */
    public void delete(String id) {
        Customer existing = findById(id);
        int vehicles = vehicleRepository.findByOwnerId(id).size();
        if (vehicles > 0) {
            throw new IllegalArgumentException("El cliente tiene " + vehicles
                    + " vehículo(s) asignado(s). Reasígnelos antes de eliminarlo.");
        }
        customerRepository.delete(existing);
    }

    /**
     * Normaliza el telefono a formato internacional (solo digitos). Un numero
     * venezolano local (0414-1234567) se convierte a 584141234567.
     */
    public static String normalizePhone(String phone) {
        if (phone == null) {
            return null;
        }
        String digits = phone.replaceAll("\\D", "");
        if (digits.isEmpty()) {
            return null;
        }
        if (digits.startsWith("0") && digits.length() == 11) {
            digits = "58" + digits.substring(1);
        } else if (digits.length() == 10 && digits.startsWith("4")) {
            digits = "58" + digits;
        }
        return digits;
    }

    static void standardize(Customer c) {
        c.setName(c.getName() == null ? null : c.getName().trim().replaceAll("\\s+", " "));
        if (c.getDocumentId() != null) {
            String doc = c.getDocumentId().trim().toUpperCase(Locale.ROOT).replaceAll("\\s+", "");
            c.setDocumentId(doc.isEmpty() ? null : doc);
        }
        if (c.getEmail() != null) {
            String email = c.getEmail().trim().toLowerCase(Locale.ROOT);
            c.setEmail(email.isEmpty() ? null : email);
        }
        c.setPhone(normalizePhone(c.getPhone()));
        if (c.getCustomerType() == null || c.getCustomerType().isBlank()) {
            c.setCustomerType("NATURAL");
        }
        if (c.getNotifyEmail() == null) {
            c.setNotifyEmail(Boolean.TRUE);
        }
        if (c.getNotifyWhatsapp() == null) {
            c.setNotifyWhatsapp(Boolean.TRUE);
        }
    }

    private void ensureUniqueDocument(String documentId, String currentId) {
        if (documentId == null) {
            return;
        }
        customerRepository.findByDocumentId(documentId)
                .filter(other -> !other.getId().equals(currentId))
                .ifPresent(other -> {
                    throw new IllegalArgumentException("Ya existe un cliente con el documento " + documentId
                            + " (" + other.getName() + ")");
                });
    }
}
