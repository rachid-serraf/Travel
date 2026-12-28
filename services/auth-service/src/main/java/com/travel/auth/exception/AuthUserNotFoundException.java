package com.travel.auth.exception;

import java.util.UUID;

public class AuthUserNotFoundException extends RuntimeException {
    public AuthUserNotFoundException(UUID id) {
        super("Credentials not found: " + id);
    }
}
