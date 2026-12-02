package com.splitgraph.model;

import com.splitgraph.util.MoneyUtils;
import jakarta.persistence.CascadeType;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Represents a single group expense paid by one member and split among participants.
 * Stores exact monetary amounts in integer paise ({@code BIGINT}) while maintaining V1 compatibility.
 */
@Entity
@Table(name = "expenses")
public class Expense {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String description;

    @Column(name = "amount_paise", nullable = false)
    private Long amountPaise;

    @Column(nullable = false)
    private Double amount;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "paid_by_id", nullable = false)
    private User paidBy;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "group_id", nullable = false)
    private ExpenseGroup group;

    @Enumerated(EnumType.STRING)
    @Column(name = "split_type", nullable = false, length = 20)
    private SplitType splitType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 60)
    private ExpenseCategory category = ExpenseCategory.GENERAL;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private ExpenseStatus status = ExpenseStatus.ACTIVE;

    @Column(length = 500)
    private String notes;

    @Column(name = "receipt_id")
    private Long receiptId;

    @Column(name = "created_by_id")
    private Long createdById;

    @OneToMany(mappedBy = "expense", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private Set<ExpenseSplit> splitEntries = new LinkedHashSet<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    protected Expense() {
    }

    /**
     * V1-compatible constructor accepting rupee double amounts and converting internally to exact paise.
     */
    public Expense(String description, Double amount, User paidBy, ExpenseGroup group,
                   SplitType splitType, Map<User, Double> splits) {
        this.description = description;
        long totalPaise = amount != null ? MoneyUtils.rupeesToPaise(amount) : 0L;
        this.amountPaise = totalPaise;
        this.amount = MoneyUtils.paiseToRupees(totalPaise);
        this.paidBy = paidBy;
        this.group = group;
        this.splitType = splitType;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
        if (splits != null) {
            setSplits(splits);
        }
    }

    /**
     * V2 integer-paise constructor.
     */
    public Expense(String description, long amountPaise, User paidBy, ExpenseGroup group,
                   SplitType splitType, ExpenseCategory category, String notes,
                   Long createdById, Map<User, Long> paiseSplits) {
        this.description = description;
        this.amountPaise = amountPaise;
        this.amount = MoneyUtils.paiseToRupees(amountPaise);
        this.paidBy = paidBy;
        this.group = group;
        this.splitType = splitType;
        this.category = category != null ? category : ExpenseCategory.GENERAL;
        this.notes = notes;
        this.createdById = createdById;
        this.status = ExpenseStatus.ACTIVE;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
        if (paiseSplits != null) {
            setPaiseSplits(paiseSplits);
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
        this.updatedAt = Instant.now();
    }

    public long getAmountPaise() {
        if (amountPaise != null) {
            return amountPaise;
        }
        return amount != null ? MoneyUtils.rupeesToPaise(amount) : 0L;
    }

    public void setAmountPaise(long amountPaise) {
        this.amountPaise = amountPaise;
        this.amount = MoneyUtils.paiseToRupees(amountPaise);
        this.updatedAt = Instant.now();
    }

    public Double getAmount() {
        return amount != null ? amount : MoneyUtils.paiseToRupees(getAmountPaise());
    }

    public void setAmount(Double amount) {
        long paise = amount != null ? MoneyUtils.rupeesToPaise(amount) : 0L;
        setAmountPaise(paise);
    }

    public User getPaidBy() {
        return paidBy;
    }

    public void setPaidBy(User paidBy) {
        this.paidBy = paidBy;
        this.updatedAt = Instant.now();
    }

    public ExpenseGroup getGroup() {
        return group;
    }

    public void setGroup(ExpenseGroup group) {
        this.group = group;
    }

    public SplitType getSplitType() {
        return splitType;
    }

    public void setSplitType(SplitType splitType) {
        this.splitType = splitType;
        this.updatedAt = Instant.now();
    }

    public ExpenseCategory getCategory() {
        return category;
    }

    public void setCategory(ExpenseCategory category) {
        this.category = category != null ? category : ExpenseCategory.GENERAL;
        this.updatedAt = Instant.now();
    }

    public ExpenseStatus getStatus() {
        return status;
    }

    public void setStatus(ExpenseStatus status) {
        this.status = status != null ? status : ExpenseStatus.ACTIVE;
        this.updatedAt = Instant.now();
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
        this.updatedAt = Instant.now();
    }

    public Long getReceiptId() {
        return receiptId;
    }

    public void setReceiptId(Long receiptId) {
        this.receiptId = receiptId;
    }

    public Long getCreatedById() {
        return createdById;
    }

    public void setCreatedById(Long createdById) {
        this.createdById = createdById;
    }

    public Set<ExpenseSplit> getSplitEntries() {
        return splitEntries;
    }

    public Map<User, Long> getPaiseSplits() {
        Map<User, Long> map = new LinkedHashMap<>();
        for (ExpenseSplit entry : splitEntries) {
            map.put(entry.getUser(), entry.getOwedPaise());
        }
        return Collections.unmodifiableMap(map);
    }

    public void setPaiseSplits(Map<User, Long> paiseSplits) {
        this.splitEntries.clear();
        if (paiseSplits != null) {
            for (Map.Entry<User, Long> entry : paiseSplits.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null && entry.getValue() > 0L) {
                    this.splitEntries.add(new ExpenseSplit(this, entry.getKey(), entry.getValue()));
                }
            }
        }
        this.updatedAt = Instant.now();
    }

    public Map<User, Double> getSplits() {
        Map<User, Double> map = new LinkedHashMap<>();
        for (ExpenseSplit entry : splitEntries) {
            map.put(entry.getUser(), entry.getOwedAmount());
        }
        return Collections.unmodifiableMap(map);
    }

    public void setSplits(Map<User, Double> splits) {
        Map<User, Long> paiseMap = new LinkedHashMap<>();
        if (splits != null) {
            for (Map.Entry<User, Double> entry : splits.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null && entry.getValue() > 0.0) {
                    long paise = MoneyUtils.rupeesToPaise(entry.getValue());
                    if (paise > 0L) {
                        paiseMap.put(entry.getKey(), paise);
                    }
                }
            }
        }
        setPaiseSplits(paiseMap);
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Expense other)) {
            return false;
        }
        return id != null && Objects.equals(id, other.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
