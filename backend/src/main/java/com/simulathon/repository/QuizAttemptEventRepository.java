package com.simulathon.repository;

import com.simulathon.entity.QuizAttemptEvent;
import com.simulathon.entity.QuizAttemptEventType;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QuizAttemptEventRepository extends JpaRepository<QuizAttemptEvent, UUID> {

    List<QuizAttemptEvent> findByAttemptIdOrderByOccurredAtAsc(UUID attemptId);

    List<QuizAttemptEvent> findByParticipantIdOrderByOccurredAtDesc(UUID participantId);

    long countByAttemptIdAndEventType(UUID attemptId, QuizAttemptEventType eventType);

    boolean existsByAttemptIdAndEventTypeAndOccurredAtAfter(
        UUID attemptId,
        QuizAttemptEventType eventType,
        OffsetDateTime cutoff
    );

    List<QuizAttemptEvent> findByAttemptIdInOrderByOccurredAtAsc(List<UUID> attemptIds);
}
