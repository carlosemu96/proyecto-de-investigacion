package com.grupone.maintenance.service;

import com.grupone.maintenance.model.Brand;
import com.grupone.maintenance.model.SparePart;
import com.grupone.maintenance.repository.BrandRepository;
import com.grupone.maintenance.repository.SparePartRepository;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Estandarizacion del catalogo de marcas. */
class BrandServiceTest {

    private final BrandRepository brandRepository = mock(BrandRepository.class);
    private final SparePartRepository sparePartRepository = mock(SparePartRepository.class);
    private final BrandService service = new BrandService(brandRepository, sparePartRepository);

    @Test
    void normalizedKeyIgnoresCaseAccentsSpacesAndHyphens() {
        assertThat(TextNormalizer.key("Mann-Filter")).isEqualTo("mannfilter");
        assertThat(TextNormalizer.key("  MANN filter ")).isEqualTo("mannfilter");
        assertThat(TextNormalizer.key("Genérico")).isEqualTo("generico");
    }

    @Test
    void rejectsDuplicateBrandsWrittenDifferently() {
        Brand existing = new Brand("Bosch", "bosch");
        when(brandRepository.findByNormalizedKey("bosch")).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.create("  BOSCH "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("\"Bosch\"");
        verify(brandRepository, never()).save(any());
    }

    @Test
    void createsBrandWithCleanDisplayName() {
        when(brandRepository.findByNormalizedKey("febibilstein")).thenReturn(Optional.empty());
        when(brandRepository.save(any(Brand.class))).thenAnswer(inv -> inv.getArgument(0));

        Brand created = service.create("febi   bilstein");

        assertThat(created.getName()).isEqualTo("Febi Bilstein");
        assertThat(created.getNormalizedKey()).isEqualTo("febibilstein");
    }

    @Test
    void resolveReturnsCanonicalNameAndRejectsUnknownBrands() {
        when(brandRepository.findByNormalizedKey("ngk")).thenReturn(Optional.of(new Brand("NGK", "ngk")));
        when(brandRepository.findByNormalizedKey("acme")).thenReturn(Optional.empty());

        assertThat(service.resolve("ngk")).isEqualTo("NGK");
        assertThatThrownBy(() -> service.resolve("Acme"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no está registrada");
    }

    @Test
    void renamingABrandUpdatesThePartsThatUseIt() {
        Brand brand = new Brand("Mann", "mann");
        brand.setId("b1");
        SparePart part = new SparePart();
        part.setBrand("Mann");
        when(brandRepository.findById("b1")).thenReturn(Optional.of(brand));
        when(brandRepository.findByNormalizedKey("mannfilter")).thenReturn(Optional.empty());
        when(sparePartRepository.findByBrand("Mann")).thenReturn(List.of(part));
        when(brandRepository.save(any(Brand.class))).thenAnswer(inv -> inv.getArgument(0));

        Brand renamed = service.update("b1", "Mann-Filter", null);

        assertThat(renamed.getName()).isEqualTo("Mann-Filter");
        assertThat(part.getBrand()).isEqualTo("Mann-Filter");
        verify(sparePartRepository).saveAll(List.of(part));
    }
}
