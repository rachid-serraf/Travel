package com.travel.auth.controller;

import com.travel.auth.service.JwtService;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class JwksController {

    private final JwtService jwtService;

    public JwksController(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @GetMapping({"/.well-known/jwks.json", "/api/auth/.well-known/jwks.json"})
    public Map<String, Object> jwks() {
        return jwtService.jwks();
    }
}
