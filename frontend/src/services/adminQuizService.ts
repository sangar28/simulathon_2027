import {
  BlobDownloadResult,
  deleteJson,
  downloadBlob,
  getJson,
  postFormData,
  postJson,
  putJson,
  requestJson,
} from './apiClient';
import type {
  AdminQuiz,
  AdminQuizCreateRequest,
  AdminQuizQuestion,
  AdminQuizUpdateRequest,
  PhaseCode,
  QuizImportPreviewResponse,
  QuizImportSummaryResponse,
} from '../types/admin';

export async function listAdminQuizzes(
  token: string,
  phaseCode?: PhaseCode,
  signal?: AbortSignal
): Promise<AdminQuiz[]> {
  const query = phaseCode ? `?phaseCode=${encodeURIComponent(phaseCode)}` : '';
  return getJson<AdminQuiz[]>(`/api/v1/admin/quizzes${query}`, {
    token,
    signal,
    authScope: 'admin',
  });
}

export async function getAdminQuiz(
  quizId: string,
  token: string,
  signal?: AbortSignal
): Promise<AdminQuiz> {
  return getJson<AdminQuiz>(`/api/v1/admin/quizzes/${encodeURIComponent(quizId)}`, {
    token,
    signal,
    authScope: 'admin',
  });
}

export async function createAdminQuiz(
  payload: AdminQuizCreateRequest,
  token: string,
  signal?: AbortSignal
): Promise<AdminQuiz> {
  return postJson<AdminQuizCreateRequest, AdminQuiz>('/api/v1/admin/quizzes', payload, {
    token,
    signal,
    authScope: 'admin',
  });
}

export async function updateAdminQuiz(
  quizId: string,
  payload: AdminQuizUpdateRequest,
  token: string,
  signal?: AbortSignal
): Promise<AdminQuiz> {
  return putJson<AdminQuizUpdateRequest, AdminQuiz>(
    `/api/v1/admin/quizzes/${encodeURIComponent(quizId)}`,
    payload,
    {
      token,
      signal,
      authScope: 'admin',
    }
  );
}

export async function deleteAdminQuiz(
  quizId: string,
  token: string,
  signal?: AbortSignal
): Promise<void> {
  return deleteJson<void>(
    `/api/v1/admin/quizzes/${encodeURIComponent(quizId)}`,
    {
      token,
      signal,
      authScope: 'admin',
    }
  );
}

export async function listAdminQuizQuestions(
  quizId: string,
  token: string,
  signal?: AbortSignal
): Promise<AdminQuizQuestion[]> {
  return getJson<AdminQuizQuestion[]>(
    `/api/v1/admin/quizzes/${encodeURIComponent(quizId)}/questions`,
    {
      token,
      signal,
      authScope: 'admin',
    }
  );
}

export async function deleteAdminQuizQuestion(
  quizId: string,
  questionId: string,
  token: string,
  signal?: AbortSignal
): Promise<void> {
  return deleteJson<void>(
    `/api/v1/admin/quizzes/${encodeURIComponent(quizId)}/questions/${encodeURIComponent(
      questionId
    )}`,
    {
      token,
      signal,
      authScope: 'admin',
    }
  );
}

export async function downloadQuizTemplate(
  token: string,
  signal?: AbortSignal
): Promise<BlobDownloadResult> {
  return downloadBlob('/api/v1/admin/quizzes/template', {
    token,
    signal,
    authScope: 'admin',
    accept: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
  });
}

export async function previewQuizExcelImport(
  quizId: string,
  file: File,
  token: string,
  signal?: AbortSignal
): Promise<QuizImportPreviewResponse> {
  const formData = new FormData();
  formData.append('file', file);

  return postFormData<QuizImportPreviewResponse>(
    `/api/v1/admin/quizzes/${encodeURIComponent(quizId)}/imports/preview`,
    formData,
    {
      token,
      signal,
      authScope: 'admin',
    }
  );
}

export async function confirmQuizExcelImport(
  quizId: string,
  importId: string,
  token: string,
  signal?: AbortSignal
): Promise<QuizImportSummaryResponse> {
  return requestJson<QuizImportSummaryResponse>(
    `/api/v1/admin/quizzes/${encodeURIComponent(quizId)}/imports/${encodeURIComponent(
      importId
    )}/confirm`,
    {
      method: 'POST',
      token,
      signal,
      authScope: 'admin',
    }
  );
}

export async function listQuizImports(
  quizId: string,
  token: string,
  signal?: AbortSignal
): Promise<QuizImportSummaryResponse[]> {
  return getJson<QuizImportSummaryResponse[]>(
    `/api/v1/admin/quizzes/${encodeURIComponent(quizId)}/imports`,
    {
      token,
      signal,
      authScope: 'admin',
    }
  );
}
