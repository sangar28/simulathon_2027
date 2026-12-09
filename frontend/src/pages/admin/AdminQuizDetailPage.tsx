import React, { useCallback, useEffect, useState } from 'react';
import { Link, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import {
  ArrowLeft,
  Edit3,
  FileSpreadsheet,
  ListChecks,
  RefreshCw,
  Trash2,
} from 'lucide-react';
import { QuizDeleteModal } from '../../components/admin/QuizDeleteModal';
import { QuizExcelImportPanel } from '../../components/admin/QuizExcelImportPanel';
import { QuizFormModal } from '../../components/admin/QuizFormModal';
import { QuizQuestionsPanel } from '../../components/admin/QuizQuestionsPanel';
import {
  AppAlert,
  AppBadge,
  AppButton,
  AppCard,
  AppSectionHeader,
  AppSpecTable,
} from '../../components/ui';
import type { AppBadgeTone } from '../../components/ui';
import { useAdminAuth } from '../../context/AdminAuthContext';
import {
  getAdminQuiz,
  listAdminQuizQuestions,
  listQuizImports,
} from '../../services/adminQuizService';
import { ApiClientError } from '../../services/apiClient';
import type {
  AdminQuiz,
  AdminQuizQuestion,
  QuizImportSummaryResponse,
  QuizStatus,
} from '../../types/admin';
import { formatDateTimeDisplay } from '../../utils/adminDateTime';

type QuizDetailTab = 'questions' | 'import';

const QUIZ_STATUS_TONE: Record<QuizStatus, AppBadgeTone> = {
  DRAFT: 'neutral',
  SCHEDULED: 'gold',
  OPEN: 'success',
  CLOSED: 'danger',
  ARCHIVED: 'neutral',
};

export const AdminQuizDetailPage: React.FC = () => {
  const { quizId } = useParams<{ quizId: string }>();
  const navigate = useNavigate();
  const [searchParams, setSearchParams] = useSearchParams();
  const { accessToken } = useAdminAuth();

  const activeTab: QuizDetailTab =
    searchParams.get('tab') === 'import' ? 'import' : 'questions';

  const [quiz, setQuiz] = useState<AdminQuiz | null>(null);
  const [isLoadingQuiz, setIsLoadingQuiz] = useState(true);
  const [quizError, setQuizError] = useState<string | null>(null);

  const [questions, setQuestions] = useState<AdminQuizQuestion[]>([]);
  const [isLoadingQuestions, setIsLoadingQuestions] = useState(true);
  const [questionsError, setQuestionsError] = useState<string | null>(null);

  const [imports, setImports] = useState<QuizImportSummaryResponse[]>([]);
  const [isLoadingImports, setIsLoadingImports] = useState(true);
  const [importsError, setImportsError] = useState<string | null>(null);

  const [editModalOpen, setEditModalOpen] = useState(false);
  const [editSuccess, setEditSuccess] = useState<string | null>(null);

  const [deleteModalOpen, setDeleteModalOpen] = useState(false);

  const loadQuiz = useCallback(
    async (signal?: AbortSignal) => {
      if (!accessToken || !quizId) return;
      setIsLoadingQuiz(true);
      setQuizError(null);
      try {
        const result = await getAdminQuiz(quizId, accessToken, signal);
        setQuiz(result);
      } catch (err) {
        if (signal?.aborted) return;
        setQuizError(
          err instanceof ApiClientError ? err.message : 'Unable to load quiz details.'
        );
      } finally {
        if (!signal?.aborted) {
          setIsLoadingQuiz(false);
        }
      }
    },
    [accessToken, quizId]
  );

  const loadQuestions = useCallback(
    async (signal?: AbortSignal) => {
      if (!accessToken || !quizId) return;
      setIsLoadingQuestions(true);
      setQuestionsError(null);
      try {
        const result = await listAdminQuizQuestions(quizId, accessToken, signal);
        setQuestions(result);
      } catch (err) {
        if (signal?.aborted) return;
        setQuestionsError(
          err instanceof ApiClientError ? err.message : 'Unable to load quiz questions.'
        );
      } finally {
        if (!signal?.aborted) {
          setIsLoadingQuestions(false);
        }
      }
    },
    [accessToken, quizId]
  );

  const loadImports = useCallback(
    async (signal?: AbortSignal) => {
      if (!accessToken || !quizId) return;
      setIsLoadingImports(true);
      setImportsError(null);
      try {
        const result = await listQuizImports(quizId, accessToken, signal);
        setImports(result);
      } catch (err) {
        if (signal?.aborted) return;
        setImportsError(
          err instanceof ApiClientError ? err.message : 'Unable to load import history.'
        );
      } finally {
        if (!signal?.aborted) {
          setIsLoadingImports(false);
        }
      }
    },
    [accessToken, quizId]
  );

  const refreshAll = useCallback(async () => {
    await Promise.all([loadQuiz(), loadQuestions(), loadImports()]);
  }, [loadQuiz, loadQuestions, loadImports]);

  useEffect(() => {
    const controller = new AbortController();
    void Promise.all([
      loadQuiz(controller.signal),
      loadQuestions(controller.signal),
      loadImports(controller.signal),
    ]);
    return () => controller.abort();
  }, [loadQuiz, loadQuestions, loadImports]);

  const setTab = (tab: QuizDetailTab) => {
    setSearchParams({ tab }, { replace: true });
  };

  if (isLoadingQuiz && !quiz) {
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
          <span>Loading quiz details...</span>
        </div>
      </AppCard>
    );
  }

  if (quizError || !quiz) {
    return (
      <div className="portal-stack">
        <AppCard variant="surface" accent="amber" padding="lg">
          <AppAlert tone="danger" title="Quiz Unavailable">
            {quizError ?? 'The requested quiz could not be found.'}
          </AppAlert>
          <div className="admin-action-row" style={{ marginTop: '18px' }}>
            <Link to="/admin/quizzes" className="btn-secondary btn-sm ds-btn ds-focusable">
              <ArrowLeft size={14} />
              <span>Back to Quizzes</span>
            </Link>
            <AppButton variant="primary" size="sm" onClick={() => void loadQuiz()}>
              Retry
            </AppButton>
          </div>
        </AppCard>
      </div>
    );
  }

  return (
    <div className="portal-stack">
      <AppCard variant="surface" accent="blue" padding="lg">
        <div style={{ marginBottom: '16px' }}>
          <Link to="/admin/quizzes" className="inline-link ds-focusable">
            <ArrowLeft size={15} />
            <span>Back to Quiz Management</span>
          </Link>
        </div>

        <AppSectionHeader
          eyebrow={`${quiz.phaseCode} · ${quiz.phaseTitle}`}
          title={quiz.title}
          subtitle={quiz.description ?? undefined}
          headingAs="h2"
          actions={
            <div className="admin-action-row">
              <AppBadge tone={QUIZ_STATUS_TONE[quiz.status]} dot>
                {quiz.status}
              </AppBadge>
              <AppButton
                variant="secondary"
                size="sm"
                leftIcon={<RefreshCw size={14} />}
                onClick={() => void refreshAll()}
              >
                Refresh
              </AppButton>
              <AppButton
                variant="primary"
                size="sm"
                leftIcon={<Edit3 size={14} />}
                onClick={() => {
                  setEditSuccess(null);
                  setEditModalOpen(true);
                }}
              >
                Edit Quiz
              </AppButton>
              <AppButton
                variant="danger"
                size="sm"
                leftIcon={<Trash2 size={14} />}
                onClick={() => setDeleteModalOpen(true)}
              >
                Delete Quiz
              </AppButton>
            </div>
          }
        />

        {editSuccess && (
          <div style={{ marginTop: '18px' }}>
            <AppAlert
              tone="success"
              title="Quiz Updated"
              onDismiss={() => setEditSuccess(null)}
            >
              {editSuccess}
            </AppAlert>
          </div>
        )}

        <div style={{ marginTop: '20px' }}>
          <AppSpecTable
            rows={[
              {
                label: 'Schedule Window',
                value: `${formatDateTimeDisplay(quiz.openAt)} → ${formatDateTimeDisplay(
                  quiz.closeAt
                )}`,
                mono: true,
              },
              {
                label: 'Duration & Attempts',
                value: `${quiz.durationMinutes} min · Max ${quiz.maxAttempts} attempt(s) · ${quiz.attemptCount} recorded`,
                mono: true,
              },
              {
                label: 'Scoring',
                value: `${quiz.totalMarks} total · ${quiz.qualifyingMark} qualifying · ${
                  quiz.negativeMarkingEnabled
                    ? `-${quiz.defaultNegativeMarks} negative`
                    : 'No negative marking'
                }`,
                mono: true,
              },
              {
                label: 'Active Questions',
                value: String(quiz.activeQuestionCount),
                mono: true,
              },
            ]}
          />
        </div>

        <div style={{ marginTop: '22px' }}>
          <div className="admin-tab-bar" role="tablist" aria-label="Quiz Management Views">
            <button
              type="button"
              role="tab"
              aria-selected={activeTab === 'questions'}
              className={`admin-tab-btn ds-focusable ${activeTab === 'questions' ? 'active' : ''}`}
              onClick={() => setTab('questions')}
            >
              <ListChecks size={15} />
              <span>Questions ({questions.length})</span>
            </button>
            <button
              type="button"
              role="tab"
              aria-selected={activeTab === 'import'}
              className={`admin-tab-btn ds-focusable ${activeTab === 'import' ? 'active' : ''}`}
              onClick={() => setTab('import')}
            >
              <FileSpreadsheet size={15} />
              <span>Excel Import ({imports.length})</span>
            </button>
          </div>
        </div>
      </AppCard>

      {activeTab === 'questions' ? (
        <QuizQuestionsPanel
          quiz={quiz}
          questions={questions}
          isLoading={isLoadingQuestions}
          error={questionsError}
          onRetry={() => void loadQuestions()}
          onSwitchToImport={() => setTab('import')}
          onQuestionDeleted={async () => {
            await Promise.all([loadQuiz(), loadQuestions()]);
          }}
        />
      ) : (
        <QuizExcelImportPanel
          quiz={quiz}
          imports={imports}
          isLoadingImports={isLoadingImports}
          importsError={importsError}
          onRetryImports={() => void loadImports()}
          onImportConfirmed={async () => {
            await Promise.all([loadQuiz(), loadQuestions(), loadImports()]);
          }}
        />
      )}

      <QuizFormModal
        open={editModalOpen}
        mode="edit"
        quiz={quiz}
        onClose={() => setEditModalOpen(false)}
        onSaved={async (saved) => {
          setEditModalOpen(false);
          setEditSuccess(`Quiz "${saved.title}" configuration updated.`);
          await loadQuiz();
        }}
      />

      <QuizDeleteModal
        open={deleteModalOpen}
        quiz={quiz}
        onClose={() => setDeleteModalOpen(false)}
        onDeleted={() => {
          setDeleteModalOpen(false);
          navigate('/admin/quizzes', { replace: true });
        }}
        onArchived={async (archived) => {
          setDeleteModalOpen(false);
          setEditSuccess(
            `Quiz "${archived.title}" archived safely. Existing participant attempts and team results are preserved.`
          );
          await loadQuiz();
        }}
      />
    </div>
  );
};

export default AdminQuizDetailPage;
