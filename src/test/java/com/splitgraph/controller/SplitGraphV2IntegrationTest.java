package com.splitgraph.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.splitgraph.config.SplitGraphProperties;
import com.splitgraph.repository.AuditLogRepository;
import com.splitgraph.repository.FraudEventRepository;
import com.splitgraph.repository.NotificationRepository;
import com.splitgraph.repository.PaymentRepository;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.messaging.support.ExecutorSubscribableChannel;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class SplitGraphV2IntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private FraudEventRepository fraudEventRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private SplitGraphProperties properties;

    @Autowired
    private ExecutorSubscribableChannel clientInboundChannel;

    @Test
    @DisplayName("Enforces authentication, expired tokens, logout revocation, RBAC, and group authorization")
    void enforcesAuthExpiredTokensLogoutRevocationAndAuthorization() throws Exception {
        mockMvc.perform(get("/api/v2/groups"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code", is("UNAUTHORIZED")));

        // Expired JWT must be rejected
        String expiredJwt = Jwts.builder()
                .issuer("splitgraph-v2")
                .subject("rahul.sharma@college.edu")
                .issuedAt(Date.from(Instant.now().minusSeconds(3600)))
                .expiration(Date.from(Instant.now().minusSeconds(60)))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(properties.getSecurity().getJwtSecret())))
                .compact();

        mockMvc.perform(get("/api/v2/groups")
                        .header("Authorization", "Bearer " + expiredJwt))
                .andExpect(status().isUnauthorized());

        // Register an outsider user
        MvcResult regRes = mockMvc.perform(post("/api/v2/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Outsider\",\"email\":\"outsider@test.com\",\"upiId\":\"outsider@okaxis\",\"password\":\"Secret@123\"}"))
                .andExpect(status().isCreated())
                .andReturn();

        String outsiderToken = objectMapper.readTree(regRes.getResponse().getContentAsString())
                .get("accessToken").asText();

        // Outsider cannot access Hostel Room 304 (groupId=1)
        mockMvc.perform(get("/api/v2/groups/1")
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code", is("ACCESS_DENIED")));

        // Verify unauthorized attempt persisted in AuditLog even though 403 was thrown
        assertTrue(auditLogRepository.findByGroupIdOrderByCreatedAtDesc(1L, PageRequest.of(0, 20))
                .getContent().stream().anyMatch(a -> "UNAUTHORIZED_GROUP_ACCESS".equals(a.getAction())));

        // Outsider cannot query AI assistant for Hostel Room 304
        mockMvc.perform(post("/api/v2/ai/assistant/chat")
                        .header("Authorization", "Bearer " + outsiderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"groupId\":1,\"question\":\"Who owes the most?\"}"))
                .andExpect(status().isForbidden());

        // Logout immediately revokes the access token too
        mockMvc.perform(post("/api/v2/auth/logout")
                        .header("Authorization", "Bearer " + outsiderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v2/auth/me")
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Validates WebSocket STOMP JWT authentication and group topic subscription authorization")
    void enforcesWebSocketAuthorization() throws Exception {
        String rahulToken = loginAs("rahul.sharma@college.edu", "SplitGraph@2026");

        // Register a non-member
        MvcResult regRes = mockMvc.perform(post("/api/v2/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"WsOutsider\",\"email\":\"wsoutsider@test.com\",\"upiId\":\"wsoutsider@okaxis\",\"password\":\"Secret@123\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String outsiderToken = objectMapper.readTree(regRes.getResponse().getContentAsString()).get("accessToken").asText();

        // Missing token on CONNECT -> rejected
        StompHeaderAccessor noAuthAcc = StompHeaderAccessor.create(StompCommand.CONNECT);
        noAuthAcc.setLeaveMutable(true);
        Message<byte[]> noAuthMsg = MessageBuilder.createMessage(new byte[0], noAuthAcc.getMessageHeaders());
        assertThrows(Exception.class, () -> invokeInboundInterceptors(noAuthMsg));

        // Valid member CONNECT + SUBSCRIBE to group 1 -> succeeds
        StompHeaderAccessor rahulAcc = StompHeaderAccessor.create(StompCommand.CONNECT);
        rahulAcc.addNativeHeader("Authorization", "Bearer " + rahulToken);
        rahulAcc.setLeaveMutable(true);
        Message<?> rahulConnect = invokeInboundInterceptors(
                MessageBuilder.createMessage(new byte[0], rahulAcc.getMessageHeaders()));

        StompHeaderAccessor rahulSub = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        rahulSub.setDestination("/topic/groups/1");
        rahulSub.setUser(StompHeaderAccessor.wrap(rahulConnect).getUser());
        invokeInboundInterceptors(MessageBuilder.createMessage(new byte[0], rahulSub.getMessageHeaders()));

        // Non-member SUBSCRIBE to group 1 -> rejected
        StompHeaderAccessor outAcc = StompHeaderAccessor.create(StompCommand.CONNECT);
        outAcc.addNativeHeader("Authorization", "Bearer " + outsiderToken);
        outAcc.setLeaveMutable(true);
        Message<?> outConnect = invokeInboundInterceptors(
                MessageBuilder.createMessage(new byte[0], outAcc.getMessageHeaders()));

        StompHeaderAccessor outSub = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        outSub.setDestination("/topic/groups/1");
        outSub.setUser(StompHeaderAccessor.wrap(outConnect).getUser());
        assertThrows(Exception.class, () ->
                invokeInboundInterceptors(MessageBuilder.createMessage(new byte[0], outSub.getMessageHeaders())));
    }

    @Test
    @DisplayName("Blocks spoofed file uploads and enforces VIEWER read-only RBAC and non-self-confirmation")
    void enforcesFileMagicBytesViewerRbacAndPaymentConfirmSecurity() throws Exception {
        String rahulToken = loginAs("rahul.sharma@college.edu", "SplitGraph@2026");
        String vikramToken = loginAs("vikram.patel@college.edu", "SplitGraph@2026");

        // Spoofed executable disguised as PNG must be rejected by magic-byte check
        MockMultipartFile spoofedFile = new MockMultipartFile(
                "file", "evil.png", "image/png",
                "<html><script>alert(1)</script></html>".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/v2/ai/receipts/scan?groupId=1")
                        .file(spoofedFile)
                        .header("Authorization", "Bearer " + rahulToken))
                .andExpect(status().isBadRequest());

        // Valid minimal PNG magic bytes upload succeeds gracefully (into manual-review/scanned state)
        byte[] validPngHeader = new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 1};
        MockMultipartFile validPng = new MockMultipartFile("file", "bill.png", "image/png", validPngHeader);
        mockMvc.perform(multipart("/api/v2/ai/receipts/scan?groupId=1")
                        .file(validPng)
                        .header("Authorization", "Bearer " + rahulToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.originalFilename", is("bill.png")));

        // Create group where Rahul is OWNER and Vikram is VIEWER
        MvcResult grpRes = mockMvc.perform(post("/api/v2/groups")
                        .header("Authorization", "Bearer " + rahulToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"groupName\":\"Security Audit Group\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long groupId = objectMapper.readTree(grpRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(post("/api/v2/groups/" + groupId + "/members")
                        .header("Authorization", "Bearer " + rahulToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Vikram Patel\",\"email\":\"vikram.patel@college.edu\",\"upiId\":\"vikram@oksbi\",\"role\":\"VIEWER\"}"))
                .andExpect(status().isCreated());

        // VIEWER cannot create expense
        mockMvc.perform(post("/api/v2/groups/" + groupId + "/expenses")
                        .header("Authorization", "Bearer " + vikramToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"Blocked\",\"amountPaise\":5000,\"paidByUserId\":1,\"splitType\":\"EQUAL\"}"))
                .andExpect(status().isForbidden());

        // Vikram pays? No: Rahul owes Vikram -> Rahul (OWNER & payer) CANNOT self-confirm payment to Vikram!
        mockMvc.perform(post("/api/v2/groups/" + groupId + "/expenses")
                        .header("Authorization", "Bearer " + rahulToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"Lunch\",\"amountPaise\":10000,\"paidByUserId\":4,\"splitType\":\"EQUAL\"}"))
                .andExpect(status().isCreated());

        MvcResult optRes = mockMvc.perform(post("/api/v2/groups/" + groupId + "/optimization/run")
                        .header("Authorization", "Bearer " + rahulToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"strategy\":\"GREEDY\",\"persistPlan\":true}"))
                .andExpect(status().isOk())
                .andReturn();

        long settlementId = objectMapper.readTree(optRes.getResponse().getContentAsString())
                .get("settlements").get(0).get("settlementId").asLong();

        mockMvc.perform(post("/api/v2/settlements/" + settlementId + "/report")
                        .header("Authorization", "Bearer " + rahulToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentReference\":\"UTR_SELF_CONF_TEST\",\"idempotencyKey\":\"self-1\"}"))
                .andExpect(status().isOk());

        // Payer Rahul (even though OWNER) must get 403 when trying to self-confirm!
        mockMvc.perform(post("/api/v2/settlements/" + settlementId + "/confirm")
                        .header("Authorization", "Bearer " + rahulToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idempotencyKey\":\"self-conf-1\"}"))
                .andExpect(status().isForbidden());

        // Receiver Vikram confirms successfully
        mockMvc.perform(post("/api/v2/settlements/" + settlementId + "/confirm")
                        .header("Authorization", "Bearer " + vikramToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idempotencyKey\":\"vik-conf-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("CONFIRMED")));

        // After confirmation, re-optimizing group yields 0 remaining settlements!
        mockMvc.perform(get("/api/v2/groups/" + groupId + "/optimization/graph")
                        .header("Authorization", "Bearer " + rahulToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.minimizedCount", is(0)));
    }

    @Test
    @DisplayName("Executes integer-paise expense CRUD, What-If simulation isolation, duplicate UTR fraud logging, and payment lifecycle")
    void endToEndV2FinancialAndPaymentLifecycle() throws Exception {
        String rahulToken = loginAs("rahul.sharma@college.edu", "SplitGraph@2026");
        String ananyaToken = loginAs("ananya.iyer@college.edu", "SplitGraph@2026");
        String karthikToken = loginAs("karthik.nair@college.edu", "SplitGraph@2026");

        MvcResult grpRes = mockMvc.perform(post("/api/v2/groups")
                        .header("Authorization", "Bearer " + rahulToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"groupName\":\"V2 FinOps Squad\",\"description\":\"Testing paise core\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long groupId = objectMapper.readTree(grpRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(post("/api/v2/groups/" + groupId + "/members")
                        .header("Authorization", "Bearer " + rahulToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ananya Iyer\",\"email\":\"ananya.iyer@college.edu\",\"upiId\":\"ananya@ybl\",\"role\":\"MEMBER\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/v2/groups/" + groupId + "/members")
                        .header("Authorization", "Bearer " + rahulToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Karthik Nair\",\"email\":\"karthik.nair@college.edu\",\"upiId\":\"karthik@okicici\",\"role\":\"MEMBER\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v2/groups/" + groupId + "/expenses")
                        .header("Authorization", "Bearer " + rahulToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"Team Chai\",\"amountPaise\":10000,\"paidByUserId\":2,\"splitType\":\"EQUAL\",\"category\":\"FOOD\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amountPaise", is(10000)));

        // Duplicate expense triggers fraud anomaly event
        mockMvc.perform(post("/api/v2/groups/" + groupId + "/expenses")
                        .header("Authorization", "Bearer " + rahulToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"Team Chai\",\"amountPaise\":10000,\"paidByUserId\":2,\"splitType\":\"EQUAL\",\"category\":\"FOOD\"}"))
                .andExpect(status().isCreated());
        assertTrue(fraudEventRepository.findByGroupIdOrderByCreatedAtDesc(groupId).size() >= 1);

        // What-If simulation must NOT persist changes
        long beforeCount = objectMapper.readTree(
                mockMvc.perform(get("/api/v2/groups/" + groupId)
                                .header("Authorization", "Bearer " + rahulToken))
                        .andReturn().getResponse().getContentAsString()
        ).get("expenseCount").asLong();

        mockMvc.perform(post("/api/v2/groups/" + groupId + "/optimization/simulate")
                        .header("Authorization", "Bearer " + rahulToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"strategy\":\"EXACT\",\"addedExpenses\":[{\"description\":\"Temp Flight\",\"amountPaise\":90000,\"paidByUserId\":1,\"splitType\":\"EQUAL\"}]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.simulated.minimizedTransferCount", greaterThanOrEqualTo(1)));

        long afterCount = objectMapper.readTree(
                mockMvc.perform(get("/api/v2/groups/" + groupId)
                                .header("Authorization", "Bearer " + rahulToken))
                        .andReturn().getResponse().getContentAsString()
        ).get("expenseCount").asLong();
        assertEquals(beforeCount, afterCount, "Simulation must not mutate persisted expenses");

        MvcResult optRes = mockMvc.perform(post("/api/v2/groups/" + groupId + "/optimization/run")
                        .header("Authorization", "Bearer " + rahulToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"strategy\":\"EXACT\",\"persistPlan\":true,\"includeBenchmarks\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.settlements", hasSize(2)))
                .andReturn();

        JsonNode settlementsNode = objectMapper.readTree(optRes.getResponse().getContentAsString()).get("settlements");
        JsonNode ananyaSettlement = settlementsNode.get(0).get("from").get("id").asLong() == 3
                ? settlementsNode.get(0) : settlementsNode.get(1);
        JsonNode rahulSettlement = settlementsNode.get(0).get("from").get("id").asLong() == 1
                ? settlementsNode.get(0) : settlementsNode.get(1);
        long settlementId = ananyaSettlement.get("settlementId").asLong();
        long secondSettlementId = rahulSettlement.get("settlementId").asLong();

        mockMvc.perform(post("/api/v2/settlements/" + settlementId + "/initiate")
                        .header("Authorization", "Bearer " + ananyaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idempotencyKey\":\"init-key-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("INITIATED")));

        mockMvc.perform(post("/api/v2/settlements/" + settlementId + "/report")
                        .header("Authorization", "Bearer " + ananyaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentReference\":\"UTR99887766\",\"idempotencyKey\":\"rep-key-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("PAYMENT_REPORTED")));

        // Duplicate UTR reported on another settlement -> 409 AND persisted FraudEvent (REQUIRES_NEW)
        mockMvc.perform(post("/api/v2/settlements/" + secondSettlementId + "/report")
                        .header("Authorization", "Bearer " + rahulToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentReference\":\"UTR99887766\",\"idempotencyKey\":\"rep-key-dup\"}"))
                .andExpect(status().isConflict());
        assertTrue(fraudEventRepository.findByGroupIdOrderByCreatedAtDesc(groupId).stream()
                .anyMatch(f -> "REPEATED_PAYMENT_REFERENCE".equals(f.getEventType())));

        mockMvc.perform(post("/api/v2/settlements/" + settlementId + "/confirm")
                        .header("Authorization", "Bearer " + karthikToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idempotencyKey\":\"conf-key-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("CONFIRMED")));

        mockMvc.perform(post("/api/v2/settlements/" + settlementId + "/dispute")
                        .header("Authorization", "Bearer " + ananyaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Late dispute\",\"idempotencyKey\":\"disp-key-1\"}"))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/v2/analytics/groups/" + groupId + "/overview")
                        .header("Authorization", "Bearer " + rahulToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSpendPaise", is(20000)));

        mockMvc.perform(post("/api/v2/ai/assistant/chat")
                        .header("Authorization", "Bearer " + rahulToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"groupId\":" + groupId + ",\"question\":\"Generate a settlement summary\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.toolsUsed", hasSize(greaterThanOrEqualTo(2))));
    }

    @Test
    @DisplayName("RateLimitingFilter enforces 60 req/min limit on auth endpoints with HTTP 429")
    void authRateLimitingReturns429WhenQuotaExceeded() throws Exception {
        String isolatedIp = "198.51.100.42";
        for (int i = 0; i < 60; i++) {
            mockMvc.perform(post("/api/v2/auth/login")
                            .header("X-Forwarded-For", isolatedIp)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"ratelimit-probe@example.com\",\"password\":\"WrongPass123\"}"))
                    .andExpect(status().isUnauthorized());
        }

        mockMvc.perform(post("/api/v2/auth/login")
                        .header("X-Forwarded-For", isolatedIp)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ratelimit-probe@example.com\",\"password\":\"WrongPass123\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code", is("RATE_LIMIT_EXCEEDED")));
    }

    @Test
    @DisplayName("Refresh token rotation invalidates prior refresh tokens and blocks replay")
    void enforcesRefreshTokenRotationAndReuseDetection() throws Exception {
        MvcResult loginRes = mockMvc.perform(post("/api/v2/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"karthik.nair@college.edu\",\"password\":\"SplitGraph@2026\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String refresh1 = objectMapper.readTree(loginRes.getResponse().getContentAsString()).get("refreshToken").asText();

        MvcResult rotateRes = mockMvc.perform(post("/api/v2/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh1 + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String refresh2 = objectMapper.readTree(rotateRes.getResponse().getContentAsString()).get("refreshToken").asText();

        // Replaying old refresh1 must fail (401) AND revoke active tokens for that user
        mockMvc.perform(post("/api/v2/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh1 + "\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v2/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh2 + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Handles concurrent expense submissions, dual STOMP sessions, and pessimistic locking on settlement confirm")
    void handlesConcurrentExpensesAndConcurrentConfirmationsCleanly() throws Exception {
        MvcResult regOwner = mockMvc.perform(post("/api/v2/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Conc Owner\",\"email\":\"conc.owner@test.com\",\"upiId\":\"concowner@okaxis\",\"password\":\"StrongPass@2026\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String ownerToken = objectMapper.readTree(regOwner.getResponse().getContentAsString()).get("accessToken").asText();
        long ownerId = objectMapper.readTree(regOwner.getResponse().getContentAsString()).get("user").get("id").asLong();

        MvcResult regPayer = mockMvc.perform(post("/api/v2/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Conc Payer\",\"email\":\"conc.payer@test.com\",\"upiId\":\"concpayer@okicici\",\"password\":\"StrongPass@2026\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String payerToken = objectMapper.readTree(regPayer.getResponse().getContentAsString()).get("accessToken").asText();
        long payerId = objectMapper.readTree(regPayer.getResponse().getContentAsString()).get("user").get("id").asLong();

        MvcResult grpRes = mockMvc.perform(post("/api/v2/groups")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"groupName\":\"Concurrency Stress Group\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long groupId = objectMapper.readTree(grpRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(post("/api/v2/groups/" + groupId + "/members")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Conc Payer\",\"email\":\"conc.payer@test.com\",\"upiId\":\"concpayer@okicici\",\"role\":\"MEMBER\"}"))
                .andExpect(status().isCreated());

        // Verify two simultaneous authenticated STOMP sessions subscribe cleanly to the new group topic
        for (String tok : List.of(ownerToken, payerToken)) {
            StompHeaderAccessor acc = StompHeaderAccessor.create(StompCommand.CONNECT);
            acc.addNativeHeader("Authorization", "Bearer " + tok);
            acc.setLeaveMutable(true);
            Message<?> conn = invokeInboundInterceptors(MessageBuilder.createMessage(new byte[0], acc.getMessageHeaders()));
            StompHeaderAccessor sub = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
            sub.setDestination("/topic/groups/" + groupId);
            sub.setUser(StompHeaderAccessor.wrap(conn).getUser());
            invokeInboundInterceptors(MessageBuilder.createMessage(new byte[0], sub.getMessageHeaders()));
        }

        // Submit 6 concurrent expense POSTs under CountDownLatch
        ExecutorService pool = Executors.newFixedThreadPool(6);
        try {
            CountDownLatch ready = new CountDownLatch(6);
            CountDownLatch go = new CountDownLatch(1);
            List<Future<Integer>> expFutures = new ArrayList<>();
            long t0 = System.nanoTime();
            for (int i = 0; i < 6; i++) {
                final int idx = i;
                Callable<Integer> task = () -> {
                    ready.countDown();
                    go.await();
                    return mockMvc.perform(post("/api/v2/groups/" + groupId + "/expenses")
                                    .header("Authorization", "Bearer " + ownerToken)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"description\":\"Conc Exp " + idx + "\",\"amountPaise\":20000,\"paidByUserId\":" + ownerId + ",\"splitType\":\"EQUAL\"}"))
                            .andReturn().getResponse().getStatus();
                };
                expFutures.add(pool.submit(task));
            }
            ready.await();
            go.countDown();
            for (Future<Integer> f : expFutures) {
                assertEquals(201, f.get());
            }
            double expMs = (System.nanoTime() - t0) / 1_000_000.0;
            System.out.printf("[PERF] 6 concurrent expense POSTs completed in %.2f ms%n", expMs);

            // Payer should have persisted notifications from broadcasts
            assertTrue(notificationRepository.findTop30ByUserIdOrderByCreatedAtDesc(payerId).size() >= 6);

            MvcResult optRes = mockMvc.perform(post("/api/v2/groups/" + groupId + "/optimization/run")
                            .header("Authorization", "Bearer " + ownerToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"strategy\":\"EXACT\",\"persistPlan\":true,\"includeBenchmarks\":false}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.settlements", hasSize(1)))
                    .andReturn();
            long settlementId = objectMapper.readTree(optRes.getResponse().getContentAsString())
                    .get("settlements").get(0).get("settlementId").asLong();

            mockMvc.perform(post("/api/v2/settlements/" + settlementId + "/report")
                            .header("Authorization", "Bearer " + payerToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"paymentReference\":\"CONCUTR2026\",\"idempotencyKey\":\"conc-rep-1\"}"))
                    .andExpect(status().isOk());

            // 4 concurrent confirmation attempts with distinct idempotency keys -> exactly 1 succeeds (200), 3 get 409 Conflict
            CountDownLatch cReady = new CountDownLatch(4);
            CountDownLatch cGo = new CountDownLatch(1);
            List<Future<Integer>> confFutures = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                final int idx = i;
                Callable<Integer> cTask = () -> {
                    cReady.countDown();
                    cGo.await();
                    return mockMvc.perform(post("/api/v2/settlements/" + settlementId + "/confirm")
                                    .header("Authorization", "Bearer " + ownerToken)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"idempotencyKey\":\"conc-conf-" + idx + "\"}"))
                            .andReturn().getResponse().getStatus();
                };
                confFutures.add(pool.submit(cTask));
            }
            cReady.await();
            cGo.countDown();
            List<Integer> codes = new ArrayList<>();
            for (Future<Integer> f : confFutures) {
                codes.add(f.get());
            }
            long okCount = codes.stream().filter(c -> c == 200).count();
            long conflictCount = codes.stream().filter(c -> c == 409).count();
            assertEquals(1L, okCount, "Exactly 1 concurrent confirm must succeed: " + codes);
            assertEquals(3L, conflictCount, "Remaining concurrent confirms must get 409 Conflict: " + codes);
            assertEquals(1L, paymentRepository.findBySettlementIdOrderByCreatedAtDesc(settlementId).stream()
                    .filter(p -> p.getStatus() == com.splitgraph.model.PaymentStatus.CONFIRMED).count());
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    @DisplayName("ProductionSecurityValidator rejects default dev secrets and wildcard CORS when prod profile is active")
    void productionSecurityValidatorRejectsWeakSecretsInProdProfile() {
        org.springframework.mock.env.MockEnvironment prodEnv = new org.springframework.mock.env.MockEnvironment();
        prodEnv.setActiveProfiles("prod");
        com.splitgraph.security.ProductionSecurityValidator validator =
                new com.splitgraph.security.ProductionSecurityValidator(prodEnv, properties);
        assertThrows(IllegalStateException.class, validator::validateProductionSecrets);

        SplitGraphProperties strongProps = new SplitGraphProperties();
        strongProps.getSecurity().setJwtSecret("MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWYwMTIzNDU2Nzg5YWJjZGVm");
        strongProps.getSecurity().setAllowedOrigins(List.of("https://splitgraph.example.com"));
        strongProps.getAi().setInternalToken("strong-production-internal-token-2026");
        new com.splitgraph.security.ProductionSecurityValidator(prodEnv, strongProps).validateProductionSecrets();
    }

    private Message<?> invokeInboundInterceptors(Message<?> msg) {
        Message<?> current = msg;
        for (ChannelInterceptor interceptor : clientInboundChannel.getInterceptors()) {
            current = interceptor.preSend(current, new MessageChannel() {
                @Override
                public boolean send(Message<?> message, long timeout) {
                    return true;
                }
            });
        }
        return current;
    }

    private String loginAs(String email, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v2/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("accessToken").asText();
    }
}
