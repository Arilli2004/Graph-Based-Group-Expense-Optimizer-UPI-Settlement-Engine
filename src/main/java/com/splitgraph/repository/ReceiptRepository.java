package com.splitgraph.repository;

import com.splitgraph.model.Receipt;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ReceiptRepository extends JpaRepository<Receipt, Long> {

    @EntityGraph(attributePaths = {"items", "uploadedBy"})
    Optional<Receipt> findWithItemsById(Long id);

    @EntityGraph(attributePaths = {"items", "uploadedBy"})
    List<Receipt> findByGroupIdOrderByCreatedAtDesc(Long groupId);

    long countByGroupIdAndFileSha256(Long groupId, String fileSha256);
}
