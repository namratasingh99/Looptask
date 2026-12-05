package com.looptask.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Lightweight health-check endpoint for verifying application and MySQL connectivity.
 */
@RestController
@RequestMapping("/api/v1/health")
public class HealthController {

    private static final Logger log = LoggerFactory.getLogger(HealthController.class);

    private final JdbcTemplate jdbcTemplate;

    public HealthController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<HealthStatus>> checkHealth() {
        try {
            Integer result = jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            boolean dbUp = Integer.valueOf(1).equals(result);
            if (!dbUp) {
                return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                        .body(new ApiResponse<>(false, "Database check failed.",
                                new HealthStatus("looptask", "DEGRADED", "DOWN"), null, java.time.Instant.now()));
            }
            return ResponseEntity.ok(
                    ApiResponse.ok("Service is healthy.", new HealthStatus("looptask", "UP", "UP"))
            );
        } catch (DataAccessException ex) {
            log.error("MySQL health check failed", ex);
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(new ApiResponse<>(false, "Database is unreachable.",
                            new HealthStatus("looptask", "DEGRADED", "DOWN"), null, java.time.Instant.now()));
        }
    }

    public record HealthStatus(String service, String status, String database) {
    }
}

