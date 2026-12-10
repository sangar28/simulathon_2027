import {
  deleteJson,
  downloadBlob,
  getJson,
  postJson,
  putBinaryChunk,
  putJson,
  type BlobDownloadResult,
} from './apiClient';
import type {
  InitiateRound2UploadRequest,
  InitiateRound2UploadResponse,
  Round2ParticipantWorkspace,
  Round2Policy,
  SaveRound2DraftRequest,
  UploadChunkResponse,
} from '../types/round2';

const BASE = '/api/v1/participant/phases/ROUND_2';

export async function getRound2Workspace(
  token: string,
  signal?: AbortSignal
): Promise<Round2ParticipantWorkspace> {
  return getJson<Round2ParticipantWorkspace>(`${BASE}/submission`, {
    token,
    signal,
    authScope: 'participant',
  });
}

export async function getRound2ParticipantPolicy(
  token: string,
  signal?: AbortSignal
): Promise<Round2Policy> {
  return getJson<Round2Policy>(`${BASE}/policy`, {
    token,
    signal,
    authScope: 'participant',
  });
}

export async function saveRound2Draft(
  payload: SaveRound2DraftRequest,
  token: string
): Promise<Round2ParticipantWorkspace> {
  return putJson<SaveRound2DraftRequest, Round2ParticipantWorkspace>(
    `${BASE}/submission/draft`,
    payload,
    {
      token,
      authScope: 'participant',
    }
  );
}

export async function initiateRound2Upload(
  payload: InitiateRound2UploadRequest,
  token: string,
  signal?: AbortSignal
): Promise<InitiateRound2UploadResponse> {
  return postJson<InitiateRound2UploadRequest, InitiateRound2UploadResponse>(
    `${BASE}/submission/files/initiate`,
    payload,
    {
      token,
      signal,
      authScope: 'participant',
    }
  );
}

export async function uploadRound2FileChunk(
  fileId: string,
  offset: number,
  chunk: Blob,
  token: string,
  onProgress?: (loadedBytes: number, totalBytes: number) => void,
  signal?: AbortSignal
): Promise<UploadChunkResponse> {
  return putBinaryChunk<UploadChunkResponse>(
    `${BASE}/submission/files/${encodeURIComponent(fileId)}/chunk?offset=${offset}`,
    chunk,
    {
      token,
      signal,
      authScope: 'participant',
      onProgress,
    }
  );
}

export async function confirmRound2Upload(
  fileId: string,
  token: string,
  signal?: AbortSignal
): Promise<Round2ParticipantWorkspace> {
  return postJson<Record<string, never>, Round2ParticipantWorkspace>(
    `${BASE}/submission/files/${encodeURIComponent(fileId)}/confirm`,
    {},
    {
      token,
      signal,
      authScope: 'participant',
    }
  );
}

export async function retryRound2Upload(
  fileId: string,
  token: string
): Promise<InitiateRound2UploadResponse> {
  return postJson<Record<string, never>, InitiateRound2UploadResponse>(
    `${BASE}/submission/files/${encodeURIComponent(fileId)}/retry`,
    {},
    {
      token,
      authScope: 'participant',
    }
  );
}

export async function cancelRound2Upload(
  fileId: string,
  token: string
): Promise<Round2ParticipantWorkspace> {
  return postJson<Record<string, never>, Round2ParticipantWorkspace>(
    `${BASE}/submission/files/${encodeURIComponent(fileId)}/cancel`,
    {},
    {
      token,
      authScope: 'participant',
    }
  );
}

export async function removeRound2File(
  fileId: string,
  token: string
): Promise<Round2ParticipantWorkspace> {
  return deleteJson<Round2ParticipantWorkspace>(
    `${BASE}/submission/files/${encodeURIComponent(fileId)}`,
    {
      token,
      authScope: 'participant',
    }
  );
}

export async function finalizeRound2Submission(
  payload: SaveRound2DraftRequest | undefined,
  token: string
): Promise<Round2ParticipantWorkspace> {
  return postJson<SaveRound2DraftRequest | undefined, Round2ParticipantWorkspace>(
    `${BASE}/submission/submit`,
    payload,
    {
      token,
      authScope: 'participant',
    }
  );
}

export async function downloadParticipantRound2File(
  fileId: string,
  inline: boolean,
  token: string,
  signal?: AbortSignal
): Promise<BlobDownloadResult> {
  return downloadBlob(
    `${BASE}/submission/files/${encodeURIComponent(fileId)}/download?inline=${inline ? 'true' : 'false'}`,
    {
      token,
      signal,
      authScope: 'participant',
    }
  );
}
