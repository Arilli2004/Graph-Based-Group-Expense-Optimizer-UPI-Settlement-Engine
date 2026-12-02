package com.splitgraph.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.splitgraph.dto.v2.FraudDtosV2.FraudEventResponse;
import com.splitgraph.dto.v2.FraudDtosV2.ReviewFraudEventRequest;
import com.splitgraph.exception.ResourceNotFoundException;
import com.splitgraph.model.Expense;
import com.splitgraph.model.ExpenseStatus;
import com.splitgraph.model.FraudEvent;
import com.splitgraph.model.FraudEventStatus;
import com.splitgraph.model.RiskLevel;
import com.splitgraph.repository.ExpenseRepository;
import com.splitgraph.repository.FraudEventRepository;
import com.splitgraph.repository.PaymentRepository;
import com.splitgraph.repository.ReceiptRepository;
import com.splitgraph.util.MoneyUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Evaluates financial transactions, receipt uploads, and access patterns for anomalies
 * using a transparent weighted risk score (0-100). Never auto-punishes users on anomaly score alone.
 */
@Service
public class FraudDetectionService {

    private final FraudEventRepository fraudEventRepository;
    private final ExpenseRepository expenseRepository;
    private final PaymentRepository paymentRepository;
    private final ReceiptRepository receiptRepository;
    private final ObjectMapper objectMapper;

