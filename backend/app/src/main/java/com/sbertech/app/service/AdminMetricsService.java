package com.sbertech.app.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

@Service
public class AdminMetricsService {
    private static final String BACKEND = "job=\"smartcast-backend\"";
    private static final Pattern METRIC_NAME = Pattern.compile("[a-zA-Z_:][a-zA-Z0-9_:]{0,199}");
    private static final int MAX_SERIES = 100;

    private final String prometheusUrl;
    private final RestTemplate rest;

    public AdminMetricsService(@Value("${monitoring.prometheus-url}") String prometheusUrl) {
        this.prometheusUrl = prometheusUrl;
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(5));
        rest = new RestTemplate(factory);
    }

    public List<String> getMetricNames() {
        var uri = endpoint("label", "__name__", "values").queryParam("match[]", "{selector}");
        JsonNode data = fetch(uri, Map.of("selector", "{" + BACKEND + "}"));
        List<String> names = new ArrayList<>();
        for (JsonNode name : array(data)) {
            names.add(name.asString());
        }
        return names;
    }

    public HttpMetrics getHttpMetrics(int minutes) {
        validateMinutes(minutes);
        String expression = "sum by (status) (increase(http_server_requests_seconds_count{"
                + BACKEND + ",uri!=\"/actuator/prometheus\"}[" + minutes + "m]))";
        var uri = endpoint("query").queryParam("query", "{expression}").queryParam("timeout", "4s");
        JsonNode data = fetch(uri, Map.of("expression", expression));
        Map<String, Double> byStatus = new LinkedHashMap<>();
        for (JsonNode series : array(data.path("result"))) {
            String status = series.path("metric").path("status").asString();
            double count = series.path("value").path(1).asDouble(Double.NaN);
            if (Double.isFinite(count)) {
                byStatus.put(status, count);
            }
        }
        Double total = byStatus.isEmpty() ? null : byStatus.values().stream().mapToDouble(Double::doubleValue).sum();
        return new HttpMetrics(minutes, total, byStatus);
    }

    public MetricSeries getMetricSeries(String name, int minutes) {
        validateMinutes(minutes);
        if (!METRIC_NAME.matcher(name).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Некорректное имя метрики");
        }
        long end = Instant.now().getEpochSecond();
        long rangeSeconds = Duration.ofMinutes(minutes).toSeconds();
        var uri = endpoint("query_range")
                .queryParam("query", "{selector}")
                .queryParam("start", end - rangeSeconds)
                .queryParam("end", end)
                .queryParam("step", Math.max(15, rangeSeconds / 120))
                .queryParam("timeout", "4s")
                .queryParam("limit", MAX_SERIES + 1);
        JsonNode data = fetch(uri, Map.of("selector", "{__name__=\"" + name + "\"," + BACKEND + "}"));
        List<JsonNode> series = new ArrayList<>();
        for (JsonNode item : array(data.path("result"))) {
            series.add(item);
        }
        boolean truncated = series.size() > MAX_SERIES;
        return new MetricSeries(name, truncated, List.copyOf(series.subList(0, Math.min(series.size(), MAX_SERIES))));
    }

    private UriComponentsBuilder endpoint(String... path) {
        return UriComponentsBuilder.fromUriString(prometheusUrl).pathSegment("api", "v1").pathSegment(path);
    }

    private JsonNode fetch(UriComponentsBuilder endpoint, Map<String, String> parameters) {
        JsonNode response;
        try {
            response = rest.getForObject(endpoint.encode().buildAndExpand(parameters).toUri(), JsonNode.class);
        } catch (RestClientException error) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Prometheus недоступен");
        }
        if (response == null || !"success".equals(response.path("status").asString()) || !response.has("data")) {
            throw invalidResponse();
        }
        return response.get("data");
    }

    private JsonNode array(JsonNode result) {
        if (!result.isArray()) {
            throw invalidResponse();
        }
        return result;
    }

    private ResponseStatusException invalidResponse() {
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Некорректный ответ Prometheus");
    }

    private void validateMinutes(int minutes) {
        if (minutes < 1 || minutes > 1440) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "minutes должен быть от 1 до 1440");
        }
    }

    public record HttpMetrics(int minutes, Double estimatedRequests, Map<String, Double> requestsByStatus) {}

    public record MetricSeries(String name, boolean truncated, List<JsonNode> series) {}
}
