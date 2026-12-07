package com.grupone.maintenance.controller;

import com.grupone.maintenance.model.MaintenanceType;
import com.grupone.maintenance.service.ReportService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.Locale;

@RestController
@RequestMapping("/api/v1/reports")
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    /**
     * Descarga un reporte. type: maintenance | kpis | parts; format: pdf | xlsx.
     * Ejemplo: /api/v1/reports/maintenance?format=pdf&from=2026-01-01&to=2026-06-30
     */
    @GetMapping("/{type}")
    public ResponseEntity<byte[]> download(@PathVariable String type,
                                           @RequestParam(defaultValue = "pdf") String format,
                                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                           @RequestParam(required = false) String vehicleId,
                                           @RequestParam(required = false) MaintenanceType maintenanceType,
                                           @RequestParam(required = false) String sparePartId,
                                           @RequestParam(required = false) String category) {
        ReportService.ReportType reportType = parse(ReportService.ReportType.class, type.replace("-", "_"));
        ReportService.ReportFormat reportFormat = parse(ReportService.ReportFormat.class, format);
        byte[] content = reportService.generate(reportType, reportFormat,
                new ReportService.ReportFilters(from, to, vehicleId, maintenanceType, sparePartId, category));

        String extension = reportFormat == ReportService.ReportFormat.PDF ? "pdf" : "xlsx";
        MediaType mediaType = reportFormat == ReportService.ReportFormat.PDF
                ? MediaType.APPLICATION_PDF
                : MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        String filename = "reporte-" + type.toLowerCase(Locale.ROOT) + "-" + LocalDate.now() + "." + extension;
        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(filename).build().toString())
                .body(content);
    }

    private static <E extends Enum<E>> E parse(Class<E> type, String value) {
        try {
            return Enum.valueOf(type, value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Valor no válido: " + value);
        }
    }
}
