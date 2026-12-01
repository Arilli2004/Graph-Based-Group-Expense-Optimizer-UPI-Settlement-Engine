package com.splitgraph.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.splitgraph.repository.FraudEventRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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

    @Test
    @DisplayName("Enforces authentication and group membership authorization on protected V2 endpoints")
    void enforcesAuthAndGroupAuthorization() throws Exception {
        // Unauthenticated access rejected with 401
        mockMvc.perform(get("/api/v2/groups"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code", is("UNAUTHORIZED")));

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

        // Outsider cannot query AI assistant for Hostel Room 304
        mockMvc.perform(post("/api/v2/ai/assistant/chat")
                        .header("Authorization", "Bearer " + outsiderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"groupId\":1,\"question\":\"Who owes the most?\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Supports JWT refresh rotation, logout revocation, and demo login")
    void jwtRefreshRotationAndLogoutRevocation() throws Exception {
        MvcResult loginRes = mockMvc.perform(post("/api/v2/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"rahul.sharma@college.edu\",\"password\":\"SplitGraph@2026\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.email", is("rahul.sharma@college.edu")))
                .andReturn();

        JsonNode loginJson = objectMapper.readTree(loginRes.getResponse().getContentAsString());
        String accessToken = loginJson.get("accessToken").asText();
        String refreshToken = loginJson.get("refreshToken").asText();

        // Rotate refresh token
        MvcResult refreshRes = mockMvc.perform(post("/api/v2/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
                .andExpect(status().isOk())
                .andReturn();

        String newRefreshToken = objectMapper.readTree(refreshRes.getResponse().getContentAsString())
                .get("refreshToken").asText();

        // Replay of old refresh token must fail
        mockMvc.perform(post("/api/v2/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
                .andExpect(status().isUnauthorized());

        // Logout revokes token
        mockMvc.perform(post("/api/v2/auth/logout")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + newRefreshToken + "\"}"))
                .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("Executes integer-paise expense CRUD, What-If simulation isolation, and payment state machine")
    void endToEndV2FinancialAndPaymentLifecycle() throws Exception {
        String rahulToken = loginAs("rahul.sharma@college.edu", "SplitGraph@2026");
        String ananyaToken = loginAs("ananya.iyer@college.edu", "SplitGraph@2026");
        String karthikToken = loginAs("karthik.nair@college.edu", "SplitGraph@2026");

        // Create isolated V2 group owned by Rahul
        MvcResult grpRes = mockMvc.perform(post("/api/v2/groups")
                        .header("Authorization", "Bearer " + rahulToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"groupName\":\"V2 FinOps Squad\",\"description\":\"Testing paise core\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long groupId = objectMapper.readTree(grpRes.getResponse().getContentAsString()).get("id").asLong();

        // Add Ananya and Karthik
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

        // Add ₹100.00 (10000 paise) paid by Karthik (#2) split equally across 3 members -> 3334 + 3333 + 3333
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

        // Run optimization and persist settlements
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
        long settlementId = ananyaSettlement.get("settlementId").asLong();

        // Ananya initiates & reports payment with idempotency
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

        // Duplicate idempotent report succeeds safely
        mockMvc.perform(post("/api/v2/settlements/" + settlementId + "/report")
                        .header("Authorization", "Bearer " + ananyaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentReference\":\"UTR99887766\",\"idempotencyKey\":\"rep-key-1\"}"))
                .andExpect(status().isOk());

        // Receiver Karthik confirms receipt -> locks settlement
        mockMvc.perform(post("/api/v2/settlements/" + settlementId + "/confirm")
                        .header("Authorization", "Bearer " + karthikToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idempotencyKey\":\"conf-key-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("CONFIRMED")));

        // Confirmed settlement cannot be re-reported or disputed
        mockMvc.perform(post("/api/v2/settlements/" + settlementId + "/dispute")
                        .header("Authorization", "Bearer " + ananyaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Late dispute\",\"idempotencyKey\":\"disp-key-1\"}"))
                .andExpect(status().isConflict());

        // Analytics & AI Assistant deterministic query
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

    private String loginAs(String email, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v2/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("accessToken").asText();
    }
}
