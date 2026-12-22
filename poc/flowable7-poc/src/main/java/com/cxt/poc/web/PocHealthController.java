package com.cxt.poc.web;

import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PocHealthController {

    @GetMapping("/poc/health")
    public Map<String, Object> health() {
        return Map.of(
                "status", "UP",
                "runtime", System.getProperty("java.version"),
                "servletApi", jakarta.servlet.Servlet.class.getName()
        );
    }
}