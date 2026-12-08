package com.taskflow.common;

import com.taskflow.execution.*;
import com.taskflow.handler.HandlerDescriptor;
import com.taskflow.handler.HandlerRegistry;
import com.taskflow.scheduling.StartupRecovery;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController
public class ApiController {
    private final HandlerRegistry handlers;
    private final ExecutionService executions;
    private final StartupRecovery recovery;
    public ApiController(HandlerRegistry handlers, ExecutionService executions, StartupRecovery recovery) {
        this.handlers = handlers; this.executions = executions; this.recovery = recovery;
    }
    @GetMapping("/health")
    public ResponseEntity<Map<String, String>> health() {
        return ResponseEntity.status(recovery.isReady() ? 200 : 503)
                .body(Map.of("status", recovery.isReady() ? "UP" : "STARTING"));
    }
    @GetMapping("/api/v1/handlers") public List<String> handlers() { return handlers.names(); }
    @GetMapping("/api/v1/handlers/details") public List<HandlerDescriptor> handlerDetails() { return handlers.describe(); }
    @GetMapping("/api/v1/executions/{id}")
    public ExecutionResponse execution(@PathVariable UUID id) { return executions.get(id); }
}
