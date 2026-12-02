package com.splitgraph.repository;

import com.splitgraph.model.ExpenseGroup;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ExpenseGroupRepository extends JpaRepository<ExpenseGroup, Long> {

    @EntityGraph(attributePaths = {"members"})
    @Query("SELECT g FROM ExpenseGroup g ORDER BY g.createdAt ASC, g.id ASC")
    List<ExpenseGroup> findAllWithMembers();

    @EntityGraph(attributePaths = {"members"})
    @Query("SELECT g FROM ExpenseGroup g WHERE g.id = :id")
    Optional<ExpenseGroup> findByIdWithMembers(@Param("id") Long id);

    @EntityGraph(attributePaths = {"members"})
    @Query("SELECT DISTINCT g FROM ExpenseGroup g JOIN g.members m WHERE m.id = :userId ORDER BY g.createdAt ASC, g.id ASC")
    List<ExpenseGroup> findAllByMemberIdWithMembers(@Param("userId") Long userId);
}
