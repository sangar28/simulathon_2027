import test from 'node:test';
import assert from 'node:assert/strict';
import {
  canParticipantManageFiles,
  computeRemainingSlots,
  computeTotalCriteriaWeight,
  computeWeightedEvaluationScore,
  formatBytesDisplay,
  validateFileAgainstPolicy,
} from '../src/utils/round2Validation.ts';
import type {
  EvaluationCriterionItem,
  Round2ParticipantWorkspace,
  Round2Policy,
} from '../src/types/round2.ts';

const SAMPLE_POLICY: Round2Policy = {
  id: 'pol-1',
  phaseCode: 'ROUND_2',
  maxFileSizeBytes: 50 * 1024 * 1024,
  maxFilesPerTeam: 10,
  allowedExtensions: ['pdf', 'png', 'step', 'stl'],
  allowedMimeTypes: ['application/pdf', 'image/png', 'application/step', 'application/octet-stream'],
  uploadsEnabled: true,
  allowFileRemoval: true,
  allowFileReplacement: true,
  prescribedTemplateName: null,
  prescribedTemplateUrl: null,
  updatedAt: '2027-01-20T00:00:00Z',
};

test('validates file against dynamic backend policy rather than hardcoded limits', () => {
  const validPdf = validateFileAgainstPolicy(
    { name: 'concept.pdf', size: 1024 * 1024, type: 'application/pdf' },
    SAMPLE_POLICY,
    2
  );
  assert.equal(validPdf, null);

  const oversized = validateFileAgainstPolicy(
    { name: 'huge.pdf', size: 51 * 1024 * 1024, type: 'application/pdf' },
    SAMPLE_POLICY,
    2
  );
  assert.match(oversized ?? '', /maximum size/i);

  const disallowedExt = validateFileAgainstPolicy(
    { name: 'script.exe', size: 1024, type: 'application/x-msdownload' },
    SAMPLE_POLICY,
    2
  );
  assert.match(disallowedExt ?? '', /not allowed/i);

  const atLimit = validateFileAgainstPolicy(
    { name: 'extra.pdf', size: 1024, type: 'application/pdf' },
    { ...SAMPLE_POLICY, maxFilesPerTeam: 3 },
    3,
    false
  );
  assert.match(atLimit ?? '', /Maximum file limit \(3\)/i);

  // Replacement stays allowed even when team is at maxFilesPerTeam
  const replacementOk = validateFileAgainstPolicy(
    { name: 'updated.pdf', size: 1024, type: 'application/pdf' },
    { ...SAMPLE_POLICY, maxFilesPerTeam: 3 },
    3,
    true
  );
  assert.equal(replacementOk, null);
});

test('computes remaining slots cleanly even if admin lowers cap below active files', () => {
  assert.equal(computeRemainingSlots(SAMPLE_POLICY, 4), 6);
  assert.equal(computeRemainingSlots({ ...SAMPLE_POLICY, maxFilesPerTeam: 2 }, 5), 0);
  assert.equal(formatBytesDisplay(50 * 1024 * 1024), '50.00 MB');
});

test('restricts write management strictly to team leader in open draft state', () => {
  const baseWorkspace: Round2ParticipantWorkspace = {
    phaseCode: 'ROUND_2',
    phaseTitle: 'Round 2',
    phaseDescription: null,
    instructions: null,
    problemStatementTitle: null,
    problemStatementContent: null,
    problemStatementPublishedAt: null,
    timezone: 'Asia/Kolkata',
    phaseStatus: 'OPEN',
    phaseEnabled: true,
    submissionOpenAt: null,
    submissionDeadlineAt: null,
    serverTime: '2027-01-20T00:00:00Z',
    teamId: 'team-1',
    teamRegistrationId: 'TH27-SIM-0001',
    teamName: 'Aero',
    collegeName: 'PSG Tech',
    teamLeaderName: 'Leader',
    teamLeaderEmail: 'leader@psg.edu',
    isTeamLeader: true,
    round2EligibilityStatus: 'ELIGIBLE',
    round1ShortlistDecision: 'SHORTLISTED',
    shortlistedAt: null,
    round3ShortlistDecision: 'PENDING_REVIEW',
    shortlistedForRound3: false,
    policy: SAMPLE_POLICY,
    submission: {
      id: 'sub-1',
      title: 'Draft',
      summary: null,
      notes: null,
      deliverableUrl: null,
      status: 'DRAFT',
      submittedAt: null,
      updatedAt: null,
      lastModifiedByName: null,
      submittedByName: null,
      activeFileCount: 0,
      uploadedFileCount: 0,
      remainingFileSlots: 10,
      canEditDraft: true,
      canUploadFiles: true,
      canRemoveFiles: true,
      canReplaceFiles: true,
      canFinalize: false,
      lockReason: null,
      files: [],
    },
  };

  assert.equal(canParticipantManageFiles(baseWorkspace), true);
  assert.equal(
    canParticipantManageFiles({ ...baseWorkspace, isTeamLeader: false }),
    false
  );
  assert.equal(
    canParticipantManageFiles({
      ...baseWorkspace,
      submission: { ...baseWorkspace.submission, canEditDraft: false },
    }),
    false
  );
});

