package com.travel.user.client;

import com.travel.security.model.Gender;
import com.travel.security.model.Role;
import com.travel.user.dto.CredentialsResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

@Component
public class AuthServiceClient {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final RestClient restClient;

    public AuthServiceClient(RestClient.Builder builder,
            @Value("${services.auth.url:http://localhost:8081}") String authServiceUrl) {
        this.restClient = builder.baseUrl(authServiceUrl).build();
    }

    public CredentialsResponse createCredentials(String username, String password, Role role,
            String authorizationHeader) {
        return createCredentials(username, password, role, null, Gender.FEMALE, authorizationHeader);
    }

    public CredentialsResponse createCredentials(String username, String password, Role role, String email,
            String authorizationHeader) {
        return createCredentials(username, password, role, email, Gender.FEMALE, authorizationHeader);
    }

    public CredentialsResponse createCredentials(String username, String password, String email,
            Gender gender, String authorizationHeader) {
        return createCredentials(username, password, Role.TRAVELER, email, gender, authorizationHeader);
    }

    public void updateCredentials(UUID id, String email, Gender gender, String authorizationHeader) {
        try {
            restClient.put().uri("/api/internal/credentials/{id}", id)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header(HttpHeaders.AUTHORIZATION, authorizationHeader)
                    .body(new UpdateCredentialsCommand(email, gender)).retrieve().toBodilessEntity();
        } catch (RestClientResponseException ex) {
            throw mapError(ex);
        }
    }

    public List<CredentialsResponse> findAllCredentials(String authorizationHeader) {
        try {
            return restClient.get().uri("/api/internal/credentials")
                    .header(HttpHeaders.AUTHORIZATION, authorizationHeader)
                    .retrieve().body(new org.springframework.core.ParameterizedTypeReference<>() {});
        } catch (RestClientResponseException ex) {
            throw mapError(ex);
        }
    }

    public CredentialsResponse createCredentials(String username, String password, Role role, String email,
            Gender gender, String authorizationHeader) {
        try {
            return restClient.post()
                    .uri("/api/internal/credentials")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header(HttpHeaders.AUTHORIZATION, authorizationHeader)
                    .body(new CreateCredentialsCommand(username, password, role, email, gender))
                    .retrieve()
                    .body(CredentialsResponse.class);
        } catch (RestClientResponseException ex) {
            throw mapError(ex);
        }
    }

    public void disableCredentials(UUID id, String authorizationHeader) {
        try {
            restClient.delete()
                    .uri("/api/internal/credentials/{id}", id)
                    .header(HttpHeaders.AUTHORIZATION, authorizationHeader)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException ex) {
            throw mapError(ex);
        }
    }

    public void deleteCredentials(UUID id, String authorizationHeader) {
        try {
            restClient.delete()
                    .uri("/api/internal/credentials/{id}/permanent", id)
                    .header(HttpHeaders.AUTHORIZATION, authorizationHeader)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException ex) {
            throw mapError(ex);
        }
    }

    private RuntimeException mapError(RestClientResponseException ex) {
        String backendMessage = backendMessage(ex);
        if (backendMessage != null) {
            return new IllegalStateException(backendMessage, ex);
        }
        return new IllegalStateException(
                "Auth service request failed with status " + ex.getStatusCode().value(), ex);
    }

    private String backendMessage(RestClientResponseException ex) {
        try {
            var payload = OBJECT_MAPPER.readTree(ex.getResponseBodyAsString());
            var message = payload == null ? null : payload.get("message");
            return message != null && message.isTextual() && !message.asText().isBlank()
                    ? message.asText()
                    : null;
        } catch (com.fasterxml.jackson.core.JsonProcessingException ignored) {
            return null;
        }
    }

    private record CreateCredentialsCommand(String username, String password, Role role, String email, Gender gender) {}
    private record UpdateCredentialsCommand(String email, Gender gender) {}
}
