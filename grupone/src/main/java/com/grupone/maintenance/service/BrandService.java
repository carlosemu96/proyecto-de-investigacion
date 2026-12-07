package com.grupone.maintenance.service;

import com.grupone.maintenance.exception.ResourceNotFoundException;
import com.grupone.maintenance.model.Brand;
import com.grupone.maintenance.model.SparePart;
import com.grupone.maintenance.repository.BrandRepository;
import com.grupone.maintenance.repository.SparePartRepository;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;

/**
 * Catalogo estandarizado de marcas de repuestos. Los repuestos solo pueden usar
 * marcas registradas aqui, y no se permiten duplicados que difieran solo en
 * mayusculas, acentos, espacios o guiones.
 */
@Service
public class BrandService {

    /** Marcas de referencia cargadas al iniciar si el catalogo esta vacio. */
    public static final List<String> DEFAULT_BRANDS = List.of(
            "ACDelco", "Bosch", "Brembo", "Bridgestone", "Castrol", "Champion", "Dayco", "Denso",
            "Febi Bilstein", "Fram", "Gates", "Genérico", "Goodyear", "KYB", "Mann-Filter", "Michelin",
            "Mobil", "Monroe", "Moog", "Mopar", "Motorcraft", "NGK", "Pirelli", "Purolator", "Shell",
            "SKF", "Toyota Genuine Parts", "TRW", "Valvoline", "Wix");

    private final BrandRepository brandRepository;
    private final SparePartRepository sparePartRepository;

    public BrandService(BrandRepository brandRepository, SparePartRepository sparePartRepository) {
        this.brandRepository = brandRepository;
        this.sparePartRepository = sparePartRepository;
    }

    public List<Brand> findAll(boolean activeOnly) {
        return brandRepository.findAll().stream()
                .filter(b -> !activeOnly || b.isActive())
                .sorted(Comparator.comparing(Brand::getName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    public Brand create(String name) {
        String display = TextNormalizer.displayName(name);
        String key = TextNormalizer.key(display);
        if (key.isEmpty()) {
            throw new IllegalArgumentException("El nombre de la marca es obligatorio");
        }
        brandRepository.findByNormalizedKey(key).ifPresent(existing -> {
            throw new IllegalArgumentException("La marca ya existe en el catálogo como \"" + existing.getName() + "\"");
        });
        return brandRepository.save(new Brand(display, key));
    }

    /** Renombra o activa/desactiva una marca; el nuevo nombre se aplica a los repuestos que la usan. */
    public Brand update(String id, String name, Boolean active) {
        Brand brand = brandRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Marca no encontrada: " + id));
        if (name != null && !name.isBlank()) {
            String display = TextNormalizer.displayName(name);
            String key = TextNormalizer.key(display);
            brandRepository.findByNormalizedKey(key).ifPresent(conflict -> {
                if (!conflict.getId().equals(id)) {
                    throw new IllegalArgumentException("La marca ya existe en el catálogo como \"" + conflict.getName() + "\"");
                }
            });
            String previous = brand.getName();
            if (!previous.equals(display)) {
                List<SparePart> parts = sparePartRepository.findByBrand(previous);
                parts.forEach(part -> part.setBrand(display));
                sparePartRepository.saveAll(parts);
            }
            brand.setName(display);
            brand.setNormalizedKey(key);
        }
        if (active != null) {
            brand.setActive(active);
        }
        return brandRepository.save(brand);
    }

    public void delete(String id) {
        Brand brand = brandRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Marca no encontrada: " + id));
        long used = sparePartRepository.countByBrand(brand.getName());
        if (used > 0) {
            throw new IllegalArgumentException("La marca \"" + brand.getName() + "\" está asignada a " + used
                    + " repuesto(s); desactívela en lugar de eliminarla");
        }
        brandRepository.delete(brand);
    }

    /**
     * Devuelve el nombre canonico de la marca registrada que corresponde al texto
     * recibido (sin importar mayusculas, acentos o guiones).
     *
     * @throws IllegalArgumentException si la marca no existe o esta inactiva
     */
    public String resolve(String name) {
        String key = TextNormalizer.key(name);
        if (key.isEmpty()) {
            throw new IllegalArgumentException("Seleccione la marca del repuesto");
        }
        Brand brand = brandRepository.findByNormalizedKey(key)
                .orElseThrow(() -> new IllegalArgumentException("La marca \"" + TextNormalizer.displayName(name)
                        + "\" no está registrada en el catálogo de marcas"));
        if (!brand.isActive()) {
            throw new IllegalArgumentException("La marca \"" + brand.getName() + "\" está inactiva");
        }
        return brand.getName();
    }

    /** Carga las marcas de referencia si el catalogo esta vacio. */
    public void ensureDefaults() {
        if (brandRepository.count() > 0) {
            return;
        }
        brandRepository.saveAll(DEFAULT_BRANDS.stream()
                .map(name -> new Brand(name, TextNormalizer.key(name)))
                .toList());
    }
}
