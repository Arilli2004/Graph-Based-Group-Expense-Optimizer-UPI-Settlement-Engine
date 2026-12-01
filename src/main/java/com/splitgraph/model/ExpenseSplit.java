package com.splitgraph.model;

import com.splitgraph.util.MoneyUtils;
import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;

import java.util.Objects;

/**
 * Exact integer-paise share owed by a participant for a specific {@link Expense}.
 */
@Entity
@Table(name = "expense_splits")
public class ExpenseSplit {

    @EmbeddedId
    private ExpenseSplitId id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId("expenseId")
    @JoinColumn(name = "expense_id", nullable = false)
    private Expense expense;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId("userId")
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "owed_paise", nullable = false)
    private Long owedPaise;

    @Column(name = "owed_amount", nullable = false)
    private Double owedAmount;

    protected ExpenseSplit() {
    }

    public ExpenseSplit(Expense expense, User user, long owedPaise) {
        this.id = new ExpenseSplitId(expense.getId(), user.getId());
        this.expense = expense;
        this.user = user;
        this.owedPaise = owedPaise;
        this.owedAmount = MoneyUtils.paiseToRupees(owedPaise);
    }

    public ExpenseSplitId getId() {
        return id;
    }

    public Expense getExpense() {
        return expense;
    }

    public User getUser() {
        return user;
    }

    public long getOwedPaise() {
        return owedPaise != null ? owedPaise : MoneyUtils.rupeesToPaise(owedAmount != null ? owedAmount : 0.0);
    }

    public void setOwedPaise(long owedPaise) {
        this.owedPaise = owedPaise;
        this.owedAmount = MoneyUtils.paiseToRupees(owedPaise);
    }

    public Double getOwedAmount() {
        return owedAmount != null ? owedAmount : MoneyUtils.paiseToRupees(getOwedPaise());
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ExpenseSplit other)) {
            return false;
        }
        return Objects.equals(expense, other.expense) && Objects.equals(user, other.user);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(user);
    }
}
