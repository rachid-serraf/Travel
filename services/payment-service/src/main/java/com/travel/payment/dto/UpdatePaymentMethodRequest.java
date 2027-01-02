package com.travel.payment.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Size;

public record UpdatePaymentMethodRequest(
        @Size(max = 150) @JsonAlias({"name"}) String label,
        @JsonProperty("default") @JsonAlias({"isDefault", "defaultMethod"}) Boolean defaultMethod) {}
