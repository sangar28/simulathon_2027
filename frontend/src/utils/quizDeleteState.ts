import type { AdminQuiz, AdminQuizUpdateRequest } from '../types/admin';

export interface QuizDeleteDialogState {
  isDeletionBlocked: boolean;
  canConfirmDelete: boolean;
  canArchiveQuiz: boolean;
  isAlreadyArchived: boolean;
}

export function resolveQuizDeleteDialogState(
  quiz: Pick<AdminQuiz, 'attemptCount' | 'status'> | null,
  backendRejectedWithConflict: boolean
): QuizDeleteDialogState {
  const hasRecordedAttempts = Boolean(quiz && quiz.attemptCount > 0);
  const isDeletionBlocked = backendRejectedWithConflict || hasRecordedAttempts;
  const isAlreadyArchived = quiz?.status === 'ARCHIVED';

  return {
    isDeletionBlocked,
    canConfirmDelete: Boolean(quiz) && !isDeletionBlocked,
    canArchiveQuiz: Boolean(quiz) && isDeletionBlocked && !isAlreadyArchived,
    isAlreadyArchived,
  };
}

export function buildArchiveQuizPayload(quiz: AdminQuiz): AdminQuizUpdateRequest {
  return {
    title: quiz.title,
    description: quiz.description,
    instructions: quiz.instructions,
    status: 'ARCHIVED',
    durationMinutes: quiz.durationMinutes,
    openAt: quiz.openAt,
    closeAt: quiz.closeAt,
    totalMarks: quiz.totalMarks,
    defaultMarksPerQuestion: quiz.defaultMarksPerQuestion,
    qualifyingMark: quiz.qualifyingMark,
    negativeMarkingEnabled: quiz.negativeMarkingEnabled,
    defaultNegativeMarks: quiz.defaultNegativeMarks,
    maxAttempts: quiz.maxAttempts,
    randomizeQuestions: quiz.randomizeQuestions,
    randomizeOptions: quiz.randomizeOptions,
    zeroForUnanswered: quiz.zeroForUnanswered,
    resultsVisibleImmediately: quiz.resultsVisibleImmediately,
    resultsPublished: quiz.resultsPublished,
    fullscreenRequired: quiz.fullscreenRequired,
    tabSwitchWarningsEnabled: quiz.tabSwitchWarningsEnabled,
    maxPermittedViolations: quiz.maxPermittedViolations,
    violationResponsePolicy: quiz.violationResponsePolicy,
  };
}
