package com.grupone.maintenance.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.grupone.maintenance.dto.ChatMessage;
import com.grupone.maintenance.dto.ChatRequest;
import com.grupone.maintenance.dto.ChatResponse;
import com.grupone.maintenance.dto.KpiResponse;
import com.grupone.maintenance.dto.VehicleRiskResponse;
import com.grupone.maintenance.exception.ExternalServiceException;
import com.grupone.maintenance.model.Alert;
import com.grupone.maintenance.model.Prediction;
import com.grupone.maintenance.model.SparePart;
import com.grupone.maintenance.model.Vehicle;
import com.grupone.maintenance.repository.SparePartRepository;
import com.grupone.maintenance.repository.VehicleRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Asistente de IA del panel (ChatGPT). Envia a la API de OpenAI la conversacion
 * del usuario junto con un resumen de los datos actuales de la flota, para que
 * las respuestas se basen en la informacion real del taller.
 */
@Service
public class AiAssistantService {

    private static final Logger log = LoggerFactory.getLogger(AiAssistantService.class);
    private static final ParameterizedTypeReference<Map<String, Object>> MAP = new ParameterizedTypeReference<>() {
    };

    private static final String SYSTEM_PROMPT = """
            Eres el asistente de mantenimiento del Panel de Control Inteligente de Grupo NE Automotriz \
            (Valencia, Venezuela). Ayudas al gerente de servicios, supervisores y mecánicos del taller.
            Reglas:
            - Responde siempre en español, de forma clara y breve; usa listas cuando ayuden.
            - Basa tus respuestas en los DATOS DEL SISTEMA que se incluyen abajo. Si un dato no está, dilo; no inventes cifras.
            - Los índices de riesgo van de 0 a 1 (bajo < umbral medio, alto >= umbral alto). MTBF y MTTR están en días.
            - Puedes explicar indicadores, priorizar vehículos, sugerir mantenimientos y repuestos a reponer, \
            y orientar sobre buenas prácticas de mantenimiento preventivo, predictivo y correctivo.
            - Tus respuestas son recomendaciones: la decisión final la toma el personal técnico. \
            Ante síntomas de riesgo para la seguridad (frenos, dirección), recomienda inspección inmediata.
            """;

    private final PredictionService predictionService;
    private final KpiService kpiService;
    private final AlertEngineService alertEngineService;
    private final SparePartRepository sparePartRepository;
    private final VehicleRepository vehicleRepository;
    private final PredictionSettingsService settingsService;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final RestClient restClient;
    private final String apiKey;
    private final String model;
    private final String baseUrl;

    public AiAssistantService(PredictionService predictionService,
                              KpiService kpiService,
                              AlertEngineService alertEngineService,
                              SparePartRepository sparePartRepository,
                              VehicleRepository vehicleRepository,
                              PredictionSettingsService settingsService,
                              ObjectMapper objectMapper,
                              Clock clock,
                              RestClient.Builder builder,
                              @Value("${app.ai.openai.api-key:}") String apiKey,
                              @Value("${app.ai.openai.model:gpt-4o-mini}") String model,
                              @Value("${app.ai.openai.base-url:https://api.openai.com/v1}") String baseUrl,
                              @Value("${app.ai.openai.timeout-seconds:60}") int timeoutSeconds) {
        this.predictionService = predictionService;
        this.kpiService = kpiService;
        this.alertEngineService = alertEngineService;
        this.sparePartRepository = sparePartRepository;
        this.vehicleRepository = vehicleRepository;
        this.settingsService = settingsService;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.apiKey = apiKey;
        this.model = model;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(10_000);
        factory.setReadTimeout(timeoutSeconds * 1000);
        this.restClient = builder.requestFactory(factory).build();
    }

    public boolean isConfigured() {
        return apiKey != null && !apiKey.isBlank();
    }

    public String model() {
        return model;
    }