    public FraudDetectionService(FraudEventRepository fraudEventRepository,
                                 ExpenseRepository expenseRepository,
                                 PaymentRepository paymentRepository,
                                 ReceiptRepository receiptRepository,
                                 ObjectMapper objectMapper) {
        this.fraudEventRepository = fraudEventRepository;
        this.expenseRepository = expenseRepository;
        this.paymentRepository = paymentRepository;
        this.receiptRepository = receiptRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public void evaluateExpenseCreation(Expense newExpense, Long actorId) {
        Long groupId = newExpense.getGroup().getId();
        Instant yesterday = Instant.now().minus(24, ChronoUnit.HOURS);
        List<Expense> recent = expenseRepository.findRecentByGroupAndStatus(groupId, ExpenseStatus.ACTIVE, yesterday);

        int score = 0;
        List<String> signals = new ArrayList<>();

        for (Expense existing : recent) {
            if (existing.getId().equals(newExpense.getId())) {
                continue;
            }
            if (existing.getPaidBy().getId().equals(newExpense.getPaidBy().getId())
                    && existing.getAmountPaise() == newExpense.getAmountPaise()
                    && normalize(existing.getDescription()).equals(normalize(newExpense.getDescription()))) {
                score += 45;
                signals.add("Duplicate expense detected within 24h (same payer, amount, description)");
                break;
            }
        }

        // Outlier detection against historical group expenses
        List<Expense> allGroupExpenses = expenseRepository.findByGroupIdWithDetails(groupId);
        if (allGroupExpenses.size() >= 3) {
            long avgPaise = (long) allGroupExpenses.stream()
                    .filter(e -> !e.getId().equals(newExpense.getId()))
                    .mapToLong(Expense::getAmountPaise)
                    .average()
                    .orElse(0.0);
            if (avgPaise > 0 && newExpense.getAmountPaise() > avgPaise * 3 && newExpense.getAmountPaise() >= 200_000L) {
                score += 35;
                signals.add("Amount " + MoneyUtils.formatInr(newExpense.getAmountPaise())
                        + " exceeds 3x group average (" + MoneyUtils.formatInr(avgPaise) + ")");
            }
        }

        if (score >= 25) {
            recordEvent(groupId, actorId, "EXPENSE_ANOMALY", Math.min(100, score),
                    "Unusual Expense Activity: " + newExpense.getDescription(),
                    String.join("; ", signals),
                    "Expense", newExpense.getId(), signals);
        }
    }

    @Transactional
    public void evaluateExpenseModification(Expense expense, long previousAmountPaise, Long actorId, String actionLabel) {
        int score = 0;
        List<String> signals = new ArrayList<>();

        long delta = Math.abs(expense.getAmountPaise() - previousAmountPaise);
        if (previousAmountPaise > 0 && delta * 2 >= previousAmountPaise && delta >= 50_000L) {
            score += 35;
            signals.add("Significant amount modification (" + MoneyUtils.formatInr(previousAmountPaise)
                    + " -> " + MoneyUtils.formatInr(expense.getAmountPaise()) + ")");
        }
        if ("CANCELLED".equals(actionLabel) && expense.getAmountPaise() >= 100_000L) {
            score += 30;
            signals.add("High-value expense cancelled (" + MoneyUtils.formatInr(expense.getAmountPaise()) + ")");
        }

        if (score >= 25) {
            recordEvent(expense.getGroup().getId(), actorId, "EXPENSE_MODIFICATION", Math.min(100, score),
                    "Expense Modification Alert",
                    String.join("; ", signals),
                    "Expense", expense.getId(), signals);
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void evaluateDuplicatePaymentReference(Long groupId, Long settlementId, Long actorId, String referenceId) {
        if (referenceId == null || referenceId.isBlank()) {
            return;
        }
        boolean reusedElsewhere = paymentRepository.existsByUpiReferenceIdIgnoreCaseAndSettlementIdNot(referenceId, settlementId);
        if (reusedElsewhere) {
            List<String> signals = List.of("UPI reference '" + referenceId + "' already submitted on another settlement");
            recordEvent(groupId, actorId, "REPEATED_PAYMENT_REFERENCE", 80,
                    "Duplicate UPI Reference Reported",
                    signals.get(0),
                    "Settlement", settlementId, signals);
        }
    }

    @Transactional
    public void evaluateDuplicateReceipt(Long groupId, Long receiptId, Long actorId, String sha256) {
        long existingCount = receiptRepository.countByGroupIdAndFileSha256(groupId, sha256);
        if (existingCount > 1) {
            List<String> signals = List.of("Identical receipt file hash uploaded multiple times in group " + groupId);
            recordEvent(groupId, actorId, "DUPLICATE_RECEIPT", 55,
                    "Duplicate Receipt Upload",
                    signals.get(0),
                    "Receipt", receiptId, signals);
        }
    }

    @Transactional(readOnly = true)
    public List<FraudEventResponse> getGroupFraudEvents(Long groupId) {
        return fraudEventRepository.findByGroupIdOrderByCreatedAtDesc(groupId).stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<FraudEventResponse> getAllFraudEvents() {
        return fraudEventRepository.findAllByOrderByRiskScoreDescCreatedAtDesc().stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional
    public FraudEventResponse reviewEvent(Long eventId, Long reviewerId, ReviewFraudEventRequest request) {
        FraudEvent event = fraudEventRepository.findById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Fraud event not found: " + eventId));
        event.setStatus(request.status());
        event.setReviewedById(reviewerId);
        event.setResolutionNotes(request.resolutionNotes());
        event.setReviewedAt(Instant.now());
        return toDto(fraudEventRepository.save(event));
    }

    public RiskLevel classifyRisk(int score) {
        if (score >= 70) {
            return RiskLevel.HIGH_RISK;
        }
        if (score >= 35) {
            return RiskLevel.MEDIUM_RISK;
        }
        return RiskLevel.LOW_RISK;
    }

    private void recordEvent(Long groupId, Long actorId, String eventType, int score, String title,
                             String description, String entityType, Long entityId, List<String> signals) {
        String signalsJson;
        try {
            signalsJson = objectMapper.writeValueAsString(signals);
        } catch (Exception e) {
            signalsJson = "[]";
        }
        FraudEvent event = new FraudEvent(
                groupId, actorId, eventType, score, classifyRisk(score),
                title, description, entityType, entityId, signalsJson
        );
        fraudEventRepository.save(event);
    }

    private FraudEventResponse toDto(FraudEvent e) {
        List<String> signals = List.of();
        try {
            if (e.getSignalsJson() != null) {
                signals = objectMapper.readValue(e.getSignalsJson(), new TypeReference<>() {
                });
            }
        } catch (Exception ignored) {
        }
        return new FraudEventResponse(
                e.getId(), e.getGroupId(), e.getActorId(), e.getEventType(),
                e.getRiskScore(), e.getRiskLevel(), e.getStatus(),
                e.getTitle(), e.getDescription(), e.getEntityType(), e.getEntityId(),
                signals, e.getReviewedById(), e.getResolutionNotes(), e.getCreatedAt(), e.getReviewedAt()
        );
    }

    private String normalize(String s) {
        return s == null ? "" : s.trim().toLowerCase();
    }
}
