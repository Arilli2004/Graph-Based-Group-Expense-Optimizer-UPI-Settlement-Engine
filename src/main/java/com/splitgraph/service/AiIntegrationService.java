package com.splitgraph.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.splitgraph.config.SplitGraphProperties;
import com.splitgraph.dsa.DebtSimplifierEngine;
import com.splitgraph.dto.v2.AiDtosV2.ApproveReceiptRequest;
import com.splitgraph.dto.v2.AiDtosV2.AssistantChatRequest;
import com.splitgraph.dto.v2.AiDtosV2.AssistantChatResponse;
import com.splitgraph.dto.v2.AiDtosV2.ChatMessageDto;
import com.splitgraph.dto.v2.AiDtosV2.ReceiptItemDto;
import com.splitgraph.dto.v2.AiDtosV2.ReceiptScanResponse;
import com.splitgraph.dto.v2.AnalyticsDtosV2.OverviewAnalyticsResponse;
import com.splitgraph.dto.v2.ExpenseDtosV2.CreateExpenseV2Request;
import com.splitgraph.dto.v2.ExpenseDtosV2.ExpenseV2Response;
import com.splitgraph.exception.BadRequestException;
import com.splitgraph.exception.ResourceNotFoundException;
import com.splitgraph.model.AiConversation;
import com.splitgraph.model.AiMessage;
import com.splitgraph.model.Expense;
import com.splitgraph.model.ExpenseCategory;
import com.splitgraph.model.ExpenseGroup;
import com.splitgraph.model.PaymentStatus;
import com.splitgraph.model.Receipt;
import com.splitgraph.model.ReceiptItem;
import com.splitgraph.model.ReceiptStatus;
import com.splitgraph.model.Settlement;
import com.splitgraph.model.User;
import com.splitgraph.repository.AiConversationRepository;
import com.splitgraph.repository.AiMessageRepository;
import com.splitgraph.repository.ExpenseGroupRepository;
import com.splitgraph.repository.ExpenseRepository;
import com.splitgraph.repository.ReceiptRepository;
import com.splitgraph.repository.SettlementRepository;
import com.splitgraph.repository.UserRepository;
import com.splitgraph.security.GroupAuthorizationService;
import com.splitgraph.security.UserPrincipal;
import com.splitgraph.util.MoneyUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Integrates SplitGraph V2 with the Python FastAPI AI microservice for receipt OCR
 * and authorized tool-grounded financial Q&A.
 */
@Service
public class AiIntegrationService {

