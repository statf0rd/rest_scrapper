package org.example.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;

/**
 * Модель одной записи API (имя сервиса, timestamp, полный JSON‐ответ).
 */
public class ApiResponseRecord {
    @JsonProperty("serviceName")
    private final String serviceName;

    @JsonProperty("timestamp")
    private final String timestamp;

    @JsonProperty("response")
    private final JsonNode response;

    public ApiResponseRecord(String serviceName, String timestamp, JsonNode response) {
        this.serviceName = serviceName;
        this.timestamp = timestamp;
        this.response = response;
    }

    public String getServiceName() {
        return serviceName;
    }

    public String getTimestamp() {
        return timestamp;
    }

    public JsonNode getResponse() {
        return response;
    }
}