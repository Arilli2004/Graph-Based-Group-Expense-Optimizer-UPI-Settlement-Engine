package com.splitgraph.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "ai_messages")
public class AiMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "conversation_id", nullable = false)
    private AiConversation conversation;

    @Column(nullable = false, length = 20)
    private String role;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "structured_data_json", columnDefinition = "TEXT")
    private String structuredDataJson;

    @Column(name = "tools_used", length = 300)
    private String toolsUsed;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected AiMessage() {
    }

    public AiMessage(AiConversation conversation, String role, String content,
                     String structuredDataJson, String toolsUsed) {
        this.conversation = conversation;
        this.role = role;
        this.content = content;
        this.structuredDataJson = structuredDataJson;
        this.toolsUsed = toolsUsed;
        this.createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public AiConversation getConversation() {
        return conversation;
    }

    public String getRole() {
        return role;
    }

    public String getContent() {
        return content;
    }

    public String getStructuredDataJson() {
        return structuredDataJson;
    }

    public String getToolsUsed() {
        return toolsUsed;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
