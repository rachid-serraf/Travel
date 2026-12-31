package com.travel.user.controller;

import com.travel.user.dto.CreateUserRequest;
import com.travel.user.dto.UpdateUserRequest;
import com.travel.user.dto.BootstrapProfileRequest;
import com.travel.user.dto.UserResponse;
import com.travel.user.model.User;
import com.travel.user.service.UserService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    public List<UserResponse> findAll(@RequestHeader("Authorization") String authorizationHeader) {
        return userService.findAll(authorizationHeader);
    }

    @GetMapping("/{id}")
    public User findById(@PathVariable UUID id) {
        return userService.findById(id);
    }

    @PostMapping
    public ResponseEntity<User> create(@Valid @RequestBody CreateUserRequest request,
            @RequestHeader("Authorization") String authorizationHeader) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(userService.create(request, authorizationHeader));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id,
            @RequestHeader("Authorization") String authorizationHeader) {
        userService.delete(id, authorizationHeader);
        return ResponseEntity.noContent().build();
    }

    @org.springframework.web.bind.annotation.PutMapping("/{id}")
    public User update(@PathVariable UUID id, @Valid @RequestBody UpdateUserRequest request,
            @RequestHeader("Authorization") String authorizationHeader) {
        return userService.update(id, request, authorizationHeader);
    }

    @PostMapping("/bootstrap")
    public ResponseEntity<User> bootstrapProfile(@Valid @RequestBody BootstrapProfileRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(userService.createBootstrapProfile(request));
    }
}
