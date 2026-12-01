package com.splitgraph.repository;

import com.splitgraph.model.FraudEvent;
import com.splitgraph.model.FraudEventStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface FraudEventRepository extends JpaRepository<FraudEvent, Long> {

    List<FraudEvent> findByGroupIdOrderByCreatedAtDesc(Long groupId);

    List<FraudEvent> findAllByOrderByRiskScoreDescCreatedAtDesc();

    long countByGroupIdAndStatus(Long groupId, FraudEventStatus status);
}
