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
@Table(name = "settlement_plans")
public class SettlementPlan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "group_id", nullable = false)
    private ExpenseGroup group;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private SettlementStrategyType strategy;

    @Column(name = "exact_optimal", nullable = false)
    private boolean exactOptimal;

    @Column(name = "execution_time_nanos", nullable = false)
    private long executionTimeNanos;

    @Column(nullable = false)
    private int iterations;

    @Column(name = "raw_edge_count", nullable = false)
    private int rawEdgeCount;

    @Column(name = "minimized_count", nullable = false)
    private int minimizedCount;

    @Column(name = "cycle_count", nullable = false)
    private int cycleCount;

    @Column(name = "total_volume_paise", nullable = false)
    private long totalVolumePaise;

    @Column(name = "cycles_json", columnDefinition = "TEXT")
    private String cyclesJson;

    @Column(name = "steps_json", columnDefinition = "TEXT")
    private String stepsJson;

    @Column(name = "created_by_id")
    private Long createdById;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected SettlementPlan() {
    }

    public SettlementPlan(ExpenseGroup group, SettlementStrategyType strategy, boolean exactOptimal,
                          long executionTimeNanos, int iterations, int rawEdgeCount, int minimizedCount,
                          int cycleCount, long totalVolumePaise, String cyclesJson, String stepsJson,
                          Long createdById) {
        this.group = group;
        this.strategy = strategy;
        this.exactOptimal = exactOptimal;
        this.executionTimeNanos = executionTimeNanos;
        this.iterations = iterations;
        this.rawEdgeCount = rawEdgeCount;
        this.minimizedCount = minimizedCount;
        this.cycleCount = cycleCount;
        this.totalVolumePaise = totalVolumePaise;
        this.cyclesJson = cyclesJson;
        this.stepsJson = stepsJson;
        this.createdById = createdById;
        this.createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public ExpenseGroup getGroup() {
        return group;
    }

    public SettlementStrategyType getStrategy() {
        return strategy;
    }

    public boolean isExactOptimal() {
        return exactOptimal;
    }

    public long getExecutionTimeNanos() {
        return executionTimeNanos;
    }

    public int getIterations() {
        return iterations;
    }

    public int getRawEdgeCount() {
        return rawEdgeCount;
    }

    public int getMinimizedCount() {
        return minimizedCount;
    }

    public int getCycleCount() {
        return cycleCount;
    }

    public long getTotalVolumePaise() {
        return totalVolumePaise;
    }

    public String getCyclesJson() {
        return cyclesJson;
    }

    public String getStepsJson() {
        return stepsJson;
    }

    public Long getCreatedById() {
        return createdById;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
