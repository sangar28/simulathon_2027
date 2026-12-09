package com.simulathon.repository;

import com.simulathon.entity.TeamQuizResult;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface TeamQuizResultRepository extends JpaRepository<TeamQuizResult, UUID> {

    Optional<TeamQuizResult> findByQuizIdAndTeamId(UUID quizId, UUID teamId);

    @EntityGraph(attributePaths = "team")
    List<TeamQuizResult> findByQuizId(UUID quizId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM TeamQuizResult r WHERE r.quiz.id = :quizId")
    List<TeamQuizResult> findAllByQuizIdForUpdate(UUID quizId);

    @EntityGraph(attributePaths = "team")
    List<TeamQuizResult> findByQuizIdOrderByTeamAverageScoreDescTotalScoreSumDescCalculatedAtAsc(UUID quizId);

    long countByQuizId(UUID quizId);
}
