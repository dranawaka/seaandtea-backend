package com.seaandtea.repository;

import com.seaandtea.entity.ContactMessage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface ContactMessageRepository extends JpaRepository<ContactMessage, Long> {

    long countByEmailAndCreatedAtAfter(String email, LocalDateTime createdAt);

    List<ContactMessage> findTop100ByOrderByCreatedAtDesc();
}
