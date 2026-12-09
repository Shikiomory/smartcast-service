package com.sbertech.app.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class AdminMetricsServiceTest {
    private static final String BASE = "http://localhost:9090";
    private final AdminMetricsService service = new AdminMetricsService(BASE);
    private final MockRestServiceServer server =
            MockRestServiceServer.bindTo((RestTemplate) ReflectionTestUtils.getField(service, "rest")).build();

    @AfterEach
    void verifyRequests() {
        server.verify();
    }

    @Test
    void discoversOnlyMetricsFromBackendJob() {
        server.expect(request -> {
            assertThat(request.getURI().getPath()).isEqualTo("/api/v1/label/__name__/values");
            assertThat(request.getURI().getQuery()).isEqualTo("match[]={job=\"smartcast-backend\"}");
        }).andRespond(withSuccess("""
                {"status":"success","data":["jvm_memory_used_bytes","up"]}
                """, MediaType.APPLICATION_JSON));

        assertThat(service.getMetricNames()).containsExactly("jvm_memory_used_bytes", "up");
    }

    @Test
    void estimatesRequestsFromStatusCountersInGivenWindow() {
        server.expect(request -> {
            assertThat(request.getURI().getPath()).isEqualTo("/api/v1/query");
            assertThat(request.getURI().getQuery()).contains("increase(http_server_requests_seconds_count{"
                    + "job=\"smartcast-backend\",uri!=\"/actuator/prometheus\"}[15m])");
        }).andRespond(withSuccess("""
                {"status":"success","data":{"resultType":"vector","result":[
                    {"metric":{"status":"200"},"value":[123,"12.5"]},
                    {"metric":{"status":"503"},"value":[123,"1.25"]}
                ]}}
                """, MediaType.APPLICATION_JSON));

        assertThat(service.getHttpMetrics(15)).isEqualTo(new AdminMetricsService.HttpMetrics(15, 13.75,
                Map.of("200", 12.5, "503", 1.25)));
    }

    @Test
    void returnsLabelsAndSamplesForAnIndividualMetric() {
        server.expect(request -> {
            assertThat(request.getURI().getPath()).isEqualTo("/api/v1/query_range");
            assertThat(request.getURI().getQuery()).contains("query={__name__=\"jvm_memory_used_bytes\",job=\"smartcast-backend\"}",
                    "step=30", "limit=101");
        }).andRespond(withSuccess("""
                {"status":"success","data":{"resultType":"matrix","result":[
                    {"metric":{"area":"heap"},"values":[[123,"128"],[153,"256"]]}
                ]}}
                """, MediaType.APPLICATION_JSON));

        var result = service.getMetricSeries("jvm_memory_used_bytes", 60);
        assertThat(result.truncated()).isFalse();
        assertThat(result.series()).hasSize(1);
        assertThat(result.series().get(0).path("values").path(1).path(1).asString()).isEqualTo("256");
    }

    @Test
    void rejectsInvalidMetricNamesAndTimeWindows() {
        assertThatExceptionOfType(ResponseStatusException.class)
                .isThrownBy(() -> service.getMetricSeries("sum(up)", 60))
                .satisfies(error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        assertThatExceptionOfType(ResponseStatusException.class)
                .isThrownBy(() -> service.getHttpMetrics(1441))
                .satisfies(error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void unavailablePrometheusReturnsServiceUnavailable() {
        server.expect(request -> assertThat(request.getURI().getPath()).isEqualTo("/api/v1/query"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        assertThatExceptionOfType(ResponseStatusException.class)
                .isThrownBy(() -> service.getHttpMetrics(60))
                .satisfies(error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    }
}
