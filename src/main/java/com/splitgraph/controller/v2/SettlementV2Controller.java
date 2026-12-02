package com.splitgraph.controller.v2;

import com.splitgraph.dto.v2.SettlementDtosV2.ConfirmPaymentRequest;
import com.splitgraph.dto.v2.SettlementDtosV2.DisputePaymentRequest;
import com.splitgraph.dto.v2.SettlementDtosV2.InitiateSettlementRequest;
import com.splitgraph.dto.v2.SettlementDtosV2.ReportPaymentRequest;
import com.splitgraph.dto.v2.SettlementDtosV2.SettlementDetailV2Dto;
import com.splitgraph.security.UserPrincipal;
import com.splitgraph.service.PaymentTrackingService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v2/settlements")
@SecurityRequirement(name = "bearerAuth")
public class SettlementV2Controller {

    private final PaymentTrackingService paymentTrackingService;

    public SettlementV2Controller(PaymentTrackingService paymentTrackingService) {
        this.paymentTrackingService = paymentTrackingService;
    }

    @GetMapping
    public ResponseEntity<List<SettlementDetailV2Dto>> listSettlements(
            @RequestParam(required = false) Long groupId,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(paymentTrackingService.listUserSettlements(principal, groupId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<SettlementDetailV2Dto> getSettlement(@PathVariable Long id,
                                                               @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(paymentTrackingService.getSettlement(id, principal));
    }

    @PostMapping("/{id}/initiate")
    public ResponseEntity<SettlementDetailV2Dto> initiate(@PathVariable Long id,
                                                          @RequestBody(required = false) InitiateSettlementRequest request,
                                                          @AuthenticationPrincipal UserPrincipal principal) {
        String key = request != null ? request.idempotencyKey() : null;
        return ResponseEntity.ok(paymentTrackingService.initiate(id, key, principal));
    }

    @PostMapping("/{id}/report")
    public ResponseEntity<SettlementDetailV2Dto> report(@PathVariable Long id,
                                                        @Valid @RequestBody ReportPaymentRequest request,
                                                        @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(paymentTrackingService.reportPayment(id, request, principal));
    }

    @PostMapping("/{id}/confirm")
    public ResponseEntity<SettlementDetailV2Dto> confirm(@PathVariable Long id,
                                                         @Valid @RequestBody ConfirmPaymentRequest request,
                                                         @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(paymentTrackingService.confirmPayment(id, request, principal));
    }

    @PostMapping("/{id}/dispute")
    public ResponseEntity<SettlementDetailV2Dto> dispute(@PathVariable Long id,
                                                         @Valid @RequestBody DisputePaymentRequest request,
                                                         @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(paymentTrackingService.disputePayment(id, request, principal));
    }

    @GetMapping("/{id}/receipt")
    public ResponseEntity<byte[]> downloadReceipt(@PathVariable Long id,
                                                  @AuthenticationPrincipal UserPrincipal principal) {
        byte[] pdf = paymentTrackingService.generateReceiptPdf(id, principal);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=splitgraph-receipt-" + id + ".pdf")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }
}
