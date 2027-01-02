package com.travel.user.service;

import com.travel.user.client.AuthServiceClient;
import com.travel.user.dto.request.CreateUserRequest;
import com.travel.user.dto.response.CredentialsResponse;
import com.travel.user.model.User;
import com.travel.user.repository.UserRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final AuthServiceClient authServiceClient;

    public UserService(UserRepository userRepository, AuthServiceClient authServiceClient) {
        this.userRepository = userRepository;
        this.authServiceClient = authServiceClient;
    }

    public List<User> findAll() {
        return userRepository.findAll();
    }

    public User findById(UUID id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }

    public User create(CreateUserRequest request, String authorizationHeader) {
        if (userRepository.existsByEmail(request.email())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already exists");
        }
        CredentialsResponse credentials;
        try {
            credentials = authServiceClient.createCredentials(
                    request.username(), request.password(), request.role(), request.email(), request.gender(),
                    authorizationHeader);
        } catch (IllegalStateException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, ex.getMessage(), ex);
        }

        try {
            return userRepository.saveAndFlush(
                    new User(credentials.id(), request.name(), request.email(), request.gender()));
        } catch (RuntimeException ex) {
            authServiceClient.deleteCredentials(credentials.id(), authorizationHeader);
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR, "Could not save user profile", ex);
        }
    }

    public void delete(UUID id, String authorizationHeader) {
        User user = findById(id);
        authServiceClient.disableCredentials(user.getId(), authorizationHeader);
        userRepository.deleteById(id);
    }
}
