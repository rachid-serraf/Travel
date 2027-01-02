package com.travel.payment.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.travel.payment.model.PaymentMethod;
import com.travel.payment.model.Provider;
import java.time.Instant;
import java.util.UUID;

public record PaymentMethodResponse(
        UUID id,
        UUID userId,
        Provider provider,
        String providerMethodId,
        String label,
        @JsonProperty("default") boolean defaultMethod,
        Instant createdAt,
        Instant updatedAt) {

    @JsonProperty("isDefault")
    public boolean isDefault() {
        return defaultMethod;
    }

    public static PaymentMethodResponse from(PaymentMethod method) {
        return new PaymentMethodResponse(
                method.getId(),
                method.getUserId(),
                method.getProvider(),
                method.getProviderMethodId(),
                method.getLabel(),
                method.isDefault(),
                method.getCreatedAt(),
                method.getUpdatedAt());
    }
}
