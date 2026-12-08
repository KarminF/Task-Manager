package com.taskflow.handler;

import org.springframework.stereotype.Component;
import java.util.*;

@Component
public class HandlerRegistry {
    private final Map<String, JobHandler> handlers;
    public HandlerRegistry(List<JobHandler> discovered) {
        Map<String, JobHandler> registry = new TreeMap<>();
        for (JobHandler handler : discovered) {
            String name = handler.getName();
            if (name == null || name.isBlank() || name.length() > 100) {
                throw new IllegalStateException("Handler names must contain 1 to 100 characters");
            }
            if (registry.putIfAbsent(name, handler) != null) {
                throw new IllegalStateException("Duplicate handler name: " + name);
            }
        }
        handlers = Collections.unmodifiableMap(registry);
    }
    public JobHandler resolve(String name) {
        JobHandler handler = handlers.get(name);
        if (handler == null) throw new IllegalArgumentException("Unknown handler: " + name);
        return handler;
    }
    public List<String> names() { return List.copyOf(handlers.keySet()); }
    public List<HandlerDescriptor> describe() {
        return handlers.values().stream().map(HandlerDescriptor::of).toList();
    }
}
