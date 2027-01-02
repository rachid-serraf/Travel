package com.travel.payment.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import java.util.Locale;

public enum Provider {
    STRIPE,
    PAYPAL;

    @JsonCreator
    public static Provider from(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return Provider.valueOf(value.trim().toUpperCase(Locale.ROOT));
    }
}
