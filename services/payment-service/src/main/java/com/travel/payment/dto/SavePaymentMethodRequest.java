package com.travel.payment.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.travel.payment.model.Provider;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record SavePaymentMethodRequest(
        UUID userId,
        @NotNull @JsonAlias({"type"}) Provider provider,
        @NotBlank @JsonAlias({"token", "providerToken"}) @Size(max = 255) String providerMethodId,
        @Size(max = 150) @JsonAlias({"name"}) String label,
        @JsonProperty("default") @JsonAlias({"isDefault", "defaultMethod"}) Boolean defaultMethod) {}
