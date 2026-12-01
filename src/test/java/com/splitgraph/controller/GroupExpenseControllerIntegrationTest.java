package com.splitgraph.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class GroupExpenseControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("Seeded Hostel Room 304 group simplifies 5 expenses with DFS cycle detection on startup")
    void seededGroupSimplifiesCorrectly() throws Exception {
        mockMvc.perform(get("/api/groups"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].groupName", is("Hostel Room 304")))
                .andExpect(jsonPath("$[0].members", hasSize(4)))
                .andExpect(jsonPath("$[0].expenseCount", is(5)));

        mockMvc.perform(get("/api/groups/1/simplify"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rawTransactionCount", is(5)))
                .andExpect(jsonPath("$.simplifiedTransactionCount", is(3)))
                .andExpect(jsonPath("$.detectedCycles", hasSize(greaterThanOrEqualTo(1))));
    }

    @Test
    @DisplayName("Creates a group, enrolls 3 members, splits INR 100 equally, and returns valid UPI settlements")
    void fullCreateAndSimplifyWorkflow() throws Exception {
        MvcResult groupResult = mockMvc.perform(post("/api/groups")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"groupName\":\"Goa Roadtrip\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.groupName", is("Goa Roadtrip")))
                .andReturn();

        long groupId = objectMapper.readTree(groupResult.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(post("/api/groups/" + groupId + "/members")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Aarav Mehta\",\"upiId\":\"aarav@okaxis\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/groups/" + groupId + "/members")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Sneha Kulkarni\",\"upiId\":\"sneha@ybl\"}"))
                .andExpect(status().isCreated());

        MvcResult membersResult = mockMvc.perform(post("/api/groups/" + groupId + "/members")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Rohan Verma\",\"upiId\":\"rohan@oksbi\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.members", hasSize(3)))
                .andReturn();

        JsonNode members = objectMapper.readTree(membersResult.getResponse().getContentAsString()).get("members");
        long payerId = members.get(0).get("id").asLong();

        String expensePayload = String.format(
                "{\"description\":\"Airport Toll\",\"amount\":100.00,\"paidByUserId\":%d,\"splitType\":\"EQUAL\"}",
                payerId
        );

        mockMvc.perform(post("/api/groups/" + groupId + "/expenses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(expensePayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amount", is(100.0)));

        mockMvc.perform(get("/api/groups/" + groupId + "/simplify"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.simplifiedTransactions", hasSize(2)))
                .andExpect(jsonPath("$.simplifiedTransactions[0].amount", is(33.33)))
                .andExpect(jsonPath("$.simplifiedTransactions[1].amount", is(33.33)));
    }

    @Test
    @DisplayName("Rejects invalid UPI ID and mismatched exact split totals with HTTP 400")
    void validatesBadInputs() throws Exception {
        mockMvc.perform(post("/api/groups/1/members")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Invalid User\",\"upiId\":\"not-a-upi\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code", is("VALIDATION_FAILED")));

        mockMvc.perform(post("/api/groups/1/expenses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"Bad Split\",\"amount\":500,\"paidByUserId\":1,\"splitType\":\"EXACT\",\"exactSplits\":{\"2\":100}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code", is("INVALID_REQUEST")));
    }
}
