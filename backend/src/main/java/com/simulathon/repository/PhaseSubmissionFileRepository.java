package com.simulathon.repository;

import com.simulathon.entity.PhaseSubmissionFile;
import com.simulathon.entity.SubmissionFileUploadStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PhaseSubmissionFileRepository extends JpaRepository<PhaseSubmissionFile, UUID> {

    @EntityGraph(attributePaths = {"uploadedByParticipant", "replacesFile", "replacedByFile"})
    List<PhaseSubmissionFile> findBySubmissionIdOrderByCreatedAtAsc(UUID submissionId);

    @EntityGraph(attributePaths = {"uploadedByParticipant"})
    List<PhaseSubmissionFile> findBySubmissionIdAndUploadStatusInOrderByCreatedAtAsc(
        UUID submissionId,
        Collection<SubmissionFileUploadStatus> statuses
    );

    Optional<PhaseSubmissionFile> findByIdAndSubmissionId(UUID fileId, UUID submissionId);

    Optional<PhaseSubmissionFile> findBySubmissionIdAndIdempotencyKey(UUID submissionId, String idempotencyKey);

    long countBySubmissionIdAndUploadStatusIn(
        UUID submissionId,
        Collection<SubmissionFileUploadStatus> statuses
    );

    @Query("""
        SELECT f.submission.id, COUNT(f)
        FROM PhaseSubmissionFile f
        WHERE f.submission.id IN :submissionIds
          AND f.uploadStatus = com.simulathon.entity.SubmissionFileUploadStatus.UPLOADED
        GROUP BY f.submission.id
        """)
    List<Object[]> countUploadedFilesBySubmissionIds(@Param("submissionIds") Collection<UUID> submissionIds);

    boolean existsBySubmissionIdAndReplacesFileIdAndUploadStatusIn(
        UUID submissionId,
        UUID replacesFileId,
        Collection<SubmissionFileUploadStatus> statuses
    );

    @Query("""
        SELECT COUNT(f) FROM PhaseSubmissionFile f
        WHERE f.submission.id = :submissionId
          AND (
              f.uploadStatus = com.simulathon.entity.SubmissionFileUploadStatus.UPLOADED
              OR (
                  f.uploadStatus IN (
                      com.simulathon.entity.SubmissionFileUploadStatus.PENDING_UPLOAD,
                      com.simulathon.entity.SubmissionFileUploadStatus.UPLOADING
                  )
                  AND f.replacesFile IS NULL
              )
          )
        """)
    long countConsumedSlots(@Param("submissionId") UUID submissionId);
}
