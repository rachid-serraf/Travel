package com.travel.user.service;

import com.travel.user.client.AuthServiceClient;
import com.travel.user.dto.CreateUserRequest;
import com.travel.user.dto.UpdateUserRequest;
import com.travel.user.dto.CredentialsResponse;
import com.travel.user.dto.UserResponse;
import com.travel.user.model.User;
import com.travel.user.repository.UserRepository;
import com.travel.security.util.SecurityUtils;
import com.travel.security.model.Role;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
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
        if (userRepository.existsByEmailIgnoreCase(request.email())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already exists");
        }
        if (userRepository.existsByNameIgnoreCase(request.name())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Username already exists");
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
        if (!user.getEmail().equalsIgnoreCase(request.email())
                && userRepository.existsByEmailIgnoreCase(request.email())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already exists");
        }
        try {
            authServiceClient.updateCredentials(id, request.email(), request.gender(), authorizationHeader);
        } catch (IllegalStateException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, ex.getMessage(), ex);
        }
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
        UUID currentUserId = SecurityUtils.requireCurrentUserId();
        if (currentUserId.equals(id)) {
            throw new AccessDeniedException("You cannot delete your own account");
        }
        User user = findById(id);
        boolean targetIsAdmin = authServiceClient.findAllCredentials(authorizationHeader).stream()
                .anyMatch(credentials -> credentials.id().equals(id)
                        && credentials.role() == Role.ADMIN);
        if (targetIsAdmin) {
            throw new AccessDeniedException("Administrator accounts cannot be deleted here");
        }
        authServiceClient.disableCredentials(user.getId(), authorizationHeader);
        userRepository.deleteById(id);
    }
}
