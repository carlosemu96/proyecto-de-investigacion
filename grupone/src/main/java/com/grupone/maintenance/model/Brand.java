package com.grupone.maintenance.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Marca de repuestos del catalogo estandarizado. normalizedKey evita duplicados
 * como "Bosch", "BOSCH" o "bosch " registrados como marcas distintas.
 */
@Document(collection = "brands")
public class Brand {

    @Id
    private String id;

    @NotBlank
    @Size(max = 60)
    private String name;

    @Indexed(unique = true)
    private String normalizedKey;

    private boolean active = true;

    public Brand() {
    }

    public Brand(String name, String normalizedKey) {
        this.name = name;
        this.normalizedKey = normalizedKey;
    }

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

    public String getNormalizedKey() {
        return normalizedKey;
    }

    public void setNormalizedKey(String normalizedKey) {
        this.normalizedKey = normalizedKey;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }
}
