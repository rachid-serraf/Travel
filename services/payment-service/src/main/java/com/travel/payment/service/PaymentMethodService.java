package com.travel.payment.service;

import com.travel.payment.dto.PaymentMethodResponse;
import com.travel.payment.dto.SavePaymentMethodRequest;
import com.travel.payment.dto.UpdatePaymentMethodRequest;
import com.travel.payment.model.PaymentMethod;
import com.travel.payment.repository.PaymentMethodRepository;
import com.travel.security.util.SecurityUtils;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PaymentMethodService {

    private final PaymentMethodRepository repository;

    public PaymentMethodService(PaymentMethodRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public PaymentMethodResponse create(SavePaymentMethodRequest request) {
        UUID userId = resolveUserId(request.userId());
        if (Boolean.TRUE.equals(request.defaultMethod())) {
            clearDefaults(userId, null);
        }
        PaymentMethod method = new PaymentMethod(
                userId, request.provider(), request.providerMethodId(), normalizeLabel(request.label()));
        method.setDefault(Boolean.TRUE.equals(request.defaultMethod()));
        return PaymentMethodResponse.from(repository.save(method));
    }

    @Transactional(readOnly = true)
    public List<PaymentMethodResponse> findAll(UUID userId) {
        return repository.findByUserIdOrderByCreatedAtAsc(userId).stream()
                .map(PaymentMethodResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public PaymentMethodResponse findById(UUID id) {
        return PaymentMethodResponse.from(getRequired(id));
    }

    @Transactional
    public PaymentMethodResponse update(UUID id, UpdatePaymentMethodRequest request) {
        PaymentMethod method = getRequired(id);
        if (request.label() != null) {
            method.setLabel(normalizeLabel(request.label()));
        }
        if (request.defaultMethod() != null) {
            if (request.defaultMethod()) {
                clearDefaults(method.getUserId(), method.getId());
            }
            method.setDefault(request.defaultMethod());
        }
        return PaymentMethodResponse.from(repository.save(method));
    }

    @Transactional
    public void delete(UUID id) {
        PaymentMethod method = getRequired(id);
        repository.delete(method);
    }

    private PaymentMethod getRequired(UUID id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Payment method not found"));
    }

    private void clearDefaults(UUID userId, UUID exceptId) {
        for (PaymentMethod existing : repository.findByUserIdAndDefaultMethodTrue(userId)) {
            if (exceptId == null || !exceptId.equals(existing.getId())) {
                existing.setDefault(false);
                repository.save(existing);
            }
        }
    }

    private UUID resolveUserId(UUID requestedUserId) {
        if (requestedUserId != null) {
            return requestedUserId;
        }
        return SecurityUtils.currentUserId()
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "userId is required"));
    }

    private String normalizeLabel(String label) {
        if (label == null || label.isBlank()) {
            return null;
        }
        return label.trim();
    }
}
