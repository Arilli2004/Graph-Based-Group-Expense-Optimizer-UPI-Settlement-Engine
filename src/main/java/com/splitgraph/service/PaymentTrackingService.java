package com.splitgraph.service;

import com.lowagie.text.Document;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Paragraph;
import com.lowagie.text.pdf.PdfWriter;
import com.splitgraph.dto.UserDto;
import com.splitgraph.dto.v2.SettlementDtosV2.ConfirmPaymentRequest;
import com.splitgraph.dto.v2.SettlementDtosV2.DisputePaymentRequest;
import com.splitgraph.dto.v2.SettlementDtosV2.PaymentHistoryDto;
import com.splitgraph.dto.v2.SettlementDtosV2.ReportPaymentRequest;
import com.splitgraph.dto.v2.SettlementDtosV2.SettlementDetailV2Dto;
import com.splitgraph.exception.BadRequestException;
import com.splitgraph.exception.ConflictException;
import com.splitgraph.exception.ForbiddenException;
import com.splitgraph.exception.ResourceNotFoundException;
import com.splitgraph.model.GroupRole;
import com.splitgraph.model.Payment;
import com.splitgraph.model.PaymentStatus;
import com.splitgraph.model.Settlement;
import com.splitgraph.model.User;
import com.splitgraph.repository.PaymentRepository;
import com.splitgraph.repository.SettlementRepository;
import com.splitgraph.repository.UserRepository;
import com.splitgraph.security.GroupAuthorizationService;
import com.splitgraph.security.UserPrincipal;
import com.splitgraph.util.MoneyUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Manages the verified settlement payment lifecycle with strict state-machine transitions,
 * idempotency keys, receiver confirmation authority, and PDF receipt generation.
 */
@Service
public class PaymentTrackingService {

    private final SettlementRepository settlementRepository;
    private final PaymentRepository paymentRepository;
    private final UserRepository userRepository;
    private final GroupAuthorizationService authorizationService;
    private final FraudDetectionService fraudDetectionService;
    private final AuditLogService auditLogService;
    private final NotificationService notificationService;

    public PaymentTrackingService(SettlementRepository settlementRepository,
                                  PaymentRepository paymentRepository,
                                  UserRepository userRepository,
                                  GroupAuthorizationService authorizationService,
                                  FraudDetectionService fraudDetectionService,
                                  AuditLogService auditLogService,
                                  NotificationService notificationService) {
        this.settlementRepository = settlementRepository;
        this.paymentRepository = paymentRepository;
        this.userRepository = userRepository;
        this.authorizationService = authorizationService;
        this.fraudDetectionService = fraudDetectionService;
        this.auditLogService = auditLogService;
        this.notificationService = notificationService;
    }

