package com.splitgraph.repository;

import com.splitgraph.model.PaymentStatus;
import com.splitgraph.model.Settlement;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface SettlementRepository extends JpaRepository<Settlement, Long> {

    @EntityGraph(attributePaths = {"payer", "receiver", "group", "plan"})
    @Query("SELECT s FROM Settlement s WHERE s.group.id = :groupId ORDER BY s.createdAt DESC, s.id DESC")
    List<Settlement> findByGroupIdWithUsers(@Param("groupId") Long groupId);

    @EntityGraph(attributePaths = {"payer", "receiver", "group", "plan"})
    @Query("SELECT s FROM Settlement s WHERE s.plan.id = :planId ORDER BY s.id ASC")
    List<Settlement> findByPlanIdWithUsers(@Param("planId") Long planId);

    @EntityGraph(attributePaths = {"payer", "receiver", "group", "plan"})
    @Query("SELECT s FROM Settlement s WHERE s.id = :id")
    Optional<Settlement> findByIdWithUsers(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM Settlement s WHERE s.id = :id")
    Optional<Settlement> findByIdForUpdate(@Param("id") Long id);

    @EntityGraph(attributePaths = {"payer", "receiver", "group", "plan"})
    @Query("SELECT s FROM Settlement s WHERE (s.payer.id = :userId OR s.receiver.id = :userId) ORDER BY s.createdAt DESC")
    List<Settlement> findForUser(@Param("userId") Long userId);

    @EntityGraph(attributePaths = {"payer", "receiver", "group", "plan"})
    @Query("SELECT s FROM Settlement s WHERE s.group.id = :groupId AND s.status = :status ORDER BY s.id ASC")
    List<Settlement> findByGroupIdAndStatusWithUsers(@Param("groupId") Long groupId,
                                                     @Param("status") PaymentStatus status);

    @EntityGraph(attributePaths = {"payer", "receiver"})
    @Query("SELECT s FROM Settlement s WHERE s.group.id = :groupId AND s.status IN ('PENDING', 'INITIATED')")
    List<Settlement> findOpenPendingByGroupId(@Param("groupId") Long groupId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM Settlement s WHERE s.group.id = :groupId AND s.status IN ('PENDING', 'INITIATED')")
    List<Settlement> findOpenPendingByGroupIdForUpdate(@Param("groupId") Long groupId);

    long countByGroupIdAndStatus(Long groupId, PaymentStatus status);
}
