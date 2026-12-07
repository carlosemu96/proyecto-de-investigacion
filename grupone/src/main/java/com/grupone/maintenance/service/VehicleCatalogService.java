package com.grupone.maintenance.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Optional;

/**
 * Catalogo de marcas y modelos de vehiculos (resources/catalog/vehicle-catalog.json).
 * Se usa para sugerir modelos por marca y para guardar la marca y el modelo con su
 * escritura oficial ("toyota hilux" se guarda como "Toyota" / "Hilux").
 */
@Service
public class VehicleCatalogService {

    /** Marca con sus modelos. */
    public record CatalogBrand(String brand, List<String> models) {
    }

    private final List<CatalogBrand> catalog;

    @Autowired
    public VehicleCatalogService(ObjectMapper objectMapper) {
        this.catalog = load(objectMapper);
    }

    VehicleCatalogService(List<CatalogBrand> catalog) {
        this.catalog = catalog;
    }

    private static List<CatalogBrand> load(ObjectMapper objectMapper) {
        try (InputStream in = new ClassPathResource("catalog/vehicle-catalog.json").getInputStream()) {
            return objectMapper.readValue(in, new TypeReference<List<CatalogBrand>>() {
            });
        } catch (IOException ex) {
            throw new IllegalStateException("No fue posible leer el catalogo de vehiculos", ex);
        }
    }

    public List<CatalogBrand> findAll() {
        return catalog;
    }

    public List<String> modelsOf(String brand) {
        return findBrand(brand).map(CatalogBrand::models).orElse(List.of());
    }

    public Optional<CatalogBrand> findBrand(String brand) {
        String key = TextNormalizer.key(brand);
        return catalog.stream().filter(b -> TextNormalizer.key(b.brand()).equals(key)).findFirst();
    }

    /** Nombre oficial de la marca si existe en el catalogo; si no, el texto limpio. */
    public String canonicalBrand(String brand) {
        return findBrand(brand).map(CatalogBrand::brand).orElse(TextNormalizer.compact(brand));
    }

    /** Nombre oficial del modelo dentro de la marca si existe; si no, el texto limpio. */
    public String canonicalModel(String brand, String model) {
        String key = TextNormalizer.key(model);
        return modelsOf(brand).stream()
                .filter(m -> TextNormalizer.key(m).equals(key))
                .findFirst()
                .orElse(TextNormalizer.compact(model));
    }
}
