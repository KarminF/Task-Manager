package com.taskflow.common;

import com.taskflow.execution.*;
import com.taskflow.handler.HandlerRegistry;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController
public class ApiController {
    private final HandlerRegistry handlers;
    private final ExecutionService executions;
    public ApiController(HandlerRegistry handlers, ExecutionService executions) {
        this.handlers = handlers; this.executions = executions;
    }
    @GetMapping("/api/v1/handlers") public List<String> handlers() { return handlers.names(); }
    @GetMapping("/api/v1/executions/{id}")
    public ExecutionResponse execution(@PathVariable UUID id) { return executions.get(id); }
}
