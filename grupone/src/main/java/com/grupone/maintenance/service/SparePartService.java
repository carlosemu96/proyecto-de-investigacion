package com.grupone.maintenance.service;

import com.grupone.maintenance.exception.ResourceNotFoundException;
import com.grupone.maintenance.model.MovementType;
import com.grupone.maintenance.model.PartCategory;
import com.grupone.maintenance.model.SparePart;
import com.grupone.maintenance.repository.SparePartRepository;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

@Service
public class SparePartService {

    private final SparePartRepository sparePartRepository;
    private final BrandService brandService;
    private final StockMovementService stockMovementService;

    public SparePartService(SparePartRepository sparePartRepository, BrandService brandService,
                            StockMovementService stockMovementService) {
        this.sparePartRepository = sparePartRepository;
        this.brandService = brandService;
        this.stockMovementService = stockMovementService;
    }

    public List<SparePart> findAll() {
        return sparePartRepository.findAll();
    }

    public List<SparePart> findAll(List<String> categories) {
        List<String> normalizedCategories = normalizeCategories(categories);
        if (normalizedCategories.isEmpty()) {
            return findAll();
        }
        return sparePartRepository.findByCategoryIn(normalizedCategories);
    }

    /** Filtra por una o varias categorias y, opcionalmente, por marca. */
    public List<SparePart> findAll(List<String> categories, String brand) {
        List<SparePart> parts = findAll(categories);
        String brandKey = TextNormalizer.key(brand);
        if (brandKey.isEmpty()) {
            return parts;
        }
        return parts.stream()
                .filter(p -> TextNormalizer.key(p.getBrand()).equals(brandKey))
                .toList();
    }

    /** Catalogo de categorias estandarizadas (codigo y etiqueta en espanol). */
    public List<Map<String, String>> categoryCatalog() {
        return Arrays.stream(PartCategory.values())
                .map(c -> Map.of("code", c.name(), "label", c.getLabel()))
                .toList();
    }

    /** Marcas efectivamente asignadas a repuestos (para filtros). */
    public List<String> findUsedBrands() {
        return sparePartRepository.findAll().stream()
                .map(SparePart::getBrand)
                .filter(Objects::nonNull)
                .filter(b -> !b.isBlank())
                .distinct()
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
    }

    public List<String> findCategories() {
        return sparePartRepository.findAll().stream()
                .map(SparePart::getCategory)
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(category -> !category.isBlank())
                .distinct()
                .sorted(Comparator.naturalOrder())
                .toList();
    }

    public List<SparePart> findLowStock() {
        return sparePartRepository.findAll().stream()
                .filter(part -> part.getStock() <= part.getMinStock())
                .toList();
    }

    public SparePart findById(String id) {
        return sparePartRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Spare part not found: " + id));
    }

    public SparePart create(SparePart sparePart) {
        return create(sparePart, null);
    }

    /** Crea el repuesto y abre su kardex con el saldo inicial indicado. */
    public SparePart create(SparePart sparePart, String username) {
        standardize(sparePart);
        sparePartRepository.findBySku(sparePart.getSku()).ifPresent(existing -> {
            throw new IllegalArgumentException("SKU already exists: " + sparePart.getSku());
        });
        int initialStock = sparePart.getStock() != null ? sparePart.getStock() : 0;
        if (initialStock < 0) {
            throw new IllegalArgumentException("Stock cannot be negative");
        }
        double initialCost = sparePart.getUnitCost() != null ? sparePart.getUnitCost() : 0;
        sparePart.setStock(0);
        SparePart saved = sparePartRepository.save(sparePart);
        if (initialStock > 0) {
            stockMovementService.registerAutomatic(saved, new StockMovementService.Movement(
                    MovementType.INITIAL, initialStock, initialCost, null, null, null, null,
                    "Saldo inicial al registrar el repuesto", username));
        } else {
            stockMovementService.ensureInitialBalance(saved);
        }
        return saved;
    }

    public SparePart update(String id, SparePart updated) {
        return update(id, updated, null);
    }