    public ChatResponse chat(ChatRequest request) {
        if (!isConfigured()) {
            return new ChatResponse("""
                    El asistente de IA todavía no está configurado. Para activarlo, el administrador debe definir \
                    la variable de entorno OPENAI_API_KEY con una clave de la API de OpenAI y reiniciar el servicio \
                    grupone-api (ver README, sección "Asistente de IA").""", model, false);
        }

        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", SYSTEM_PROMPT + "\nDATOS DEL SISTEMA (JSON):\n" + fleetContext()));
        List<ChatMessage> history = request.messages();
        int start = Math.max(0, history.size() - 12);
        for (ChatMessage message : history.subList(start, history.size())) {
            messages.add(Map.of("role", message.role(), "content", message.content()));
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("messages", messages);
        body.put("temperature", 0.3);

        try {
            Map<String, Object> response = restClient.post()
                    .uri(baseUrl + "/chat/completions")
                    .headers(h -> h.setBearerAuth(apiKey))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(MAP);
            return new ChatResponse(extractReply(response), model, true);
        } catch (RestClientResponseException ex) {
            log.warn("OpenAI respondio {}: {}", ex.getStatusCode().value(), ex.getResponseBodyAsString());
            String reason = switch (ex.getStatusCode().value()) {
                case 401 -> "la clave de API no es válida";
                case 429 -> "se alcanzó el límite de uso o no hay saldo en la cuenta de OpenAI";
                default -> "error " + ex.getStatusCode().value();
            };
            throw new ExternalServiceException("El servicio de IA no respondió: " + reason);
        } catch (RestClientException ex) {
            throw new ExternalServiceException("No fue posible conectar con el servicio de IA", ex);
        }
    }

    @SuppressWarnings("unchecked")
    static String extractReply(Map<String, Object> response) {
        if (response == null) {
            throw new ExternalServiceException("Respuesta vacía del servicio de IA");
        }
        Object choices = response.get("choices");
        if (choices instanceof List<?> list && !list.isEmpty() && list.get(0) instanceof Map<?, ?> choice) {
            Object message = choice.get("message");
            if (message instanceof Map<?, ?> msg && msg.get("content") != null) {
                return msg.get("content").toString().trim();
            }
        }
        throw new ExternalServiceException("Respuesta inesperada del servicio de IA");
    }

    /** Resumen compacto de la flota que se envia como contexto al modelo. */
    String fleetContext() {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("fecha", LocalDate.now(clock).toString());
        try {
            KpiResponse kpis = kpiService.compute(null, null);
            Map<String, Object> indicadores = new LinkedHashMap<>();
            indicadores.put("periodo", kpis.from() + " a " + kpis.to());
            indicadores.put("vehiculos", kpis.vehicles());
            indicadores.put("disponibilidadFlotaPct", kpis.fleetAvailability());
            indicadores.put("mtbfDias", kpis.mtbfDays());
            indicadores.put("mttrDias", kpis.mttrDays());
            indicadores.put("mantenimientoPlanificadoPct", kpis.plannedPercentage());
            indicadores.put("fallasPorVehiculoMes", kpis.failureFrequency());
            indicadores.put("costoTotal", kpis.totalCost());
            indicadores.put("mantenimientosPorMes", kpis.monthly());
            context.put("indicadores", indicadores);
            context.put("indicadoresPorVehiculo", kpis.vehicleKpis());

            var settings = settingsService.get();
            context.put("umbralesRiesgo", Map.of("medio", settings.getMediumThreshold(), "alto", settings.getHighThreshold()));

            List<VehicleRiskResponse> risks = predictionService.vehicleRisks();
            context.put("riesgoPorVehiculo", risks.stream().limit(25).toList());

            List<Map<String, Object>> proximos = new ArrayList<>();
            for (Prediction p : predictionService.findAll(null, null).stream()
                    .sorted((a, b) -> Long.compare(a.getDaysRemaining(), b.getDaysRemaining()))
                    .limit(20)
                    .toList()) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("patente", p.getPlate());
                item.put("componente", p.getComponent());
                item.put("fechaEstimada", String.valueOf(p.getEstimatedDate()));
                item.put("diasRestantes", p.getDaysRemaining());
                item.put("kmRestantes", p.getKmRemaining());
                item.put("indiceRiesgo", p.getRiskIndex());
                proximos.add(item);
            }
            context.put("proximosMantenimientos", proximos);

            List<Map<String, Object>> alertas = new ArrayList<>();
            for (Alert a : alertEngineService.openAlerts().stream().limit(15).toList()) {
                alertas.add(Map.of("severidad", String.valueOf(a.getSeverity()), "titulo", String.valueOf(a.getTitle()),
                        "mensaje", String.valueOf(a.getMessage())));
            }
            context.put("alertasAbiertas", alertas);

            List<Map<String, Object>> stockBajo = new ArrayList<>();
            for (SparePart part : sparePartRepository.findAll()) {
                if (part.getStock() != null && part.getMinStock() != null && part.getStock() <= part.getMinStock()) {
                    stockBajo.add(Map.of("sku", part.getSku(), "nombre", part.getName(),
                            "stock", part.getStock(), "minimo", part.getMinStock()));
                }
            }
            context.put("repuestosStockBajo", stockBajo);

            List<Map<String, Object>> flota = new ArrayList<>();
            for (Vehicle v : vehicleRepository.findAll().stream().limit(50).toList()) {
                flota.add(Map.of("patente", String.valueOf(v.getPlate()), "vehiculo", v.getBrand() + " " + v.getModel(),
                        "anio", String.valueOf(v.getYear()), "km", String.valueOf(v.getCurrentMileage()),
                        "estado", String.valueOf(v.getStatus())));
            }
            context.put("flota", flota);
        } catch (RuntimeException ex) {
            log.warn("Contexto parcial para la IA: {}", ex.getMessage());
            context.put("aviso", "Algunos datos no estaban disponibles");
        }
        try {
            return objectMapper.writeValueAsString(context);
        } catch (JsonProcessingException ex) {
            return "{}";
        }
    }
}
