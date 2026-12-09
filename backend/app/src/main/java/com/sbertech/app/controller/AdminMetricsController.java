package com.sbertech.app.controller;

import com.sbertech.app.service.AdminMetricsService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/rest-api/admin/metrics")
@RequiredArgsConstructor
public class AdminMetricsController {
    private final AdminMetricsService metrics;

    @GetMapping
    public List<String> getMetricNames() {
        return metrics.getMetricNames();
    }

    @GetMapping("/http")
    public AdminMetricsService.HttpMetrics getHttpMetrics(@RequestParam(defaultValue = "60") int minutes) {
        return metrics.getHttpMetrics(minutes);
    }

    @GetMapping("/series")
    public AdminMetricsService.MetricSeries getMetricSeries(@RequestParam String name,
                                                            @RequestParam(defaultValue = "60") int minutes) {
        return metrics.getMetricSeries(name, minutes);
    }
}
