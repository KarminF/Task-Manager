package com.taskflow.handler;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

/** Describes one handler parameter so API clients, including LLM tools, can build valid jobs. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ParameterSpec(String name, String type, boolean required, String description,
                            Long minimum, Long maximum, List<String> allowedValues, Object example) {
    public static ParameterSpec string(String name, String description, Object example) {
        return new ParameterSpec(name, "string", true, description, null, null, null, example);
    }
    public static ParameterSpec integer(String name, String description, long minimum, long maximum, Object example) {
        return new ParameterSpec(name, "integer", true, description, minimum, maximum, null, example);
    }
    public static ParameterSpec bool(String name, String description, Object example) {
        return new ParameterSpec(name, "boolean", true, description, null, null, null, example);
    }
    public static ParameterSpec oneOf(String name, String description, List<String> allowedValues) {
        return new ParameterSpec(name, "string", true, description, null, null, List.copyOf(allowedValues),
                allowedValues.isEmpty() ? null : allowedValues.getFirst());
    }
}
