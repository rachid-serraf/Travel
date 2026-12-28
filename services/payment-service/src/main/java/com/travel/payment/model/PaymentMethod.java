package com.travel.payment.model;

import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.hibernate.annotations.UuidGenerator;

@Entity
@Table(name = "payment_methods")
public class PaymentMethod {
    @Id
    @GeneratedValue
    @UuidGenerator
    private UUID id;

    @NotNull
    @Column(nullable = false)
    private UUID userId;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Provider provider;

    @NotBlank
    @Column(nullable = false)
    private String providerMethodId;

    private String label;

    protected PaymentMethod() {}

    public PaymentMethod(UUID userId, Provider provider, String providerMethodId, String label) {
        this.userId = userId;
        this.provider = provider;
        this.providerMethodId = providerMethodId;
        this.label = label;
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
    public Provider getProvider() { return provider; }
    public void setProvider(Provider provider) { this.provider = provider; }
    public String getProviderMethodId() { return providerMethodId; }
    public void setProviderMethodId(String providerMethodId) { this.providerMethodId = providerMethodId; }
    public String getLabel() { return label; }
    public void setLabel(String label) { this.label = label; }
}
