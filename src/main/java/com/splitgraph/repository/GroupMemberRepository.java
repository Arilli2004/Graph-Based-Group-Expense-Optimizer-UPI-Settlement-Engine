package com.splitgraph.repository;

import com.splitgraph.model.GroupMember;
import com.splitgraph.model.GroupMemberId;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface GroupMemberRepository extends JpaRepository<GroupMember, GroupMemberId> {

    @EntityGraph(attributePaths = {"user"})
    @Query("SELECT gm FROM GroupMember gm WHERE gm.group.id = :groupId ORDER BY gm.joinedAt ASC")
    List<GroupMember> findByGroupIdWithUser(@Param("groupId") Long groupId);

    @EntityGraph(attributePaths = {"user", "group"})
    Optional<GroupMember> findByIdGroupIdAndIdUserId(Long groupId, Long userId);

    boolean existsByIdGroupIdAndIdUserId(Long groupId, Long userId);
}
