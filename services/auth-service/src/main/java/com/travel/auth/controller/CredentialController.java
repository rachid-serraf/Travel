package com.travel.auth.controller;

import com.travel.auth.dto.CreateCredentialRequest;
import com.travel.auth.dto.CredentialResponse;
import com.travel.auth.dto.UpdateCredentialRequest;
import com.travel.auth.service.AuthService;
import jakarta.validation.Valid;
import java.util.UUID;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/internal/credentials")
public class CredentialController {

    private final AuthService authService;

    public CredentialController(AuthService authService) {
        this.authService = authService;
    }

    @GetMapping
    public List<CredentialResponse> findAll() {
        return authService.findAllCredentials();
    }

    @PostMapping
    public ResponseEntity<CredentialResponse> create(@Valid @RequestBody CreateCredentialRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(authService.createCredentials(request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> disable(@PathVariable UUID id) {
        authService.disableCredentials(id);
        return ResponseEntity.noContent().build();
    }

    @org.springframework.web.bind.annotation.PutMapping("/{id}")
    public ResponseEntity<Void> update(@PathVariable UUID id, @Valid @RequestBody UpdateCredentialRequest request) {
        authService.updateCredentials(id, request);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}/permanent")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        authService.deleteCredentials(id);
        return ResponseEntity.noContent().build();
    }
}
