import React, { useEffect, useState } from 'react';
import { Archive, Trash2 } from 'lucide-react';
import { AppAlert, AppButton, AppModal } from '../ui';
import { useAdminAuth } from '../../context/AdminAuthContext';
import { deleteAdminQuiz, updateAdminQuiz } from '../../services/adminQuizService';
import { ApiClientError } from '../../services/apiClient';
import type { AdminQuiz } from '../../types/admin';
import {
  buildArchiveQuizPayload,
  resolveQuizDeleteDialogState,
} from '../../utils/quizDeleteState';

export interface QuizDeleteModalProps {
  open: boolean;
  quiz: AdminQuiz | null;
  onClose: () => void;
  onDeleted: (deletedQuiz: AdminQuiz) => void | Promise<void>;
  onArchived: (archivedQuiz: AdminQuiz) => void | Promise<void>;
}

export const QuizDeleteModal: React.FC<QuizDeleteModalProps> = ({
  open,
  quiz,
  onClose,
  onDeleted,
  onArchived,
}) => {
  const { accessToken } = useAdminAuth();

  const [isDeleting, setIsDeleting] = useState(false);
  const [deleteBlockedByConflict, setDeleteBlockedByConflict] = useState(false);
  const [deleteError, setDeleteError] = useState<string | null>(null);

  const [confirmArchivePending, setConfirmArchivePending] = useState(false);
  const [isArchiving, setIsArchiving] = useState(false);
  const [archiveError, setArchiveError] = useState<string | null>(null);

  useEffect(() => {
    setIsDeleting(false);
    setDeleteBlockedByConflict(false);
    setDeleteError(null);
    setConfirmArchivePending(false);
    setIsArchiving(false);
    setArchiveError(null);
  }, [open, quiz?.id]);

  const busy = isDeleting || isArchiving;
  const dialogState = resolveQuizDeleteDialogState(quiz, deleteBlockedByConflict);

  const handleClose = () => {
    if (busy) return;
    onClose();
  };

  const handleConfirmDelete = async () => {
    if (!quiz || !dialogState.canConfirmDelete || busy) return;
    if (!accessToken) {
      setDeleteError('Your administrator session is unavailable. Please sign in again.');
      return;
    }

    setIsDeleting(true);
    setDeleteError(null);

    try {
      await deleteAdminQuiz(quiz.id, accessToken);
      await onDeleted(quiz);
    } catch (err) {
      if (err instanceof ApiClientError && err.status === 409) {
        setDeleteBlockedByConflict(true);
        setDeleteError(err.message);
      } else {
        setDeleteError(
          err instanceof ApiClientError
            ? err.message
            : 'Unable to delete quiz right now. Please try again.'
        );
      }
    } finally {
      setIsDeleting(false);
    }
  };

  const handleConfirmArchive = async () => {
    if (!quiz || !dialogState.canArchiveQuiz || busy) return;
    if (!accessToken) {
      setArchiveError('Your administrator session is unavailable. Please sign in again.');
      return;
    }

    setIsArchiving(true);
    setArchiveError(null);

    try {
      const updated = await updateAdminQuiz(quiz.id, buildArchiveQuizPayload(quiz), accessToken);
      await onArchived(updated);
    } catch (err) {
      setArchiveError(
        err instanceof ApiClientError
          ? err.message
          : 'Unable to archive quiz right now. Please try again.'
      );
    } finally {
      setIsArchiving(false);
    }
  };

  return (
    <AppModal
      open={open && quiz !== null}
      onClose={handleClose}
      closeOnBackdrop={!busy}
      eyebrow={dialogState.isDeletionBlocked ? 'QUIZ DELETION BLOCKED' : 'CONFIRM QUIZ DELETION'}
      title={
        dialogState.isDeletionBlocked
          ? `Cannot Delete "${quiz?.title ?? 'Quiz'}"`
          : `Delete "${quiz?.title ?? 'Quiz'}"?`
      }
      footer={
        <>
          <AppButton variant="secondary" disabled={busy} onClick={handleClose}>
            {dialogState.isDeletionBlocked ? 'Close' : 'Cancel'}
          </AppButton>

          {dialogState.canConfirmDelete && (
            <AppButton
              variant="danger"
              loading={isDeleting}
              disabled={busy}
              leftIcon={<Trash2 size={14} />}
              onClick={() => void handleConfirmDelete()}
            >
              {isDeleting ? 'Deleting Quiz...' : 'Confirm Delete'}
            </AppButton>
          )}

          {dialogState.canArchiveQuiz && !confirmArchivePending && (
            <AppButton
              variant="primary"
              disabled={busy}
              leftIcon={<Archive size={14} />}
              onClick={() => {
                setArchiveError(null);
                setConfirmArchivePending(true);
              }}
            >
              Archive Quiz
            </AppButton>
          )}

          {dialogState.canArchiveQuiz && confirmArchivePending && (
            <AppButton
              variant="primary"
              loading={isArchiving}
              disabled={busy}
              leftIcon={<Archive size={14} />}
              onClick={() => void handleConfirmArchive()}
            >
              {isArchiving ? 'Archiving Quiz...' : 'Confirm Archive'}
            </AppButton>
          )}
        </>
      }
    >
      <div className="ds-form">
        {dialogState.isDeletionBlocked ? (
          <>
            <AppAlert tone="danger" title="Quiz Deletion Blocked">
              {deleteError ??
                'Cannot delete quiz because participant attempts or evaluation results already exist. Set quiz status to ARCHIVED instead.'}
            </AppAlert>

            {dialogState.isAlreadyArchived ? (
              <AppAlert tone="info" title="Already Archived">
                This quiz is already set to <strong>ARCHIVED</strong>. All existing attempts,
                answers, team scores, and audit records are preserved safely.
              </AppAlert>
            ) : confirmArchivePending ? (
              <AppAlert tone="warning" title="Confirm Quiz Archival">
                Archiving <strong>{quiz?.title}</strong> changes its status to{' '}
                <strong>ARCHIVED</strong> and hides it from new participant starts while preserving
                all recorded attempts, answers, and team scores.
              </AppAlert>
            ) : (
              <p style={{ margin: 0, fontSize: '0.9rem', color: 'var(--ink-secondary)', lineHeight: 1.6 }}>
                Deleting quizzes with participant history is permanently disabled. Click{' '}
                <strong>Archive Quiz</strong> below to safely archive this quiz while keeping all
                attempts, scores, and audit logs intact.
              </p>
            )}

            {archiveError && (
              <AppAlert tone="danger" title="Archive Failed">
                {archiveError}
              </AppAlert>
            )}
          </>
        ) : (
          <>
            {deleteError && (
              <AppAlert tone="danger" title="Deletion Error">
                {deleteError}
              </AppAlert>
            )}
            <p style={{ margin: 0, fontSize: '0.92rem', color: 'var(--ink-secondary)', lineHeight: 1.6 }}>
              Deleting <strong>{quiz?.title}</strong> permanently removes this quiz, its{' '}
              {quiz?.activeQuestionCount ?? 0} question(s), and its import records because no
              participant attempts or evaluation results exist.
            </p>
          </>
        )}
      </div>
    </AppModal>
  );
};

export default QuizDeleteModal;
