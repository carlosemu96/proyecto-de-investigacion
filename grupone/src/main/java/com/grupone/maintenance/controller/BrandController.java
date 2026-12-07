package com.grupone.maintenance.controller;

import com.grupone.maintenance.model.Brand;
import com.grupone.maintenance.service.BrandService;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Catalogo estandarizado de marcas de repuestos. */
@RestController
@RequestMapping("/api/v1/brands")
@Validated
public class BrandController {

    /** Cuerpo para crear o editar una marca. */
    public record BrandRequest(@Size(max = 60) String name, Boolean active) {
    }

    private final BrandService brandService;

    public BrandController(BrandService brandService) {
        this.brandService = brandService;
    }

    @GetMapping
    public List<Brand> getAll(@RequestParam(defaultValue = "false") boolean activeOnly) {
        return brandService.findAll(activeOnly);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Brand create(@RequestBody BrandRequest request) {
        return brandService.create(request.name());
    }

    @PutMapping("/{id}")
    public Brand update(@PathVariable String id, @RequestBody BrandRequest request) {
        return brandService.update(id, request.name(), request.active());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        brandService.delete(id);
    }
}
