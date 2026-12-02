package com.splitgraph.repository;

import com.splitgraph.model.SettlementPlan;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SettlementPlanRepository extends JpaRepository<SettlementPlan, Long> {

    List<SettlementPlan> findByGroupIdOrderByCreatedAtDesc(Long groupId);

    Optional<SettlementPlan> findFirstByGroupIdOrderByCreatedAtDesc(Long groupId);
}
