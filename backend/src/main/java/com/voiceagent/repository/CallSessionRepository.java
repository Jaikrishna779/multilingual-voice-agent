package com.voiceagent.repository;

import com.voiceagent.entity.CallSession;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface CallSessionRepository extends JpaRepository<CallSession, Long> {
    Optional<CallSession> findByCallRecordId(Long callRecordId);
    Optional<CallSession> findBySessionToken(String sessionToken);
}

