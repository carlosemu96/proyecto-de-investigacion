package com.grupone.maintenance.model;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * Cliente propietario de uno o varios vehiculos. Sus datos de contacto se usan
 * para notificarle el mantenimiento proximo o vencido por correo y WhatsApp.
 */
@Document(collection = "customers")
public class Customer {

    @Id
    private String id;

    @NotBlank
    @Size(max = 120)
    private String name;

    /** Cedula o RIF (V-12345678, J-40123456-7). */
    @Size(max = 20)
    @Indexed
    private String documentId;

    /** Persona natural (NATURAL) o empresa (COMPANY). */
    private String customerType = "NATURAL";

    /** Persona de contacto cuando el cliente es una empresa. */
    @Size(max = 120)
    private String contactName;

    @Email
    @Size(max = 120)
    private String email;

    /** Telefono movil con codigo de pais, solo digitos (584141234567). */
    @Size(max = 20)
    private String phone;

    @Size(max = 250)
    private String address;

    private Boolean notifyEmail = Boolean.TRUE;

    private Boolean notifyWhatsapp = Boolean.TRUE;

    @Size(max = 500)
    private String notes;

    private Instant createdAt;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDocumentId() {
        return documentId;
    }

    public void setDocumentId(String documentId) {
        this.documentId = documentId;
    }

    public String getCustomerType() {
        return customerType;
    }

    public void setCustomerType(String customerType) {
        this.customerType = customerType;
    }

    public String getContactName() {
        return contactName;
    }

    public void setContactName(String contactName) {
        this.contactName = contactName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public Boolean getNotifyEmail() {
        return notifyEmail;
    }

    public void setNotifyEmail(Boolean notifyEmail) {
        this.notifyEmail = notifyEmail;
    }

    public Boolean getNotifyWhatsapp() {
        return notifyWhatsapp;
    }

    public void setNotifyWhatsapp(Boolean notifyWhatsapp) {
        this.notifyWhatsapp = notifyWhatsapp;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
