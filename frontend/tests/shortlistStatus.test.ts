import test from 'node:test';
import assert from 'node:assert/strict';
import {
  getRound1ShortlistBadge,
  resolveEffectiveRound2Status,
} from '../src/utils/shortlistStatus.ts';

test('shortlisted team sees SHORTLISTED FOR ROUND 2 even when phases list is empty (draft/disabled phases)', () => {
  const resolved = resolveEffectiveRound2Status(
    {
      shortlistDecision: 'SHORTLISTED',
      round2Eligible: true,
      round2Unlocked: false,
      isTeamLeader: true,
    },
    []
  );

  assert.equal(resolved.decision, 'SHORTLISTED');
  assert.equal(resolved.round2Eligible, true);
  assert.equal(resolved.round2Unlocked, false);
  assert.equal(resolved.isTeamLeader, true);

  const badge = getRound1ShortlistBadge(resolved.decision);
  assert.deepEqual(badge, {
    label: 'SHORTLISTED FOR ROUND 2',
    tone: 'success',
  });
});

test('shortlisted team unlocks Round 2 when Round 2 phase is published and distinguishes leader vs member', () => {
  const leaderResolved = resolveEffectiveRound2Status(
    {
      shortlistDecision: 'SHORTLISTED',
      round2Eligible: true,
      round2Unlocked: true,
      isTeamLeader: true,
    },
    [{ phaseCode: 'ROUND_2', shortlistDecision: 'SHORTLISTED', round2Unlocked: true }]
  );
  assert.equal(leaderResolved.round2Unlocked, true);
  assert.equal(leaderResolved.isTeamLeader, true);

  const memberResolved = resolveEffectiveRound2Status(
    {
      shortlistDecision: 'SHORTLISTED',
      round2Eligible: true,
      round2Unlocked: true,
      isTeamLeader: false,
    },
    [{ phaseCode: 'ROUND_2', shortlistDecision: 'SHORTLISTED', round2Unlocked: true }]
  );
  assert.equal(memberResolved.round2Unlocked, true);
  assert.equal(memberResolved.isTeamLeader, false);
});

test('rejected team sees NOT SHORTLISTED FOR ROUND 2 with locked Round 2 access', () => {
  const resolved = resolveEffectiveRound2Status(
    {
      shortlistDecision: 'NOT_SHORTLISTED',
      round2Eligible: false,
      round2Unlocked: false,
      isTeamLeader: true,
    },
    [{ phaseCode: 'ROUND_1', shortlistDecision: 'NOT_SHORTLISTED', round2Unlocked: false }]
  );

  assert.equal(resolved.decision, 'NOT_SHORTLISTED');
  assert.equal(resolved.round2Eligible, false);
  assert.equal(resolved.round2Unlocked, false);
  assert.deepEqual(getRound1ShortlistBadge(resolved.decision), {
    label: 'NOT SHORTLISTED FOR ROUND 2',
    tone: 'danger',
  });
});

test('pending team sees PENDING REVIEW until committee shortlisting decision is recorded', () => {
  const resolved = resolveEffectiveRound2Status(
    {
      shortlistDecision: 'PENDING_REVIEW',
      round2Eligible: false,
      round2Unlocked: false,
      isTeamLeader: false,
    },
    []
  );

  assert.equal(resolved.decision, 'PENDING_REVIEW');
  assert.equal(resolved.round2Eligible, false);
  assert.equal(resolved.round2Unlocked, false);
  assert.deepEqual(getRound1ShortlistBadge(resolved.decision), {
    label: 'PENDING REVIEW',
    tone: 'gold',
  });
});

test('falls back safely to phases overview when authoritative shortlist object is absent', () => {
  const resolved = resolveEffectiveRound2Status(null, [
    { phaseCode: 'ROUND_1', shortlistDecision: 'SHORTLISTED', round2Unlocked: false },
    { phaseCode: 'ROUND_2', shortlistDecision: 'SHORTLISTED', round2Unlocked: true },
  ]);

  assert.equal(resolved.decision, 'SHORTLISTED');
  assert.equal(resolved.round2Eligible, true);
  assert.equal(resolved.round2Unlocked, true);
});
