package com.splitgraph.repository;

import com.splitgraph.model.Expense;
import com.splitgraph.model.ExpenseStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ExpenseRepository extends JpaRepository<Expense, Long> {

    @EntityGraph(attributePaths = {"paidBy", "splitEntries", "splitEntries.user"})
    @Query("SELECT e FROM Expense e WHERE e.group.id = :groupId AND e.status = 'ACTIVE' ORDER BY e.createdAt DESC, e.id DESC")
    List<Expense> findByGroupIdWithDetails(@Param("groupId") Long groupId);

    @EntityGraph(attributePaths = {"paidBy", "splitEntries", "splitEntries.user"})
    @Query("SELECT e FROM Expense e WHERE e.group.id = :groupId ORDER BY e.createdAt DESC, e.id DESC")
    Page<Expense> findByGroupIdPaged(@Param("groupId") Long groupId, Pageable pageable);

    @Query("SELECT COUNT(e) FROM Expense e WHERE e.group.id = :groupId AND e.status = 'ACTIVE'")
    long countByGroupId(@Param("groupId") Long groupId);

    @EntityGraph(attributePaths = {"paidBy", "group", "splitEntries", "splitEntries.user"})
    @Query("SELECT e FROM Expense e WHERE e.id = :expenseId AND e.group.id = :groupId")
    Optional<Expense> findByIdAndGroupId(@Param("expenseId") Long expenseId, @Param("groupId") Long groupId);

    @Query("SELECT e FROM Expense e WHERE e.group.id = :groupId AND e.status = :status AND e.createdAt >= :since")
    List<Expense> findRecentByGroupAndStatus(@Param("groupId") Long groupId,
                                             @Param("status") ExpenseStatus status,
                                             @Param("since") Instant since);

    @Query("SELECT COALESCE(SUM(e.amountPaise), 0) FROM Expense e WHERE e.group.id = :groupId AND e.status = 'ACTIVE'")
    long sumActiveAmountPaiseByGroupId(@Param("groupId") Long groupId);
}
