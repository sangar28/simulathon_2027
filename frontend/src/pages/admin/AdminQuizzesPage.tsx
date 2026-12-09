import React, { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Edit3,
  FileSpreadsheet,
  ListChecks,
  Plus,
  RefreshCw,
  Trash2,
} from 'lucide-react';
import { QuizDeleteModal } from '../../components/admin/QuizDeleteModal';
import { QuizFormModal } from '../../components/admin/QuizFormModal';
import {
  AppAlert,
  AppBadge,
  AppButton,
  AppCard,
  AppSectionHeader,
  AppSelect,
  AppSpecTable,
} from '../../components/ui';
import type { AppBadgeTone } from '../../components/ui';
import { useAdminAuth } from '../../context/AdminAuthContext';
import { listAdminPhases } from '../../services/adminPhaseService';
import { listAdminQuizzes } from '../../services/adminQuizService';
import { ApiClientError } from '../../services/apiClient';
import type {
  AdminQuiz,
  CompetitionPhase,
  PhaseCode,
  QuizStatus,
} from '../../types/admin';
import { formatDateTimeDisplay } from '../../utils/adminDateTime';

const QUIZ_STATUS_TONE: Record<QuizStatus, AppBadgeTone> = {
  DRAFT: 'neutral',
  SCHEDULED: 'gold',
  OPEN: 'success',
  CLOSED: 'danger',
  ARCHIVED: 'neutral',
};

const PHASE_FILTER_OPTIONS = [
  { value: '', label: 'All Competition Phases' },
  { value: 'ROUND_1', label: 'ROUND_1 — Round 1' },
  { value: 'ROUND_2', label: 'ROUND_2 — Round 2' },
  { value: 'ROUND_3', label: 'ROUND_3 — Round 3' },
];

