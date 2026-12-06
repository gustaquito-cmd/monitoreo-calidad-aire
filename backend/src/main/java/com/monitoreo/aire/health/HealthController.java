package com.monitoreo.aire.health;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class HealthController {

    private final JdbcTemplate jdbc;

    public HealthController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("app", "monitoreo-aire");
        res.put("status", "UP");
        try {
            String postgis = jdbc.queryForObject("SELECT PostGIS_Version()", String.class);
            res.put("database", "UP");
            res.put("postgis", postgis);
        } catch (Exception e) {
            res.put("database", "DOWN");
            res.put("error", e.getMessage());
        }
        return res;
    }
}
