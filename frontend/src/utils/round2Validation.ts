import type {
  EvaluationCriterionItem,
  Round2ParticipantWorkspace,
  Round2Policy,
} from '../types/round2.ts';

export function formatBytesDisplay(bytes: number | null | undefined): string {
  if (bytes === null || bytes === undefined || !Number.isFinite(bytes) || bytes < 0) {
    return '0 B';
  }
  if (bytes < 1024) {
    return `${bytes} B`;
  }
  const kb = bytes / 1024;
  if (kb < 1024) {
    return `${kb.toFixed(1)} KB`;
  }
  const mb = kb / 1024;
  if (mb < 1024) {
    return `${mb.toFixed(2)} MB`;
  }
  return `${(mb / 1024).toFixed(2)} GB`;
}

export function extractFileExtension(filename: string): string {
  const trimmed = filename.trim();
  const lastSlash = Math.max(trimmed.lastIndexOf('/'), trimmed.lastIndexOf('\\'));
  const base = lastSlash >= 0 ? trimmed.slice(lastSlash + 1) : trimmed;
  const dotIdx = base.lastIndexOf('.');
  if (dotIdx <= 0 || dotIdx === base.length - 1) {
    return '';
  }
  return base.slice(dotIdx + 1).toLowerCase();
}

export function computeRemainingSlots(policy: Round2Policy, activeFileCount: number): number {
  return Math.max(0, policy.maxFilesPerTeam - activeFileCount);
}

export function validateFileAgainstPolicy(
  file: { name: string; size: number; type: string },
  policy: Round2Policy,
  activeFileCount: number,
  isReplacement = false
): string | null {
  if (!policy.uploadsEnabled) {
    return 'Uploads are currently disabled by the organizing committee.';
  }

  if (!isReplacement && activeFileCount >= policy.maxFilesPerTeam) {
    return `Maximum file limit (${policy.maxFilesPerTeam}) reached. Remove or replace an existing file to upload another.`;
  }

  if (!file.name || !file.name.trim()) {
    return 'Selected file does not have a valid filename.';
  }

  if (file.size <= 0) {
    return 'Selected file is empty (0 bytes).';
  }

  if (file.size > policy.maxFileSizeBytes) {
    return `File exceeds the configured maximum size of ${formatBytesDisplay(policy.maxFileSizeBytes)}.`;
  }

  const ext = extractFileExtension(file.name);
  const allowedExts = policy.allowedExtensions.map((item) => item.toLowerCase());
  if (!ext || !allowedExts.includes(ext)) {
    return `File extension .${ext || '(none)'} is not allowed. Permitted extensions: ${allowedExts.map((e) => `.${e}`).join(', ')}.`;
  }

  const normalizedType = file.type?.trim().toLowerCase().split(';')[0] ?? '';
  if (normalizedType.length > 0) {
    const allowedMimes = policy.allowedMimeTypes.map((m) => m.toLowerCase());
    if (!allowedMimes.includes(normalizedType)) {
      return `File MIME type "${normalizedType}" is not permitted under the active upload policy.`;
    }
  }

  return null;
}

export function canParticipantManageFiles(workspace: Round2ParticipantWorkspace): boolean {
  return Boolean(workspace.isTeamLeader && workspace.submission.canEditDraft);
}

export function computeTotalCriteriaWeight(items: Array<{ weightPercent: number }>): number {
  const sum = items.reduce((acc, item) => acc + (Number.isFinite(item.weightPercent) ? item.weightPercent : 0), 0);
  return Math.round(sum * 100) / 100;
}

export function computeWeightedEvaluationScore(
  items: EvaluationCriterionItem[],
  scoresByItemId: Record<string, number>
): number {
  let total = 0;
  for (const item of items) {
    const raw = scoresByItemId[item.id] ?? 0;
    const bounded = Math.max(0, Math.min(raw, item.maxScore));
    if (item.maxScore > 0) {
      total += (bounded / item.maxScore) * item.weightPercent;
    }
  }
  return Math.round(total * 100) / 100;
}
