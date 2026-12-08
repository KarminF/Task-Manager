package com.taskflow.handler;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record HandlerDescriptor(String name, String description, List<ParameterSpec> parameters,
                                Map<String, Object> exampleParameters) {
    public static HandlerDescriptor of(JobHandler handler) {
        var parameters = List.copyOf(handler.getParameters());
        Map<String, Object> example = new LinkedHashMap<>();
        parameters.stream().filter(p -> p.example() != null).forEach(p -> example.put(p.name(), p.example()));
        return new HandlerDescriptor(handler.getName(), handler.getDescription(), parameters, example);
    }
}
