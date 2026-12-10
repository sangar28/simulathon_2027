export type ShortlistDecisionValue = 'SHORTLISTED' | 'NOT_SHORTLISTED' | 'PENDING_REVIEW';

export interface ShortlistStatusBadge {
  label: string;
  tone: 'success' | 'danger' | 'gold';
}

export interface ShortlistStatusSummaryInput {
  shortlistDecision?: ShortlistDecisionValue | null;
  round2Eligible?: boolean;
  round2Unlocked?: boolean;
  isTeamLeader?: boolean;
}

export interface PhaseOverviewShortlistInput {
  phaseCode: string;
  shortlistDecision?: ShortlistDecisionValue | null;
  round2Unlocked?: boolean;
}

export interface ResolvedRound2Status {
  decision: ShortlistDecisionValue;
  round2Eligible: boolean;
  round2Unlocked: boolean;
  isTeamLeader: boolean;
}

export function resolveEffectiveRound2Status(
  authoritativeStatus: ShortlistStatusSummaryInput | null | undefined,
  phases: PhaseOverviewShortlistInput[]
): ResolvedRound2Status {
  const round1Phase = phases.find((p) => p.phaseCode === 'ROUND_1');
  const round2Phase = phases.find((p) => p.phaseCode === 'ROUND_2');

  if (authoritativeStatus) {
    const decision: ShortlistDecisionValue =
      authoritativeStatus.shortlistDecision ??
      (authoritativeStatus.round2Eligible ? 'SHORTLISTED' : 'PENDING_REVIEW');
    const round2Eligible =
      Boolean(authoritativeStatus.round2Eligible) || decision === 'SHORTLISTED';
    const round2Unlocked =
      Boolean(authoritativeStatus.round2Unlocked) ||
      (round2Eligible && Boolean(round2Phase?.round2Unlocked));
    return {
      decision,
      round2Eligible,
      round2Unlocked,
      isTeamLeader: Boolean(authoritativeStatus.isTeamLeader),
    };
  }

  const fallbackDecision: ShortlistDecisionValue =
    round2Phase?.shortlistDecision ?? round1Phase?.shortlistDecision ?? 'PENDING_REVIEW';
  const fallbackUnlocked = Boolean(round2Phase?.round2Unlocked);

  return {
    decision: fallbackDecision,
    round2Eligible: fallbackDecision === 'SHORTLISTED' || fallbackUnlocked,
    round2Unlocked: fallbackUnlocked,
    isTeamLeader: false,
  };
}

export function getRound1ShortlistBadge(
  decision: ShortlistDecisionValue
): ShortlistStatusBadge {
  if (decision === 'SHORTLISTED') {
    return { label: 'SHORTLISTED FOR ROUND 2', tone: 'success' };
  }
  if (decision === 'NOT_SHORTLISTED') {
    return { label: 'NOT SHORTLISTED FOR ROUND 2', tone: 'danger' };
  }
  return { label: 'PENDING REVIEW', tone: 'gold' };
}
