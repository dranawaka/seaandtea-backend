package com.seaandtea.repository;

import com.seaandtea.entity.TrafficPresence;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface TrafficPresenceRepository extends JpaRepository<TrafficPresence, String> {

    List<TrafficPresence> findByLastSeenAfter(LocalDateTime cutoff);

    void deleteByLastSeenBefore(LocalDateTime cutoff);
}
