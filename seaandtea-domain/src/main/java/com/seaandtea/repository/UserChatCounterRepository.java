package com.seaandtea.repository;

import com.seaandtea.entity.UserChatCounter;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserChatCounterRepository extends JpaRepository<UserChatCounter, Long> {
}
