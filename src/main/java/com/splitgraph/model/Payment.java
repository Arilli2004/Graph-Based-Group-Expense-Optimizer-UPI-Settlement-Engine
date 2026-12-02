package com.splitgraph.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "payments")
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "settlement_id", nullable = false)
    private Settlement settlement;

    @Column(name = "group_id", nullable = false)
    private Long groupId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "submitted_by_id", nullable = false)
    private User submittedBy;

    @Column(name = "amount_paise", nullable = false)
    private long amountPaise;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private PaymentStatus status;

    @Column(name = "upi_reference_id", length = 120)
    private String upiReferenceId;

    @Column(name = "idempotency_key", nullable = false, unique = true, length = 120)
    private String idempotencyKey;

    @Column(length = 500)
    private String notes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected Payment() {
    }

    public Payment(Settlement settlement, Long groupId, User submittedBy, long amountPaise,
                   PaymentStatus status, String upiReferenceId, String idempotencyKey, String notes) {
        this.settlement = settlement;
        this.groupId = groupId;
        this.submittedBy = submittedBy;
        this.amountPaise = amountPaise;
        this.status = status;
        this.upiReferenceId = upiReferenceId;
        this.idempotencyKey = idempotencyKey;
        this.notes = notes;
        this.createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public Settlement getSettlement() {
        return settlement;
    }

    public Long getGroupId() {
        return groupId;
    }

    public User getSubmittedBy() {
        return submittedBy;
    }

    public long getAmountPaise() {
        return amountPaise;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public String getUpiReferenceId() {
        return upiReferenceId;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getNotes() {
        return notes;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
