package com.splitgraph.repository;

import com.splitgraph.model.AiConversation;
import com.splitgraph.model.AiMessage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AiConversationRepository extends JpaRepository<AiConversation, Long> {

    List<AiConversation> findByGroupIdAndUserIdOrderByUpdatedAtDesc(Long groupId, Long userId);

    Optional<AiConversation> findByIdAndUserId(Long id, Long userId);
}
