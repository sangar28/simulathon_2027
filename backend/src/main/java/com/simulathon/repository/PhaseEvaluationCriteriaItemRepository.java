package com.simulathon.repository;

import com.simulathon.entity.PhaseEvaluationCriteriaItem;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PhaseEvaluationCriteriaItemRepository extends JpaRepository<PhaseEvaluationCriteriaItem, UUID> {

    List<PhaseEvaluationCriteriaItem> findByCriteriaVersionIdOrderByDisplayOrderAsc(UUID criteriaVersionId);
}
