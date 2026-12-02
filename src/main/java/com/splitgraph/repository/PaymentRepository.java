package com.splitgraph.repository;

import com.splitgraph.model.Payment;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findByIdempotencyKey(String idempotencyKey);

    @EntityGraph(attributePaths = {"submittedBy"})
    List<Payment> findBySettlementIdOrderByCreatedAtDesc(Long settlementId);

    boolean existsByUpiReferenceIdIgnoreCaseAndSettlementIdNot(String upiReferenceId, Long settlementId);

    long countByUpiReferenceIdIgnoreCase(String upiReferenceId);
}
