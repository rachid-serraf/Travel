package com.travel.payment.controller;

import com.travel.payment.dto.PaymentMethodResponse;
import com.travel.payment.dto.SavePaymentMethodRequest;
import com.travel.payment.dto.UpdatePaymentMethodRequest;
import com.travel.payment.service.PaymentMethodService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/payments/methods")
@PreAuthorize("hasRole('ADMIN')")
public class PaymentMethodController {

    private final PaymentMethodService paymentMethodService;

    public PaymentMethodController(PaymentMethodService paymentMethodService) {
        this.paymentMethodService = paymentMethodService;
    }

    @PostMapping
    public ResponseEntity<PaymentMethodResponse> create(
            @Valid @RequestBody SavePaymentMethodRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(paymentMethodService.create(request));
    }

    @GetMapping
    public List<PaymentMethodResponse> findAll(@RequestParam UUID userId) {
        return paymentMethodService.findAll(userId);
    }

    @GetMapping("/{id}")
    public PaymentMethodResponse findById(@PathVariable UUID id) {
        return paymentMethodService.findById(id);
    }

    @PatchMapping("/{id}")
    public PaymentMethodResponse update(@PathVariable UUID id,
            @Valid @RequestBody UpdatePaymentMethodRequest request) {
        return paymentMethodService.update(id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        paymentMethodService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
