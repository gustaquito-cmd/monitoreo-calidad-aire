package com.monitoreo.aire.health;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DataAccessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class HealthController {

    private static final Logger log = LoggerFactory.getLogger(HealthController.class);
    private final JdbcTemplate jdbc;

    public HealthController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health() {
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("app", "monitoreo-aire");
        res.put("status", "UP");
        try {
            String postgis = jdbc.queryForObject("SELECT PostGIS_Version()", String.class);
            res.put("database", "UP");
            res.put("postgis", postgis);
            return ResponseEntity.ok(res);
        } catch (DataAccessException e) {
            log.error("No se pudo consultar la base de datos", e);
            res.put("status", "DOWN");
            res.put("database", "DOWN");
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(res);
        }
    }
}