    /**
     * Actualiza los datos del repuesto. Una diferencia de stock no se escribe
     * directo: se registra como ajuste en el kardex para conservar la trazabilidad.
     */
    public SparePart update(String id, SparePart updated, String username) {
        SparePart existing = findById(id);
        standardize(updated);
        if (!existing.getSku().equals(updated.getSku())) {
            sparePartRepository.findBySku(updated.getSku()).ifPresent(conflict -> {
                throw new IllegalArgumentException("SKU already exists: " + updated.getSku());
            });
        }

        existing.setSku(updated.getSku());
        existing.setName(updated.getName());
        existing.setCategory(updated.getCategory());
        existing.setBrand(updated.getBrand());
        existing.setMinStock(updated.getMinStock());
        existing.setLeadTimeDays(updated.getLeadTimeDays());
        boolean noValuedStock = existing.getStock() == null || existing.getStock() == 0;
        if (updated.getUnitCost() != null && (noValuedStock || !stockMovementService.hasMovements(existing.getId()))) {
            // Con existencias valorizadas el costo lo fija el promedio ponderado del kardex.
            existing.setUnitCost(updated.getUnitCost());
        }
        SparePart saved = sparePartRepository.save(existing);
        stockMovementService.ensureInitialBalance(saved);

        int currentStock = saved.getStock() != null ? saved.getStock() : 0;
        int targetStock = updated.getStock() != null ? updated.getStock() : currentStock;
        if (targetStock < 0) {
            throw new IllegalArgumentException("Stock cannot be negative");
        }
        stockMovementService.adjust(saved, targetStock - currentStock,
                "Ajuste al editar el repuesto", username);
        return findById(id);
    }

    public SparePart adjustStock(String id, Integer delta) {
        return adjustStock(id, delta, null);
    }

    public SparePart adjustStock(String id, Integer delta, String username) {
        SparePart part = findById(id);
        int newStock = part.getStock() + delta;
        if (newStock < 0) {
            throw new IllegalArgumentException("Stock cannot be negative");
        }
        stockMovementService.ensureInitialBalance(part);
        stockMovementService.adjust(part, delta, "Ajuste rápido de stock", username);
        return findById(id);
    }

    public void delete(String id) {
        SparePart existing = findById(id);
        sparePartRepository.delete(existing);
        stockMovementService.deleteBySparePart(id);
    }

    /**
     * Estandariza los datos antes de guardar: SKU en mayusculas, nombre sin espacios
     * sobrantes, categoria del catalogo y marca registrada con su nombre canonico.
     */
    void standardize(SparePart part) {
        part.setSku(part.getSku().trim().toUpperCase(Locale.ROOT));
        part.setName(TextNormalizer.compact(part.getName()));
        PartCategory category = PartCategory.resolve(part.getCategory())
                .orElseThrow(() -> new IllegalArgumentException("Categoría no válida: " + part.getCategory()
                        + ". Seleccione una categoría del catálogo"));
        part.setCategory(category.name());
        part.setBrand(brandService.resolve(part.getBrand()));
    }

    /** Recorta, convierte sinonimos al codigo del catalogo y elimina duplicados. */
    private List<String> normalizeCategories(List<String> categories) {
        if (categories == null) {
            return List.of();
        }
        return categories.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(category -> !category.isBlank())
                .map(category -> PartCategory.resolve(category).map(Enum::name).orElse(category))
                .distinct()
                .toList();
    }

    /** Convierte las categorias existentes escritas a mano al codigo del catalogo. */
    public int normalizeExistingCategories() {
        List<SparePart> changed = sparePartRepository.findAll().stream()
                .filter(p -> p.getCategory() != null)
                .filter(p -> PartCategory.resolve(p.getCategory())
                        .map(c -> !c.name().equals(p.getCategory()))
                        .orElse(false))
                .peek(p -> p.setCategory(PartCategory.resolve(p.getCategory()).orElseThrow().name()))
                .toList();
        sparePartRepository.saveAll(changed);
        return changed.size();
    }
}
