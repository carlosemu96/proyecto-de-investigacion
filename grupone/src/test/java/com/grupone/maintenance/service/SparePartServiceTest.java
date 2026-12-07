package com.grupone.maintenance.service;

import com.grupone.maintenance.model.SparePart;
import com.grupone.maintenance.repository.SparePartRepository;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SparePartServiceTest {

    private final SparePartRepository sparePartRepository = mock(SparePartRepository.class);
    private final BrandService brandService = mock(BrandService.class);
    private final SparePartService sparePartService = new SparePartService(sparePartRepository, brandService,
            mock(StockMovementService.class));

    @Test
    void findAllNormalizesCategoriesBeforeFiltering() {
        List<SparePart> expected = List.of(part("FILTERS"), part("BRAKES"));
        when(sparePartRepository.findByCategoryIn(List.of("FILTERS", "BRAKES"))).thenReturn(expected);

        List<SparePart> result = sparePartService.findAll(List.of(" FILTERS ", "", "BRAKES", "FILTERS"));

        assertThat(result).isEqualTo(expected);
        verify(sparePartRepository).findByCategoryIn(List.of("FILTERS", "BRAKES"));
    }

    @Test
    void findAllUsesUnfilteredQueryWhenCategoriesAreEmptyAfterNormalization() {
        List<SparePart> expected = List.of(part("ENGINE"));
        when(sparePartRepository.findAll()).thenReturn(expected);

        List<SparePart> result = sparePartService.findAll(List.of(" ", ""));

        assertThat(result).isEqualTo(expected);
        verify(sparePartRepository).findAll();
    }

    @Test
    void findCategoriesReturnsDistinctNonBlankCategoriesSortedAlphabetically() {
        when(sparePartRepository.findAll()).thenReturn(List.of(
                part(" FILTERS "),
                part("BRAKES"),
                part(""),
                part(null),
                part("FILTERS"),
                part("ENGINE")
        ));

        List<String> result = sparePartService.findCategories();

        assertThat(result).containsExactly("BRAKES", "ENGINE", "FILTERS");
    }

    @Test
    void standardizeConvertsCategoryAliasesAndUsesCanonicalBrand() {
        when(brandService.resolve("MANN filter")).thenReturn("Mann-Filter");
        SparePart part = new SparePart();
        part.setSku(" flt-010 ");
        part.setName("  Filtro   de aceite ");
        part.setCategory("filtros");
        part.setBrand("MANN filter");

        sparePartService.standardize(part);

        assertThat(part.getSku()).isEqualTo("FLT-010");
        assertThat(part.getName()).isEqualTo("Filtro de aceite");
        assertThat(part.getCategory()).isEqualTo("FILTERS");
        assertThat(part.getBrand()).isEqualTo("Mann-Filter");
    }

    @Test
    void standardizeRejectsCategoriesOutsideTheCatalog() {
        SparePart part = new SparePart();
        part.setSku("X-1");
        part.setName("Pieza");
        part.setCategory("Cosas raras");

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> sparePartService.standardize(part))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Categoría no válida");
    }

    @Test
    void findAllFiltersByBrandIgnoringCaseAndAccents() {
        SparePart bosch = part("FILTERS");
        bosch.setBrand("Bosch");
        SparePart wix = part("FILTERS");
        wix.setBrand("Wix");
        when(sparePartRepository.findAll()).thenReturn(List.of(bosch, wix));

        assertThat(sparePartService.findAll(List.of(), " BOSCH ")).containsExactly(bosch);
    }

    private SparePart part(String category) {
        SparePart part = new SparePart();
        part.setCategory(category);
        return part;
    }
}
