package com.travel.user.service;

import com.travel.user.client.AuthServiceClient;
import com.travel.user.dto.CreateUserRequest;
import com.travel.user.dto.UpdateUserRequest;
import com.travel.user.dto.CredentialsResponse;
import com.travel.user.dto.UserResponse;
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

    public List<UserResponse> findAll(String authorizationHeader) {
        var rolesById = authServiceClient.findAllCredentials(authorizationHeader).stream()
                .collect(java.util.stream.Collectors.toMap(CredentialsResponse::id, CredentialsResponse::role));
        return userRepository.findAll().stream().map(user -> new UserResponse(user.getId(), user.getFirstName(),
                user.getLastName(), user.getName(), user.getEmail(), user.getGender(), user.getAddress(),
                user.getPhone(), rolesById.get(user.getId()))).toList();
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
            return userRepository.saveAndFlush(new User(credentials.id(), request.firstName(), request.lastName(),
                    request.name(), request.email(), request.gender(), request.address(), request.phone()));
        } catch (RuntimeException ex) {
            authServiceClient.deleteCredentials(credentials.id(), authorizationHeader);
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR, "Could not save user profile", ex);
        }
    }

    public User update(UUID id, UpdateUserRequest request, String authorizationHeader) {
        User user = findById(id);
        if (!user.getEmail().equalsIgnoreCase(request.email()) && userRepository.existsByEmail(request.email())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already exists");
        }
        authServiceClient.updateCredentials(id, request.email(), request.gender(), authorizationHeader);
        user.setFirstName(request.firstName());
        user.setLastName(request.lastName());
        user.setName(request.name());
        user.setEmail(request.email());
        user.setGender(request.gender());
        user.setAddress(request.address());
        user.setPhone(request.phone());
        return userRepository.save(user);
    }

    public User createBootstrapProfile(com.travel.user.dto.BootstrapProfileRequest request) {
        return userRepository.findById(request.id()).orElseGet(() -> userRepository.saveAndFlush(new User(
                request.id(), request.firstName(), request.lastName(), request.name(), request.email(),
                request.gender(), request.address(), request.phone())));
    }

    public void delete(UUID id, String authorizationHeader) {
        User user = findById(id);
        authServiceClient.disableCredentials(user.getId(), authorizationHeader);
        userRepository.deleteById(id);
    }
}
