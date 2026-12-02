package com.splitgraph.controller.v2;

import com.splitgraph.dto.v2.AiDtosV2.ApproveReceiptRequest;
import com.splitgraph.dto.v2.AiDtosV2.AssistantChatRequest;
import com.splitgraph.dto.v2.AiDtosV2.AssistantChatResponse;
import com.splitgraph.dto.v2.AiDtosV2.ReceiptScanResponse;
import com.splitgraph.dto.v2.ExpenseDtosV2.ExpenseV2Response;
import com.splitgraph.security.UserPrincipal;
import com.splitgraph.service.AiIntegrationService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/v2/ai")
@SecurityRequirement(name = "bearerAuth")
public class AiV2Controller {

    private final AiIntegrationService aiIntegrationService;

    public AiV2Controller(AiIntegrationService aiIntegrationService) {
        this.aiIntegrationService = aiIntegrationService;
    }

    @PostMapping(value = "/receipts/scan", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ReceiptScanResponse> scanReceipt(@RequestParam Long groupId,
                                                           @RequestPart("file") MultipartFile file,
                                                           @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(aiIntegrationService.scanReceipt(groupId, file, principal));
    }

    @GetMapping("/receipts/{id}")
    public ResponseEntity<ReceiptScanResponse> getReceipt(@PathVariable Long id,
                                                          @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(aiIntegrationService.getReceipt(id, principal));
    }

    @GetMapping("/groups/{groupId}/receipts")
    public ResponseEntity<List<ReceiptScanResponse>> listGroupReceipts(@PathVariable Long groupId,
                                                                       @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(aiIntegrationService.listGroupReceipts(groupId, principal));
    }

    @PostMapping("/receipts/{id}/approve")
    public ResponseEntity<ExpenseV2Response> approveReceipt(@PathVariable Long id,
                                                            @Valid @RequestBody ApproveReceiptRequest request,
                                                            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(aiIntegrationService.approveReceipt(id, request, principal));
    }

    @PostMapping("/assistant/chat")
    public ResponseEntity<AssistantChatResponse> chat(@Valid @RequestBody AssistantChatRequest request,
                                                      @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(aiIntegrationService.chat(request, principal));
    }
}
