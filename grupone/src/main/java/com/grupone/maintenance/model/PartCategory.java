package com.grupone.maintenance.model;

import com.grupone.maintenance.service.TextNormalizer;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Catalogo estandarizado de categorias de repuestos. Se guarda el codigo
 * (compatible con los datos existentes) y se muestra la etiqueta en espanol.
 */
public enum PartCategory {
    FILTERS("Filtros", "filtro", "filtros"),
    FLUIDS("Lubricantes y fluidos", "fluido", "fluidos", "lubricante", "lubricantes", "aceite", "aceites"),
    BRAKES("Frenos", "freno", "frenos"),
    ENGINE("Motor", "motor", "motores"),
    IGNITION("Encendido", "encendido", "bujia", "bujias"),
    ELECTRICAL("Sistema eléctrico", "electrico", "electricos", "electricidad", "electrical", "bateria", "baterias"),
    SUSPENSION("Suspensión y dirección", "suspension", "direccion", "suspensionydireccion"),
    TIRES("Neumáticos", "neumatico", "neumaticos", "caucho", "cauchos", "llanta", "llantas", "tire"),
    TRANSMISSION("Transmisión", "transmision", "caja", "embrague", "clutch"),
    COOLING("Refrigeración", "refrigeracion", "enfriamiento", "radiador"),
    BELTS("Correas y mangueras", "correa", "correas", "manguera", "mangueras", "belt"),
    BODY("Carrocería y accesorios", "carroceria", "accesorio", "accesorios"),
    OTHER("Otros", "otro", "otros", "varios", "general");

    private final String label;
    private final List<String> aliases;

    PartCategory(String label, String... aliases) {
        this.label = label;
        this.aliases = Arrays.asList(aliases);
    }

    public String getLabel() {
        return label;
    }

    /**
     * Resuelve un texto (codigo, etiqueta o sinonimo, con o sin acentos) a una
     * categoria del catalogo. Ej.: "filtros", "FILTERS" y "Filtros" -> FILTERS.
     */
    public static Optional<PartCategory> resolve(String value) {
        String key = TextNormalizer.key(value);
        if (key.isEmpty()) {
            return Optional.empty();
        }
        for (PartCategory category : values()) {
            if (TextNormalizer.key(category.name()).equals(key)
                    || TextNormalizer.key(category.label).equals(key)
                    || category.aliases.contains(key)) {
                return Optional.of(category);
            }
        }
        return Optional.empty();
    }
}