export const AdminQuizzesPage: React.FC = () => {
  const { accessToken } = useAdminAuth();

  const [quizzes, setQuizzes] = useState<AdminQuiz[]>([]);
  const [phases, setPhases] = useState<CompetitionPhase[]>([]);
  const [phaseFilter, setPhaseFilter] = useState<PhaseCode | ''>('');
  const [isLoading, setIsLoading] = useState<boolean>(true);
  const [isRefreshing, setIsRefreshing] = useState<boolean>(false);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [successMessage, setSuccessMessage] = useState<string | null>(null);

  const [modalMode, setModalMode] = useState<'create' | 'edit'>('create');
  const [modalOpen, setModalOpen] = useState<boolean>(false);
  const [editingQuiz, setEditingQuiz] = useState<AdminQuiz | null>(null);

  const [deletingQuiz, setDeletingQuiz] = useState<AdminQuiz | null>(null);

  const loadData = useCallback(
    async (options: { backgroundRefresh?: boolean; signal?: AbortSignal } = {}) => {
      if (!accessToken) {
        setIsLoading(false);
        setIsRefreshing(false);
        return;
      }

      if (options.backgroundRefresh) {
        setIsRefreshing(true);
      } else {
        setIsLoading(true);
      }
      setLoadError(null);

      try {
        const [quizList, phaseList] = await Promise.all([
          listAdminQuizzes(
            accessToken,
            phaseFilter || undefined,
            options.signal
          ),
          listAdminPhases(accessToken, options.signal).catch(() => [] as CompetitionPhase[]),
        ]);
        setQuizzes(quizList);
        if (phaseList.length > 0) {
          setPhases(phaseList);
        }
      } catch (err) {
        if (options.signal?.aborted) return;
        if (err instanceof ApiClientError && err.isNetworkError && err.message === 'Request cancelled.') {
          return;
        }
        setLoadError(
          err instanceof ApiClientError
            ? err.message
            : 'Failed to load quizzes from the backend.'
        );
      } finally {
        if (!options.signal?.aborted) {
          setIsLoading(false);
          setIsRefreshing(false);
        }
      }
    },
    [accessToken, phaseFilter]
  );

  useEffect(() => {
    const controller = new AbortController();
    void loadData({ signal: controller.signal });
    return () => controller.abort();
  }, [loadData]);

  const handleOpenCreate = () => {
    setSuccessMessage(null);
    setModalMode('create');
    setEditingQuiz(null);
    setModalOpen(true);
  };

  const handleOpenEdit = (quiz: AdminQuiz) => {
    setSuccessMessage(null);
    setModalMode('edit');
    setEditingQuiz(quiz);
    setModalOpen(true);
  };

  const handleQuizSaved = async (saved: AdminQuiz, mode: 'create' | 'edit') => {
    setModalOpen(false);
    setEditingQuiz(null);
    setSuccessMessage(
      mode === 'create'
        ? `Quiz "${saved.title}" created under ${saved.phaseCode}.`
        : `Quiz "${saved.title}" updated successfully.`
    );
    await loadData({ backgroundRefresh: true });
  };

  return (
    <div className="portal-stack">
      <AppCard variant="surface" accent="blue" padding="lg">
        <AppSectionHeader
          eyebrow="ASSESSMENT ENGINE"
          title="Quiz Management"
          subtitle="Create and configure competition quizzes, manage active questions, download the Excel template, and import question papers."
          headingAs="h2"
          actions={
            <div className="admin-action-row">
              <AppButton
                variant="secondary"
                size="sm"
                loading={isRefreshing}
                disabled={isLoading || isRefreshing}
                leftIcon={<RefreshCw size={14} />}
                onClick={() => void loadData({ backgroundRefresh: true })}
              >
                {isRefreshing ? 'Refreshing...' : 'Refresh'}
              </AppButton>
              <AppButton
                variant="primary"
                size="sm"
                leftIcon={<Plus size={15} />}
                onClick={handleOpenCreate}
              >
                Create Quiz
              </AppButton>
            </div>
          }
        />

        <div className="admin-toolbar" style={{ marginTop: '20px' }}>
          <div style={{ minWidth: '240px', maxWidth: '320px', width: '100%' }}>
            <AppSelect
              label="Filter by Competition Phase"
              options={PHASE_FILTER_OPTIONS}
              value={phaseFilter}
              onChange={(e) => setPhaseFilter((e.target.value as PhaseCode | '') ?? '')}
            />
          </div>

          <AppBadge tone="neutral">
            {quizzes.length} {quizzes.length === 1 ? 'QUIZ' : 'QUIZZES'}
          </AppBadge>
        </div>

        {successMessage && (
          <div style={{ marginTop: '18px' }}>
            <AppAlert
              tone="success"
              title="Quiz Saved"
              onDismiss={() => setSuccessMessage(null)}
            >
              {successMessage}
            </AppAlert>
          </div>
        )}

        {loadError && (
          <div style={{ marginTop: '18px' }}>
            <AppAlert tone="danger" title="Failed to load quizzes">
              <div
                style={{
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'space-between',
                  gap: '12px',
                  flexWrap: 'wrap',
                }}
              >
                <span>{loadError}</span>
                <AppButton variant="secondary" size="sm" onClick={() => void loadData()}>
                  Retry
                </AppButton>
              </div>
            </AppAlert>
          </div>
        )}
      </AppCard>

      {isLoading && (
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
            <span>Loading quizzes...</span>
          </div>
        </AppCard>
      )}

      {!isLoading && !loadError && quizzes.length === 0 && (
        <AppCard variant="surface" accent="amber" padding="lg">
          <div className="admin-empty-state" role="status">
            <div className="admin-empty-icon" aria-hidden="true">
              <FileSpreadsheet size={20} />
            </div>
            <h3 className="admin-empty-title">No quizzes found</h3>
            <p className="admin-empty-copy">
              {phaseFilter
                ? `No quizzes are configured under ${phaseFilter} yet.`
                : 'No competition quizzes have been created yet. Create your first quiz to configure scoring and import questions.'}
            </p>
            <AppButton
              variant="primary"
              size="sm"
              leftIcon={<Plus size={14} />}
              onClick={handleOpenCreate}
            >
              Create Quiz
            </AppButton>
          </div>
        </AppCard>
      )}

      {!isLoading && quizzes.length > 0 && (
        <div className="portal-stack">
          {quizzes.map((quiz) => (
            <AppCard
              key={quiz.id}
              variant="surface"
              accent={quiz.status === 'OPEN' ? 'blue' : 'amber'}
              padding="lg"
            >
              <div className="admin-phase-header">
                <div style={{ minWidth: 0, flex: '1 1 320px' }}>
                  <div className="admin-phase-badges">
                    <AppBadge tone="blue" dot>
                      {quiz.phaseCode} · {quiz.phaseTitle}
                    </AppBadge>
                    <AppBadge tone={QUIZ_STATUS_TONE[quiz.status]} dot>
                      {quiz.status}
                    </AppBadge>
                    <AppBadge tone="neutral">
                      {quiz.activeQuestionCount}{' '}
                      {quiz.activeQuestionCount === 1 ? 'QUESTION' : 'QUESTIONS'}
                    </AppBadge>
                    {quiz.attemptCount > 0 && (
                      <AppBadge tone="gold">
                        {quiz.attemptCount} ATTEMPT{quiz.attemptCount === 1 ? '' : 'S'} RECORDED
                      </AppBadge>
                    )}
                  </div>

                  <h3 className="admin-phase-title">{quiz.title}</h3>
                  {quiz.description && (
                    <p className="admin-phase-description">{quiz.description}</p>
                  )}
                </div>

                <div className="admin-action-row">
                  <AppButton
                    variant="secondary"
                    size="sm"
                    leftIcon={<Edit3 size={14} />}
                    onClick={() => handleOpenEdit(quiz)}
                  >
                    Edit Quiz
                  </AppButton>
                  <Link
                    to={`/admin/quizzes/${quiz.id}?tab=questions`}
                    className="btn-secondary btn-sm ds-btn ds-focusable"
                  >
                    <ListChecks size={14} />
                    <span>View Questions</span>
                  </Link>
                  <Link
                    to={`/admin/quizzes/${quiz.id}?tab=import`}
                    className="btn-primary btn-sm ds-btn ds-focusable"
                  >
                    <FileSpreadsheet size={14} />
                    <span>Manage Excel Import</span>
                  </Link>
                  <AppButton
                    variant="danger"
                    size="sm"
                    leftIcon={<Trash2 size={14} />}
                    onClick={() => {
                      setSuccessMessage(null);
                      setDeletingQuiz(quiz);
                    }}
                  >
                    Delete Quiz
                  </AppButton>
                </div>
              </div>

              <div style={{ marginTop: '18px' }}>
                <AppSpecTable
                  rows={[
                    {
                      label: 'Duration',
                      value: `${quiz.durationMinutes} minutes`,
                      mono: true,
                    },
                    {
                      label: 'Total Marks / Qualifying',
                      value: `${quiz.totalMarks} total · ${quiz.qualifyingMark} qualifying`,
                      mono: true,
                    },
                    {
                      label: 'Questions & Attempts',
                      value: `${quiz.activeQuestionCount} active · Max ${quiz.maxAttempts} attempt(s)`,
                      mono: true,
                    },
                    {
                      label: 'Negative Marking',
                      value: quiz.negativeMarkingEnabled
                        ? `Enabled (-${quiz.defaultNegativeMarks} default)`
                        : 'Disabled',
                    },
                    {
                      label: 'Opening Date & Time',
                      value: formatDateTimeDisplay(quiz.openAt),
                      mono: true,
                    },
                    {
                      label: 'Closing Date & Time',
                      value: formatDateTimeDisplay(quiz.closeAt),
                      mono: true,
                    },
                  ]}
                />
              </div>
            </AppCard>
          ))}
        </div>
      )}

      <QuizFormModal
        open={modalOpen}
        mode={modalMode}
        quiz={editingQuiz}
        phases={phases}
        onClose={() => setModalOpen(false)}
        onSaved={(saved, mode) => void handleQuizSaved(saved, mode)}
      />

      <QuizDeleteModal
        open={deletingQuiz !== null}
        quiz={deletingQuiz}
        onClose={() => setDeletingQuiz(null)}
        onDeleted={async (deleted) => {
          setDeletingQuiz(null);
          setSuccessMessage(`Quiz "${deleted.title}" has been safely deleted.`);
          await loadData({ backgroundRefresh: true });
        }}
        onArchived={async (archived) => {
          setDeletingQuiz(null);
          setSuccessMessage(
            `Quiz "${archived.title}" has been archived. All existing attempts and team results were preserved.`
          );
          await loadData({ backgroundRefresh: true });
        }}
      />
    </div>
  );
};

export default AdminQuizzesPage;
