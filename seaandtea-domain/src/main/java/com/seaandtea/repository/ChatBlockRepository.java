package com.seaandtea.repository;

import com.seaandtea.entity.ChatBlock;
import com.seaandtea.entity.EnquiryVocabulary.BlockerType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ChatBlockRepository extends JpaRepository<ChatBlock, Long> {
    Optional<ChatBlock> findByBlockerTypeAndBlockerIdAndBlockedUserId(BlockerType type, Long blockerId, Long blockedUserId);
    List<ChatBlock> findByBlockedUserId(Long blockedUserId);
    List<ChatBlock> findByBlockerTypeAndBlockerId(BlockerType type, Long blockerId);
}
