package com.splitgraph.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.io.Serializable;
import java.util.Objects;

@Embeddable
public class ExpenseSplitId implements Serializable {

    @Column(name = "expense_id")
    private Long expenseId;

    @Column(name = "user_id")
    private Long userId;

    protected ExpenseSplitId() {
    }

    public ExpenseSplitId(Long expenseId, Long userId) {
        this.expenseId = expenseId;
        this.userId = userId;
    }

    public Long getExpenseId() {
        return expenseId;
    }

    public Long getUserId() {
        return userId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ExpenseSplitId other)) {
            return false;
        }
        return Objects.equals(expenseId, other.expenseId) && Objects.equals(userId, other.userId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(expenseId, userId);
    }
}
