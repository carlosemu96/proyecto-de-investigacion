package com.grupone.maintenance.controller;

import com.grupone.maintenance.dto.KardexResponse;
import com.grupone.maintenance.dto.StockMovementRequest;
import com.grupone.maintenance.model.MovementType;
import com.grupone.maintenance.model.SparePart;
import com.grupone.maintenance.model.StockMovement;
import com.grupone.maintenance.service.SparePartService;
import com.grupone.maintenance.service.StockMovementService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/spare-parts")
public class SparePartController {

    private final SparePartService sparePartService;
    private final StockMovementService stockMovementService;

    public SparePartController(SparePartService sparePartService, StockMovementService stockMovementService) {
        this.sparePartService = sparePartService;
        this.stockMovementService = stockMovementService;
    }

    @GetMapping
    public List<SparePart> getAll(@RequestParam(required = false) List<String> categories,
                                  @RequestParam(required = false) String brand) {
        return sparePartService.findAll(categories, brand);
    }

    /** Catalogo estandarizado de categorias: [{ code, label }]. */
    @GetMapping("/category-catalog")
    public List<Map<String, String>> getCategoryCatalog() {
        return sparePartService.categoryCatalog();
    }

    /** Marcas asignadas a algun repuesto (para el filtro del inventario). */
    @GetMapping("/brands")
    public List<String> getUsedBrands() {
        return sparePartService.findUsedBrands();
    }

    @GetMapping("/low-stock")
    public List<SparePart> getLowStock() {
        return sparePartService.findLowStock();
    }

    @GetMapping("/categories")
    public List<String> getCategories() {
        return sparePartService.findCategories();
    }

    @GetMapping("/{id}")
    public SparePart getById(@PathVariable String id) {
        return sparePartService.findById(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SparePart create(@Valid @RequestBody SparePart sparePart, @AuthenticationPrincipal Jwt jwt) {
        return sparePartService.create(sparePart, CurrentUser.username(jwt));
    }

    @PutMapping("/{id}")
    public SparePart update(@PathVariable String id, @Valid @RequestBody SparePart sparePart,
                            @AuthenticationPrincipal Jwt jwt) {
        return sparePartService.update(id, sparePart, CurrentUser.username(jwt));
    }

    @PatchMapping("/{id}/stock")
    public SparePart adjustStock(@PathVariable String id, @RequestParam Integer delta,
                                 @AuthenticationPrincipal Jwt jwt) {
        return sparePartService.adjustStock(id, delta, CurrentUser.username(jwt));
    }

    /** Kardex valorizado (promedio ponderado) del repuesto en el periodo. */
    @GetMapping("/{id}/kardex")
    public KardexResponse getKardex(@PathVariable String id,
                                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return stockMovementService.kardex(id, from, to);
    }

    /** Registra una compra, devolucion o ajuste manual en el kardex. */
    @PostMapping("/{id}/movements")
    @ResponseStatus(HttpStatus.CREATED)
    public StockMovement registerMovement(@PathVariable String id, @Valid @RequestBody StockMovementRequest request,
                                          @AuthenticationPrincipal Jwt jwt) {
        if (request.type() == MovementType.INITIAL || request.type() == MovementType.ORDER_CONSUMPTION
                || request.type() == MovementType.ORDER_RETURN) {
            throw new IllegalArgumentException("Ese tipo de movimiento lo genera el sistema automáticamente");
        }
        return stockMovementService.register(id, new StockMovementService.Movement(request.type(), request.quantity(),
                request.unitCost(), request.date(), request.reference(), null, request.supplier(), request.notes(),
                CurrentUser.username(jwt)));
    }

    /** Tipos de movimiento con su etiqueta y sentido (entrada/salida). */
    @GetMapping("/movement-types")
    public List<java.util.Map<String, Object>> getMovementTypes() {
        return Arrays.stream(MovementType.values())
                .map(t -> java.util.Map.<String, Object>of("code", t.name(), "label", t.getLabel(),
                        "inbound", t.isInbound(),
                        "manual", t != MovementType.INITIAL && t != MovementType.ORDER_CONSUMPTION
                                && t != MovementType.ORDER_RETURN))
                .toList();
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        sparePartService.delete(id);
    }
}
