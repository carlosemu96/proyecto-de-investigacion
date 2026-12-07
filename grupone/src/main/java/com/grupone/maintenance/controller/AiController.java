package com.grupone.maintenance.controller;

import com.grupone.maintenance.dto.ChatRequest;
import com.grupone.maintenance.dto.ChatResponse;
import com.grupone.maintenance.service.AiAssistantService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** Asistente de IA (ChatGPT) con contexto de los datos de la flota. */
@RestController
@RequestMapping("/api/v1/ai")
public class AiController {

    private final AiAssistantService aiAssistantService;

    public AiController(AiAssistantService aiAssistantService) {
        this.aiAssistantService = aiAssistantService;
    }

    @GetMapping("/status")
    public Map<String, Object> status() {
        return Map.of("configured", aiAssistantService.isConfigured(), "model", aiAssistantService.model());
    }

    @PostMapping("/chat")
    public ChatResponse chat(@Valid @RequestBody ChatRequest request) {
        return aiAssistantService.chat(request);
    }
}
