import React, { useState } from 'react';
import { CheckCircle2, ListChecks, Trash2 } from 'lucide-react';
import {
  AppAlert,
  AppBadge,
  AppButton,
  AppCard,
  AppModal,
} from '../ui';
import { useAdminAuth } from '../../context/AdminAuthContext';
import { deleteAdminQuizQuestion } from '../../services/adminQuizService';
import { ApiClientError } from '../../services/apiClient';
import type { AdminQuiz, AdminQuizQuestion } from '../../types/admin';

export interface QuizQuestionsPanelProps {
  quiz: AdminQuiz;
  questions: AdminQuizQuestion[];
  isLoading: boolean;
  error: string | null;
  onRetry: () => void;
  onSwitchToImport: () => void;
  onQuestionDeleted: () => Promise<void> | void;
}

export const QuizQuestionsPanel: React.FC<QuizQuestionsPanelProps> = ({
  quiz,
  questions,
  isLoading,
  error,
  onRetry,
  onSwitchToImport,
  onQuestionDeleted,
}) => {
  const { accessToken } = useAdminAuth();

  const [deletingTarget, setDeletingTarget] = useState<AdminQuizQuestion | null>(null);
  const [isDeleting, setIsDeleting] = useState(false);
  const [deleteError, setDeleteError] = useState<string | null>(null);
  const [successMessage, setSuccessMessage] = useState<string | null>(null);

  const attemptsExist = quiz.attemptCount > 0;

  const handleConfirmDelete = async () => {
    if (!deletingTarget || isDeleting) return;
    if (!accessToken) {
      setDeleteError('Your administrator session is unavailable. Please sign in again.');
      return;
    }

    setIsDeleting(true);
    setDeleteError(null);

    try {
      await deleteAdminQuizQuestion(quiz.id, deletingTarget.id, accessToken);
      const deletedOrder = deletingTarget.questionOrder;
      setDeletingTarget(null);
      setSuccessMessage(`Question #${deletedOrder} deleted successfully.`);
      await onQuestionDeleted();
    } catch (err) {
      setDeleteError(
        err instanceof ApiClientError
          ? err.message
          : 'Unable to delete question. Please try again.'
      );
    } finally {
      setIsDeleting(false);
    }
  };

  if (isLoading) {
    return (
      <AppCard variant="surface" accent="blue" padding="lg">
        <div
          role="status"
          aria-live="polite"
          style={{
            display: 'inline-flex',
            alignItems: 'center',
            gap: '10px',
            color: 'var(--ink-secondary)',
            fontSize: '0.92rem',
          }}
        >
          <span className="ds-spinner" style={{ color: 'var(--brand-blue)' }} aria-hidden="true" />
          <span>Loading quiz questions...</span>
        </div>
      </AppCard>
    );
  }

  if (error) {
    return (
      <AppCard variant="surface" accent="amber" padding="lg">
        <AppAlert tone="danger" title="Failed to load questions">
          <div
            style={{
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'space-between',
              gap: '12px',
              flexWrap: 'wrap',
            }}
          >
            <span>{error}</span>
            <AppButton variant="secondary" size="sm" onClick={onRetry}>
              Retry
            </AppButton>
          </div>
        </AppAlert>
      </AppCard>
    );
  }

  return (
    <div className="portal-stack">
      {attemptsExist && (
        <AppAlert tone="warning" title="Question Deletion Locked">
          {quiz.attemptCount} participant attempt(s) have already started. Questions cannot be
          deleted after attempts begin.
        </AppAlert>
      )}

      {successMessage && (
        <AppAlert
          tone="success"
          title="Question Removed"
          onDismiss={() => setSuccessMessage(null)}
        >
          {successMessage}
        </AppAlert>
      )}

      {questions.length === 0 ? (
        <AppCard variant="surface" accent="amber" padding="lg">
          <div className="admin-empty-state" role="status">
            <div className="admin-empty-icon" aria-hidden="true">
              <ListChecks size={20} />
            </div>
            <h3 className="admin-empty-title">No questions added yet</h3>
            <p className="admin-empty-copy">
              Questions are imported via validated `.xlsx` workbooks. Download the official
              template and upload your question paper in the Excel Import tab.
            </p>
            <AppButton variant="primary" size="sm" onClick={onSwitchToImport}>
              Go to Excel Import
            </AppButton>
          </div>
        </AppCard>
      ) : (
        <div className="portal-stack" style={{ gap: '18px' }}>
          {questions.map((question) => {
            const sortedOptions = [...question.options].sort(
              (a, b) => a.optionOrder - b.optionOrder
            );

            return (
              <AppCard key={question.id} variant="surface" accent="blue" padding="md">
                <div className="admin-question-card">
                  <div className="admin-phase-header">
                    <div className="admin-phase-badges" style={{ marginBottom: 0 }}>
                      <AppBadge tone="blue" dot>
                        Q#{question.questionOrder}
                      </AppBadge>
                      <AppBadge tone="success">+{question.marks} MARKS</AppBadge>
                      <AppBadge tone={question.negativeMarks > 0 ? 'gold' : 'neutral'}>
                        -{question.negativeMarks} NEGATIVE
                      </AppBadge>
                      {question.category && (
                        <AppBadge tone="magenta">{question.category}</AppBadge>
                      )}
                      {!question.active && <AppBadge tone="danger">INACTIVE</AppBadge>}
                    </div>

                    <AppButton
                      variant="danger"
                      size="sm"
                      leftIcon={<Trash2 size={14} />}
                      disabled={attemptsExist}
                      title={
                        attemptsExist
                          ? 'Cannot delete questions after attempts exist'
                          : 'Delete question'
                      }
                      onClick={() => {
                        setDeleteError(null);
                        setSuccessMessage(null);
                        setDeletingTarget(question);
                      }}
                    >
                      Delete Question
                    </AppButton>
                  </div>

                  <p className="admin-question-text">{question.questionText}</p>

                  <div className="admin-option-grid">
                    {sortedOptions.map((option) => (
                      <div
                        key={option.id}
                        className={`admin-option-item ${option.correct ? 'correct' : ''}`}
                      >
                        <div style={{ display: 'flex', alignItems: 'flex-start', gap: '10px' }}>
                          <span className="admin-option-label">{option.optionLabel}</span>
                          <span>{option.optionText}</span>
                        </div>
                        {option.correct && (
                          <AppBadge tone="success" icon={<CheckCircle2 size={12} />}>
                            CORRECT
                          </AppBadge>
                        )}
                      </div>
                    ))}
                  </div>
                </div>
              </AppCard>
            );
          })}
        </div>
      )}

      <AppModal
        open={deletingTarget !== null}
        onClose={() => {
          if (!isDeleting) {
            setDeletingTarget(null);
            setDeleteError(null);
          }
        }}
        closeOnBackdrop={!isDeleting}
        eyebrow="CONFIRM DELETION"
        title={
          deletingTarget
            ? `Delete Question #${deletingTarget.questionOrder}?`
            : 'Delete Question?'
        }
        footer={
          <>
            <AppButton
              variant="secondary"
              disabled={isDeleting}
              onClick={() => {
                setDeletingTarget(null);
                setDeleteError(null);
              }}
            >
              Cancel
            </AppButton>
            <AppButton
              variant="danger"
              loading={isDeleting}
              disabled={isDeleting}
              leftIcon={<Trash2 size={14} />}
              onClick={() => void handleConfirmDelete()}
            >
              {isDeleting ? 'Deleting...' : 'Delete Question'}
            </AppButton>
          </>
        }
      >
        <div className="ds-form">
          {deleteError && (
            <AppAlert tone="danger" title="Delete failed">
              {deleteError}
            </AppAlert>
          )}
          <p style={{ margin: 0, fontSize: '0.92rem', color: 'var(--ink-secondary)', lineHeight: 1.6 }}>
            This permanently deletes Question #{deletingTarget?.questionOrder} and its four options
            from <strong>{quiz.title}</strong>. This action cannot be undone.
          </p>
          {deletingTarget && (
            <div
              style={{
                padding: '12px 14px',
                borderRadius: '8px',
                border: '1px solid var(--border-light)',
                background: 'var(--bg-soft)',
                fontSize: '0.88rem',
                color: 'var(--ink-primary)',
                whiteSpace: 'pre-wrap',
              }}
            >
              {deletingTarget.questionText}
            </div>
          )}
        </div>
      </AppModal>
    </div>
  );
};

export default QuizQuestionsPanel;
