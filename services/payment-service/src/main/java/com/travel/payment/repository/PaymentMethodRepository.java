package com.travel.payment.repository;

import com.travel.payment.model.PaymentMethod;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface PaymentMethodRepository extends JpaRepository<PaymentMethod, UUID> {
    List<PaymentMethod> findByUserId(UUID userId);

    List<PaymentMethod> findByUserIdOrderByCreatedAtAsc(UUID userId);

    List<PaymentMethod> findByUserIdAndDefaultMethodTrue(UUID userId);
}