test('calculates total criteria weights and weighted evaluation score accurately', () => {
  const items: EvaluationCriterionItem[] = [
    { id: 'c1', displayOrder: 1, name: 'Problem', description: null, weightPercent: 15, maxScore: 15 },
    { id: 'c2', displayOrder: 2, name: 'Innovation', description: null, weightPercent: 20, maxScore: 20 },
    { id: 'c3', displayOrder: 3, name: 'Design', description: null, weightPercent: 20, maxScore: 20 },
    { id: 'c4', displayOrder: 4, name: 'Feasibility', description: null, weightPercent: 15, maxScore: 15 },
    { id: 'c5', displayOrder: 5, name: 'Simulation', description: null, weightPercent: 20, maxScore: 20 },
    { id: 'c6', displayOrder: 6, name: 'Presentation', description: null, weightPercent: 10, maxScore: 10 },
  ];

  assert.equal(computeTotalCriteriaWeight(items), 100);
  assert.equal(
    computeWeightedEvaluationScore(items, { c1: 15, c2: 10, c3: 20, c4: 15, c5: 10, c6: 10 }),
    80
  );
});

test('downloadBlob uses longer default timeout (300s) and parses Content-Disposition while getJson keeps 30s', async () => {
  const { downloadBlob, getJson } = await import('../src/services/apiClient.ts');

  const recordedTimeouts: number[] = [];
  const originalSetTimeout = globalThis.setTimeout;
  const originalFetch = globalThis.fetch;

  (globalThis as unknown as { setTimeout: typeof setTimeout }).setTimeout = ((
    fn: (...args: unknown[]) => void,
    delay?: number,
    ...args: unknown[]
  ) => {
    if (typeof delay === 'number') {
      recordedTimeouts.push(delay);
    }
    return originalSetTimeout(fn, delay, ...args);
  }) as unknown as typeof setTimeout;

  globalThis.fetch = (async (url: string | URL | Request) => {
    const u = String(url);
    if (u.endsWith('/archive')) {
      return new Response(new Blob(['zip-bytes']), {
        status: 200,
        headers: {
          'Content-Type': 'application/zip',
          'Content-Disposition': 'attachment; filename="TH27-SIM-1001-round2-submission.zip"',
        },
      });
    }
    return new Response(JSON.stringify({ ok: true }), {
      status: 200,
      headers: { 'Content-Type': 'application/json' },
    });
  }) as typeof fetch;

  try {
    await getJson<{ ok: boolean }>('/api/v1/participant/phases');
    assert.equal(recordedTimeouts[0], 30000);

    const downloadRes = await downloadBlob('/api/v1/admin/round-2/submissions/teams/1/files/archive');
    assert.equal(recordedTimeouts[1], 300000);
    assert.equal(downloadRes.filename, 'TH27-SIM-1001-round2-submission.zip');

    await downloadBlob('/api/v1/admin/round-2/submissions/teams/1/files/archive', {
      timeoutMs: 600000,
    });
    assert.equal(recordedTimeouts[2], 600000);
  } finally {
    (globalThis as unknown as { setTimeout: typeof setTimeout }).setTimeout = originalSetTimeout;
    globalThis.fetch = originalFetch;
  }
});