    private static final Logger log = LoggerFactory.getLogger(AiIntegrationService.class);
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "image/png", "image/jpeg", "image/jpg", "image/webp", "application/pdf"
    );
    private static final long MAX_FILE_BYTES = 10L * 1024L * 1024L;
    private static final Pattern AMOUNT_FILTER_PATTERN = Pattern.compile("(?:above|over|greater than|>=?|₹|rs\\.?)\\s*(\\d+(?:\\.\\d+)?)", Pattern.CASE_INSENSITIVE);

    private final SplitGraphProperties properties;
    private final ReceiptRepository receiptRepository;
    private final AiConversationRepository conversationRepository;
    private final AiMessageRepository messageRepository;
    private final ExpenseGroupRepository groupRepository;
    private final ExpenseRepository expenseRepository;
    private final SettlementRepository settlementRepository;
    private final UserRepository userRepository;
    private final GroupAuthorizationService authorizationService;
    private final FraudDetectionService fraudDetectionService;
    private final ExpenseServiceV2 expenseServiceV2;
    private final AnalyticsService analyticsService;
    private final DebtSimplifierEngine simplifierEngine;
    private final AuditLogService auditLogService;
    private final ObjectMapper objectMapper;

    public AiIntegrationService(SplitGraphProperties properties,
                                ReceiptRepository receiptRepository,
                                AiConversationRepository conversationRepository,
                                AiMessageRepository messageRepository,
                                ExpenseGroupRepository groupRepository,
                                ExpenseRepository expenseRepository,
                                SettlementRepository settlementRepository,
                                UserRepository userRepository,
                                GroupAuthorizationService authorizationService,
                                FraudDetectionService fraudDetectionService,
                                ExpenseServiceV2 expenseServiceV2,
                                AnalyticsService analyticsService,
                                DebtSimplifierEngine simplifierEngine,
                                AuditLogService auditLogService,
                                ObjectMapper objectMapper) {
        this.properties = properties;
        this.receiptRepository = receiptRepository;
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.groupRepository = groupRepository;
        this.expenseRepository = expenseRepository;
        this.settlementRepository = settlementRepository;
        this.userRepository = userRepository;
        this.authorizationService = authorizationService;
        this.fraudDetectionService = fraudDetectionService;
        this.expenseServiceV2 = expenseServiceV2;
        this.analyticsService = analyticsService;
        this.simplifierEngine = simplifierEngine;
        this.auditLogService = auditLogService;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public ReceiptScanResponse scanReceipt(Long groupId, MultipartFile file, UserPrincipal principal) {
        authorizationService.requireWriteAccess(groupId, principal);
        byte[] bytes = validateAndReadUploadedFile(file);

        String sha256 = sha256Hex(bytes);
        User uploader = userRepository.getReferenceById(principal.getId());
        String filename = file.getOriginalFilename() != null ? file.getOriginalFilename() : "receipt";
        Receipt receipt = new Receipt(groupId, uploader, filename, file.getContentType(), file.getSize(), sha256);
        receipt = receiptRepository.save(receipt);

        fraudDetectionService.evaluateDuplicateReceipt(groupId, receipt.getId(), principal.getId(), sha256);

        List<String> warnings = new ArrayList<>();
        try {
            JsonNode ocrResult = callPythonOcr(filename, file.getContentType(), bytes);
            receipt.setMerchantName(textOrNull(ocrResult, "merchant_name"));
            receipt.setPurchaseDate(textOrNull(ocrResult, "purchase_date"));
            receipt.setSubtotalPaise(longOrNull(ocrResult, "subtotal_paise"));
            receipt.setTaxPaise(longOrNull(ocrResult, "tax_paise"));
            receipt.setTotalPaise(longOrNull(ocrResult, "total_paise"));
            receipt.setOcrConfidence(ocrResult.hasNonNull("ocr_confidence") ? ocrResult.get("ocr_confidence").asDouble() : null);
            receipt.setRawOcrText(textOrNull(ocrResult, "raw_text"));

            if (ocrResult.has("warnings") && ocrResult.get("warnings").isArray()) {
                for (JsonNode w : ocrResult.get("warnings")) {
                    warnings.add(w.asText());
                }
            }

            if (ocrResult.has("items") && ocrResult.get("items").isArray()) {
                for (JsonNode itemNode : ocrResult.get("items")) {
                    String itemName = itemNode.path("name").asText("Item");
                    double qty = itemNode.path("quantity").asDouble(1.0);
                    long unitPaise = itemNode.path("unit_price_paise").asLong(0L);
                    long linePaise = itemNode.path("line_total_paise").asLong(0L);
                    receipt.addItem(new ReceiptItem(receipt, itemName, qty, unitPaise, linePaise));
                }
            }

            validateOcrTotals(receipt, warnings);
            receipt.setStatus(ReceiptStatus.SCANNED);
        } catch (Exception ex) {
            log.warn("OCR extraction fallback for receipt {}: {}", receipt.getId(), ex.getMessage());
            receipt.setStatus(ReceiptStatus.FAILED);
            warnings.add("AI OCR service is currently unavailable or could not extract fields. Enter or verify receipt fields manually before approval.");
        }

        receipt.setValidationWarnings(toJson(warnings));
        receipt = receiptRepository.save(receipt);

        auditLogService.log(principal.getId(), principal.getEmail(), groupId,
                "RECEIPT_SCANNED", "Receipt", String.valueOf(receipt.getId()),
                "Scanned receipt '" + filename + "' (status=" + receipt.getStatus() + ")", null, null);

        return toReceiptDto(receipt);
    }

    @Transactional(readOnly = true)
    public ReceiptScanResponse getReceipt(Long receiptId, UserPrincipal principal) {
        Receipt receipt = receiptRepository.findWithItemsById(receiptId)
                .orElseThrow(() -> new ResourceNotFoundException("Receipt not found: " + receiptId));
        authorizationService.requireMembership(receipt.getGroupId(), principal);
        return toReceiptDto(receipt);
    }

    @Transactional(readOnly = true)
    public List<ReceiptScanResponse> listGroupReceipts(Long groupId, UserPrincipal principal) {
        authorizationService.requireMembership(groupId, principal);
        return receiptRepository.findByGroupIdOrderByCreatedAtDesc(groupId).stream()
                .map(this::toReceiptDto)
                .toList();
    }

    @Transactional
    public ExpenseV2Response approveReceipt(Long receiptId, ApproveReceiptRequest request, UserPrincipal principal) {
        Receipt receipt = receiptRepository.findWithItemsById(receiptId)
                .orElseThrow(() -> new ResourceNotFoundException("Receipt not found: " + receiptId));
        authorizationService.requireWriteAccess(receipt.getGroupId(), principal);

        if (receipt.getStatus() == ReceiptStatus.APPROVED && receipt.getApprovedExpenseId() != null) {
            throw new BadRequestException("Receipt has already been approved into expense #" + receipt.getApprovedExpenseId());
        }
        if (receipt.getStatus() == ReceiptStatus.REJECTED) {
            throw new BadRequestException("Rejected receipt cannot be approved");
        }

        CreateExpenseV2Request expenseReq = new CreateExpenseV2Request(
                request.description(),
                request.amountPaise(),
                null,
                request.paidByUserId(),
                request.splitType(),
                request.category() != null ? request.category() : ExpenseCategory.GROCERIES,
                "Approved from receipt #" + receipt.getId()
                        + (receipt.getMerchantName() != null ? " (" + receipt.getMerchantName() + ")" : ""),
                request.participantUserIds(),
                request.exactSplitsPaise()
        );

        ExpenseV2Response created = expenseServiceV2.createExpense(receipt.getGroupId(), expenseReq, principal);
        Expense savedExpense = expenseRepository.findById(created.id()).orElseThrow();
        savedExpense.setReceiptId(receipt.getId());
        expenseRepository.save(savedExpense);

        receipt.setStatus(ReceiptStatus.APPROVED);
        receipt.setApprovedExpenseId(created.id());
        receiptRepository.save(receipt);

        auditLogService.log(principal.getId(), principal.getEmail(), receipt.getGroupId(),
                "RECEIPT_APPROVED", "Receipt", String.valueOf(receipt.getId()),
                "Approved receipt into expense #" + created.id(), null, null);

        return expenseServiceV2.toDto(savedExpense);
    }

    @Transactional
    public AssistantChatResponse chat(AssistantChatRequest request, UserPrincipal principal) {
        authorizationService.requireMembership(request.groupId(), principal);
        ExpenseGroup group = groupRepository.findByIdWithMembers(request.groupId())
                .orElseThrow(() -> new ResourceNotFoundException("Group not found: " + request.groupId()));

        AiConversation conversation;
        if (request.conversationId() != null) {
            conversation = conversationRepository.findByIdAndUserId(request.conversationId(), principal.getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Conversation not found"));
        } else {
            String title = request.question().length() > 60
                    ? request.question().substring(0, 57) + "..."
                    : request.question();
            conversation = conversationRepository.save(new AiConversation(group.getId(), principal.getId(), title));
        }

        messageRepository.save(new AiMessage(conversation, "USER", request.question().trim(), null, null));

        // Execute strictly authorized deterministic Java tools scoped ONLY to this groupId
        ToolContextResult toolContext = executeAuthorizedTools(group, principal, request.question());

        String answer;
        String providerMode = "DETERMINISTIC_VERIFIED";
        try {
            JsonNode llmReply = callPythonAssistant(request.question(), group.getGroupName(), toolContext.verifiedData());
            if (llmReply != null && llmReply.hasNonNull("answer")) {
                answer = llmReply.get("answer").asText();
                providerMode = llmReply.path("provider_mode").asText("LLM_FASTAPI");
            } else {
                answer = buildDeterministicAnswer(request.question(), group, toolContext);
            }
        } catch (Exception ex) {
            answer = buildDeterministicAnswer(request.question(), group, toolContext);
        }

        messageRepository.save(new AiMessage(
                conversation,
                "ASSISTANT",
                answer,
                toJson(toolContext.verifiedData()),
                String.join(",", toolContext.toolsUsed())
        ));
        conversation.touch();
        conversationRepository.save(conversation);

        List<ChatMessageDto> history = messageRepository.findByConversationIdOrderByCreatedAtAsc(conversation.getId())
                .stream()
                .map(m -> new ChatMessageDto(m.getId(), m.getRole(), m.getContent(),
                        m.getStructuredDataJson(), m.getToolsUsed(), m.getCreatedAt()))
                .toList();

        return new AssistantChatResponse(
                conversation.getId(),
                group.getId(),
                answer,
                toolContext.toolsUsed(),
                toolContext.verifiedData(),
                providerMode,
                history
        );
    }

    private record ToolContextResult(List<String> toolsUsed, Map<String, Object> verifiedData) {
    }

    private ToolContextResult executeAuthorizedTools(ExpenseGroup group, UserPrincipal principal, String question) {
        List<String> tools = new ArrayList<>();
        Map<String, Object> data = new LinkedHashMap<>();

        List<Expense> expenses = expenseRepository.findByGroupIdWithDetails(group.getId());
        List<Settlement> confirmed = settlementRepository.findByGroupIdAndStatusWithUsers(group.getId(), PaymentStatus.CONFIRMED);
        Map<User, Long> balancesPaise = simplifierEngine.computeNetBalancesPaise(group.getMembers(), expenses, confirmed);
        OverviewAnalyticsResponse analytics = analyticsService.getGroupAnalytics(group.getId(), null, null);
        var optResult = simplifierEngine.optimizeV2(
                group.getMembers(), expenses, confirmed, com.splitgraph.model.SettlementStrategyType.GREEDY, false);
        List<com.splitgraph.dto.TransactionDto> activeTransactions = optResult.transfers().stream()
                .map(tx -> new com.splitgraph.dto.TransactionDto(
                        com.splitgraph.dto.UserDto.from(tx.from()),
                        com.splitgraph.dto.UserDto.from(tx.to()),
                        MoneyUtils.paiseToRupees(tx.amountPaise()),
                        simplifierEngine.generateUpiDeepLink(tx.to(), tx.amountPaise(), null)))
                .toList();

        tools.add("compute_net_balances");
        List<Map<String, Object>> balanceRows = balancesPaise.entrySet().stream()
                .map(e -> Map.<String, Object>of(
                        "userId", e.getKey().getId(),
                        "name", e.getKey().getName(),
                        "netBalancePaise", e.getValue(),
                        "netBalanceInr", MoneyUtils.formatInr(e.getValue())
                ))
                .toList();
        data.put("netBalances", balanceRows);

        tools.add("get_group_analytics");
        data.put("totalSpendInr", MoneyUtils.formatInr(analytics.totalSpendPaise()));
        data.put("totalSpendPaise", analytics.totalSpendPaise());
        data.put("expenseCount", analytics.expenseCount());
        data.put("highestSpender", analytics.highestSpenderName());
        data.put("topCategory", analytics.topCategory());
        data.put("monthlyTrends", analytics.monthlyTrends());

        tools.add("get_settlement_plan");
        data.put("simplifiedTransactions", activeTransactions);
        data.put("detectedCycles", optResult.detectedCycles());

        Matcher matcher = AMOUNT_FILTER_PATTERN.matcher(question);
        if (matcher.find()) {
            double thresholdRupees = Double.parseDouble(matcher.group(1));
            long thresholdPaise = MoneyUtils.rupeesToPaise(thresholdRupees);
            tools.add("filter_expenses_above_threshold");
            List<Map<String, Object>> matching = expenses.stream()
                    .filter(e -> e.getAmountPaise() > thresholdPaise)
                    .map(e -> Map.<String, Object>of(
                            "id", e.getId(),
                            "description", e.getDescription(),
                            "amountInr", MoneyUtils.formatInr(e.getAmountPaise()),
                            "paidBy", e.getPaidBy().getName(),
                            "category", e.getCategory().name()
                    ))
                    .toList();
            data.put("expensesAboveThreshold", matching);
            data.put("thresholdInr", MoneyUtils.formatInr(thresholdPaise));
        }

        // Who owes the authenticated user the most
        long myNet = balancesPaise.entrySet().stream()
                .filter(e -> e.getKey().getId().equals(principal.getId()))
                .mapToLong(Map.Entry::getValue)
                .findFirst()
                .orElse(0L);
        data.put("currentUserNetPaise", myNet);
        data.put("currentUserNetInr", MoneyUtils.formatInr(myNet));

        return new ToolContextResult(tools, data);
    }

    private String buildDeterministicAnswer(String question, ExpenseGroup group, ToolContextResult ctx) {
        String q = question.toLowerCase(Locale.ROOT);
        Map<String, Object> data = ctx.verifiedData();

        if (q.contains("above") || q.contains("over") || q.contains("greater")) {
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> matches = (List<Map<String, Object>>) data.getOrDefault("expensesAboveThreshold", List.of());
            if (matches.isEmpty()) {
                return "No expenses in " + group.getGroupName() + " exceed the specified amount.";
            }
            String list = matches.stream()
                    .map(m -> "- " + m.get("description") + ": " + m.get("amountInr") + " (paid by " + m.get("paidBy") + ")")
                    .reduce((a, b) -> a + "\n" + b)
                    .orElse("");
            return "Expenses matching your filter in **" + group.getGroupName() + "**:\n" + list;
        }

        if (q.contains("summary") || q.contains("settle")) {
            @SuppressWarnings("unchecked")
            List<?> txs = (List<?>) data.getOrDefault("simplifiedTransactions", List.of());
            return "In **" + group.getGroupName() + "**, total group spend is **"
                    + data.get("totalSpendInr") + "** across " + data.get("expenseCount")
                    + " expense(s). The optimizer minimized settlements into **" + txs.size()
                    + " transfer(s)**. Your personal net balance is **" + data.get("currentUserNetInr") + "**.";
        }

        if (q.contains("who owes") || q.contains("highest") || q.contains("balance")) {
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> rows = (List<Map<String, Object>>) data.getOrDefault("netBalances", List.of());
            String summary = rows.stream()
                    .map(r -> r.get("name") + ": " + r.get("netBalanceInr"))
                    .reduce((a, b) -> a + ", " + b)
                    .orElse("No members");
            return "**Verified Group Balances (" + group.getGroupName() + "):** " + summary
                    + ". Your net position is **" + data.get("currentUserNetInr") + "**.";
        }

        return "**" + group.getGroupName() + " Financial Snapshot:** Total Spend = **"
                + data.get("totalSpendInr") + "** (" + data.get("expenseCount") + " expenses). "
                + "Top category: **" + data.get("topCategory") + "**, Highest spender: **"
                + data.get("highestSpender") + "**. Your net balance: **" + data.get("currentUserNetInr") + "**.";
    }

    private JsonNode callPythonOcr(String filename, String contentType, byte[] bytes) throws Exception {
        RestTemplate rt = buildRestTemplate();
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        headers.set("X-Internal-Token", properties.getAi().getInternalToken());

        ByteArrayResource resource = new ByteArrayResource(bytes) {
            @Override
            public String getFilename() {
                return filename;
            }
        };
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", resource);
        body.add("content_type", contentType);

        ResponseEntity<String> resp = rt.postForEntity(
                properties.getAi().getBaseUrl() + "/ocr/scan",
                new HttpEntity<>(body, headers),
                String.class
        );
        return objectMapper.readTree(resp.getBody());
    }

    private JsonNode callPythonAssistant(String question, String groupName, Map<String, Object> verifiedData) throws Exception {
        RestTemplate rt = buildRestTemplate();
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Internal-Token", properties.getAi().getInternalToken());

        Map<String, Object> payload = Map.of(
                "question", question,
                "group_name", groupName,
                "verified_context", verifiedData
        );

        ResponseEntity<String> resp = rt.postForEntity(
                properties.getAi().getBaseUrl() + "/assistant/chat",
                new HttpEntity<>(payload, headers),
                String.class
        );
        return objectMapper.readTree(resp.getBody());
    }

    private RestTemplate buildRestTemplate() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        int timeoutMs = (int) Duration.ofSeconds(properties.getAi().getTimeoutSeconds()).toMillis();
        factory.setConnectTimeout(Math.min(timeoutMs, 5000));
        factory.setReadTimeout(timeoutMs);
        return new RestTemplate(factory);
    }

    private byte[] validateAndReadUploadedFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Receipt file is required");
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            throw new BadRequestException("Receipt file must be 10 MB or smaller");
        }
        String ct = file.getContentType() != null ? file.getContentType().toLowerCase(Locale.ROOT) : "";
        if (!ALLOWED_CONTENT_TYPES.contains(ct)) {
            throw new BadRequestException("Unsupported file type '" + ct + "'. Allowed: PNG, JPG, WEBP, PDF");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (Exception e) {
            throw new BadRequestException("Unable to read uploaded receipt file");
        }
        if (!matchesMagicBytes(ct, bytes)) {
            throw new BadRequestException("File content signature does not match declared MIME type '" + ct + "'");
        }
        return bytes;
    }

    private boolean matchesMagicBytes(String contentType, byte[] bytes) {
        if (bytes.length < 4) {
            return false;
        }
        if ("application/pdf".equals(contentType)) {
            return bytes[0] == '%' && bytes[1] == 'P' && bytes[2] == 'D' && bytes[3] == 'F';
        }
        if ("image/png".equals(contentType)) {
            return (bytes[0] & 0xFF) == 0x89 && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G';
        }
        if ("image/jpeg".equals(contentType) || "image/jpg".equals(contentType)) {
            return (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF;
        }
        if ("image/webp".equals(contentType)) {
            return bytes.length >= 12
                    && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                    && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P';
        }
        return false;
    }

    private void validateOcrTotals(Receipt receipt, List<String> warnings) {
        if (receipt.getTotalPaise() == null || receipt.getTotalPaise() <= 0L) {
            warnings.add("Total amount could not be reliably extracted; please enter it manually.");
        }
        if (receipt.getSubtotalPaise() != null && receipt.getTaxPaise() != null && receipt.getTotalPaise() != null) {
            long sum = receipt.getSubtotalPaise() + receipt.getTaxPaise();
            if (Math.abs(sum - receipt.getTotalPaise()) > 200L) {
                warnings.add("Subtotal + Tax does not match extracted Total; verify before approving.");
            }
        }
        if (receipt.getOcrConfidence() != null && receipt.getOcrConfidence() < 0.7) {
            warnings.add("Low OCR confidence (" + Math.round(receipt.getOcrConfidence() * 100) + "%); review carefully.");
        }
    }

    private ReceiptScanResponse toReceiptDto(Receipt r) {
        List<String> warnings = List.of();
        try {
            if (r.getValidationWarnings() != null) {
                warnings = objectMapper.readValue(r.getValidationWarnings(), new TypeReference<>() {});
            }
        } catch (Exception ignored) {
        }
        List<ReceiptItemDto> items = r.getItems().stream()
                .map(i -> new ReceiptItemDto(i.getId(), i.getItemName(), i.getQuantity(),
                        i.getUnitPricePaise(), i.getLineTotalPaise()))
                .toList();
        return new ReceiptScanResponse(
                r.getId(), r.getGroupId(), r.getUploadedBy().getId(), r.getOriginalFilename(),
                r.getMerchantName(), r.getPurchaseDate(), r.getSubtotalPaise(), r.getTaxPaise(),
                r.getTotalPaise(), r.getOcrConfidence(), r.getStatus(), warnings, items,
                r.getApprovedExpenseId(), r.getCreatedAt()
        );
    }

    private String sha256Hex(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private String textOrNull(JsonNode node, String field) {
        return node.hasNonNull(field) ? node.get(field).asText() : null;
    }

    private Long longOrNull(JsonNode node, String field) {
        return node.hasNonNull(field) ? node.get(field).asLong() : null;
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            return "{}";
        }
    }
}
