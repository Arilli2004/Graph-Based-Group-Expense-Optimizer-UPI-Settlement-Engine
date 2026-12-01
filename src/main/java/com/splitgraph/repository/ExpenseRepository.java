package com.splitgraph.repository;

import com.splitgraph.model.Expense;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ExpenseRepository extends JpaRepository<Expense, Long> {

    @EntityGraph(attributePaths = {"paidBy", "splits"})
    @Query("SELECT e FROM Expense e WHERE e.group.id = :groupId ORDER BY e.createdAt DESC, e.id DESC")
    List<Expense> findByGroupIdWithDetails(@Param("groupId") Long groupId);

    @Query("SELECT COUNT(e) FROM Expense e WHERE e.group.id = :groupId")
    long countByGroupId(@Param("groupId") Long groupId);

    @EntityGraph(attributePaths = {"paidBy", "group", "splits"})
    @Query("SELECT e FROM Expense e WHERE e.id = :expenseId AND e.group.id = :groupId")
    Optional<Expense> findByIdAndGroupId(@Param("expenseId") Long expenseId, @Param("groupId") Long groupId);
}