    @Transactional(readOnly = true)
    public List<SettlementDetailV2Dto> listUserSettlements(UserPrincipal principal, Long groupId) {
        if (groupId != null) {
            authorizationService.requireMembership(groupId, principal);
            return settlementRepository.findByGroupIdWithUsers(groupId).stream()
                    .map(this::toDto)
                    .toList();
        }
        return settlementRepository.findForUser(principal.getId()).stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public SettlementDetailV2Dto getSettlement(Long settlementId, UserPrincipal principal) {
        Settlement settlement = findSettlementOrThrow(settlementId);
        authorizationService.requireMembership(settlement.getGroup().getId(), principal);
        return toDto(settlement);
    }

    @Transactional
    public SettlementDetailV2Dto initiate(Long settlementId, String idempotencyKey, UserPrincipal principal) {
        Settlement settlement = findSettlementForUpdateOrThrow(settlementId);
        GroupRole role = authorizationService.requireMembership(settlement.getGroup().getId(), principal);

        if (!settlement.getPayer().getId().equals(principal.getId()) && !role.canManageGroup()) {
            throw new ForbiddenException("Only the payer or group admin can initiate this payment");
        }
        if (settlement.getStatus() == PaymentStatus.CONFIRMED) {
            throw new ConflictException("Confirmed settlement cannot be re-initiated");
        }

        String key = (idempotencyKey != null && !idempotencyKey.isBlank())
                ? "init:" + idempotencyKey.trim()
                : "init:" + settlementId + ":" + UUID.randomUUID();
        Optional<Payment> existing = paymentRepository.findByIdempotencyKey(key);
        if (existing.isPresent()) {
            return toDto(settlement);
        }

        if (settlement.getStatus() == PaymentStatus.PENDING || settlement.getStatus() == PaymentStatus.FAILED) {
            settlement.setStatus(PaymentStatus.INITIATED);
            settlement.setInitiatedAt(Instant.now());
            settlementRepository.save(settlement);
        }

        User actor = userRepository.getReferenceById(principal.getId());
        paymentRepository.save(new Payment(settlement, settlement.getGroup().getId(), actor,
                settlement.getAmountPaise(), PaymentStatus.INITIATED, null, key,
                "UPI intent/QR opened (awaiting payment reference)"));

        return toDto(settlement);
    }

    @Transactional
    public SettlementDetailV2Dto reportPayment(Long settlementId, ReportPaymentRequest request, UserPrincipal principal) {
        Settlement settlement = findSettlementForUpdateOrThrow(settlementId);
        GroupRole role = authorizationService.requireMembership(settlement.getGroup().getId(), principal);

        if (!settlement.getPayer().getId().equals(principal.getId()) && !role.canManageGroup()) {
            throw new ForbiddenException("Only the payer can report payment completion");
        }
        if (settlement.getStatus() == PaymentStatus.CONFIRMED) {
            throw new ConflictException("Confirmed settlement cannot be modified");
        }

        String key = "report:" + settlementId + ":" + request.idempotencyKey().trim();
        Optional<Payment> existing = paymentRepository.findByIdempotencyKey(key);
        if (existing.isPresent()) {
            return toDto(settlement);
        }

        String ref = request.paymentReference().trim();
        fraudDetectionService.evaluateDuplicatePaymentReference(
                settlement.getGroup().getId(), settlementId, principal.getId(), ref);

        if (paymentRepository.existsByUpiReferenceIdIgnoreCaseAndSettlementIdNot(ref, settlementId)) {
            throw new ConflictException("UPI reference '" + ref + "' has already been claimed by another settlement");
        }

        settlement.setStatus(PaymentStatus.PAYMENT_REPORTED);
        settlement.setPaymentReference(ref);
        settlement.setReportedAt(Instant.now());
        settlement.setDisputeReason(null);
        settlementRepository.save(settlement);

        User actor = userRepository.getReferenceById(principal.getId());
        paymentRepository.save(new Payment(settlement, settlement.getGroup().getId(), actor,
                settlement.getAmountPaise(), PaymentStatus.PAYMENT_REPORTED, ref, key, request.notes()));

        auditLogService.log(principal.getId(), principal.getEmail(), settlement.getGroup().getId(),
                "PAYMENT_REPORTED", "Settlement", String.valueOf(settlementId),
                "Reported UPI payment ref " + ref + " for " + MoneyUtils.formatInr(settlement.getAmountPaise()),
                null, null);

        notificationService.broadcastGroupEvent(
                settlement.getGroup(), principal.getId(), "SETTLEMENT_PAYMENT_REPORTED",
                "Payment Reported",
                settlement.getPayer().getName() + " reported UPI transfer of "
                        + MoneyUtils.formatInr(settlement.getAmountPaise()) + " to " + settlement.getReceiver().getName(),
                Map.of("settlementId", settlementId, "status", PaymentStatus.PAYMENT_REPORTED.name())
        );

        return toDto(settlement);
    }

    @Transactional
    public SettlementDetailV2Dto confirmPayment(Long settlementId, ConfirmPaymentRequest request, UserPrincipal principal) {
        Settlement settlement = findSettlementForUpdateOrThrow(settlementId);
        authorizationService.requireMembership(settlement.getGroup().getId(), principal);

        boolean isPayer = settlement.getPayer().getId().equals(principal.getId());
        boolean isReceiver = settlement.getReceiver().getId().equals(principal.getId());
        boolean isPlatformAdmin = principal.getPlatformRole() == com.splitgraph.model.PlatformRole.ADMIN;

        if (isPayer || (!isReceiver && !isPlatformAdmin)) {
            throw new ForbiddenException("Only the payment receiver can confirm receipt of funds");
        }
        if (settlement.getStatus() == PaymentStatus.CONFIRMED) {
            String key = "confirm:" + settlementId + ":" + request.idempotencyKey().trim();
            if (paymentRepository.findByIdempotencyKey(key).isPresent()) {
                return toDto(settlement);
            }
            throw new ConflictException("Settlement is already confirmed and locked");
        }
        if (settlement.getStatus() != PaymentStatus.PAYMENT_REPORTED) {
            throw new BadRequestException("Cannot confirm settlement before payer submits a payment reference");
        }

        String key = "confirm:" + settlementId + ":" + request.idempotencyKey().trim();
        if (paymentRepository.findByIdempotencyKey(key).isPresent()) {
            return toDto(settlement);
        }

        settlement.setStatus(PaymentStatus.CONFIRMED);
        settlement.setConfirmedAt(Instant.now());
        settlement.setConfirmedById(principal.getId());
        settlementRepository.save(settlement);

        User actor = userRepository.getReferenceById(principal.getId());
        paymentRepository.save(new Payment(settlement, settlement.getGroup().getId(), actor,
                settlement.getAmountPaise(), PaymentStatus.CONFIRMED,
                settlement.getPaymentReference(), key, request.notes()));

        auditLogService.log(principal.getId(), principal.getEmail(), settlement.getGroup().getId(),
                "PAYMENT_CONFIRMED", "Settlement", String.valueOf(settlementId),
                "Confirmed receipt of " + MoneyUtils.formatInr(settlement.getAmountPaise()),
                null, null);

        notificationService.broadcastGroupEvent(
                settlement.getGroup(), principal.getId(), "SETTLEMENT_CONFIRMED",
                "Settlement Confirmed",
                settlement.getReceiver().getName() + " confirmed "
                        + MoneyUtils.formatInr(settlement.getAmountPaise()) + " from " + settlement.getPayer().getName(),
                Map.of("settlementId", settlementId, "status", PaymentStatus.CONFIRMED.name())
        );

        return toDto(settlement);
    }

    @Transactional
    public SettlementDetailV2Dto disputePayment(Long settlementId, DisputePaymentRequest request, UserPrincipal principal) {
        Settlement settlement = findSettlementForUpdateOrThrow(settlementId);
        GroupRole role = authorizationService.requireMembership(settlement.getGroup().getId(), principal);

        boolean isParty = settlement.getReceiver().getId().equals(principal.getId())
                || settlement.getPayer().getId().equals(principal.getId())
                || role.canManageGroup();
        if (!isParty) {
            throw new ForbiddenException("Not authorized to dispute this settlement");
        }
        if (settlement.getStatus() == PaymentStatus.CONFIRMED) {
            throw new ConflictException("Confirmed settlement cannot be disputed");
        }

        String key = "dispute:" + settlementId + ":" + request.idempotencyKey().trim();
        if (paymentRepository.findByIdempotencyKey(key).isPresent()) {
            return toDto(settlement);
        }

        settlement.setStatus(PaymentStatus.DISPUTED);
        settlement.setDisputeReason(request.reason().trim());
        settlementRepository.save(settlement);

        User actor = userRepository.getReferenceById(principal.getId());
        paymentRepository.save(new Payment(settlement, settlement.getGroup().getId(), actor,
                settlement.getAmountPaise(), PaymentStatus.DISPUTED,
                settlement.getPaymentReference(), key, request.reason().trim()));

        auditLogService.log(principal.getId(), principal.getEmail(), settlement.getGroup().getId(),
                "PAYMENT_DISPUTED", "Settlement", String.valueOf(settlementId),
                "Disputed settlement: " + request.reason().trim(),
                null, null);

        return toDto(settlement);
    }

    @Transactional(readOnly = true)
    public byte[] generateReceiptPdf(Long settlementId, UserPrincipal principal) {
        Settlement settlement = findSettlementOrThrow(settlementId);
        authorizationService.requireMembership(settlement.getGroup().getId(), principal);

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document();
            PdfWriter.getInstance(doc, out);
            doc.open();
            doc.add(new Paragraph("SplitGraph V2 — Official Settlement Receipt",
                    FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16)));
            doc.add(new Paragraph(" "));
            doc.add(new Paragraph("Settlement ID: #" + settlement.getId()));
            doc.add(new Paragraph("Group: " + settlement.getGroup().getGroupName()));
            doc.add(new Paragraph("Payer: " + settlement.getPayer().getName() + " (" + settlement.getPayer().getUpiId() + ")"));
            doc.add(new Paragraph("Receiver: " + settlement.getReceiver().getName() + " (" + settlement.getReceiver().getUpiId() + ")"));
            doc.add(new Paragraph("Amount: INR " + MoneyUtils.paiseToDecimalString(settlement.getAmountPaise())));
            doc.add(new Paragraph("Status: " + settlement.getStatus().name()));
            doc.add(new Paragraph("UPI Reference / UTR: "
                    + (settlement.getPaymentReference() != null ? settlement.getPaymentReference() : "N/A")));
            doc.add(new Paragraph("Confirmed At: "
                    + (settlement.getConfirmedAt() != null ? settlement.getConfirmedAt().toString() : "Pending confirmation")));
            doc.close();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to render PDF receipt", ex);
        }
    }

    private Settlement findSettlementOrThrow(Long id) {
        return settlementRepository.findByIdWithUsers(id)
                .orElseThrow(() -> new ResourceNotFoundException("Settlement not found: " + id));
    }

    private Settlement findSettlementForUpdateOrThrow(Long id) {
        return settlementRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Settlement not found: " + id));
    }

    private SettlementDetailV2Dto toDto(Settlement s) {
        List<PaymentHistoryDto> history = paymentRepository.findBySettlementIdOrderByCreatedAtDesc(s.getId()).stream()
                .map(p -> new PaymentHistoryDto(
                        p.getId(),
                        p.getSubmittedBy().getId(),
                        p.getSubmittedBy().getName(),
                        p.getAmountPaise(),
                        p.getStatus(),
                        p.getUpiReferenceId(),
                        p.getIdempotencyKey(),
                        p.getNotes(),
                        p.getCreatedAt()
                ))
                .toList();

        return new SettlementDetailV2Dto(
                s.getId(),
                s.getPlan().getId(),
                s.getGroup().getId(),
                s.getGroup().getGroupName(),
                UserDto.from(s.getPayer()),
                UserDto.from(s.getReceiver()),
                s.getAmountPaise(),
                MoneyUtils.paiseToRupees(s.getAmountPaise()),
                s.getStatus(),
                s.getUpiDeepLink(),
                s.getPaymentReference(),
                s.getDisputeReason(),
                s.getInitiatedAt(),
                s.getReportedAt(),
                s.getConfirmedAt(),
                history,
                s.getCreatedAt()
        );
    }
}
