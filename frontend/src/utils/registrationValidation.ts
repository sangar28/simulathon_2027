import type { TeamRegistrationRequest } from '../services/registrationService';

export interface ParticipantFormState {
  fullName: string;
  email: string;
  phone: string;
  department: string;
  password: string;
  confirmPassword: string;
}

export interface TeamRegistrationFormState {
  teamName: string;
  collegeName: string;
  leader: ParticipantFormState;
  members: ParticipantFormState[];
}

export type RegistrationFieldErrors = Record<string, string>;

const EXCLUDED_COLLEGE_PATTERNS: RegExp[] = [
  /\bsri\s+eshwar\b/,
  /\bsri\s+eswar\b/,
  /\bshri\s+eshwar\b/,
  /\bshri\s+eswar\b/,
  /\bsree\s+eshwar\b/,
  /\bsreeshwar\b/,
  /\bsrieshwar\b/,
  /\bsece\b/,
];

const PHONE_RAW_REGEX = /^\+?[0-9\s-]{10,20}$/;
const PHONE_NORMALIZED_REGEX = /^\+?[0-9]{10,15}$/;
const EMAIL_REGEX = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const UTF8_ENCODER = new TextEncoder();

export function createEmptyParticipant(): ParticipantFormState {
  return {
    fullName: '',
    email: '',
    phone: '',
    department: '',
    password: '',
    confirmPassword: '',
  };
}

export function normalizeCollegeName(raw: string): string {
  const withoutDots = raw.trim().toLowerCase().replace(/\./g, '');
  const cleaned = withoutDots.replace(/[,;/()\-]+/g, ' ');
  return cleaned.replace(/\s+/g, ' ').trim();
}

export function isExcludedSeceCollege(collegeName: string): boolean {
  const normalized = normalizeCollegeName(collegeName);
  return EXCLUDED_COLLEGE_PATTERNS.some((pattern) => pattern.test(normalized));
}

export function isExcludedSeceEmail(email: string): boolean {
  const normalized = email.trim().toLowerCase();
  const atIdx = normalized.lastIndexOf('@');
  if (atIdx < 0 || atIdx === normalized.length - 1) return false;
  const domain = normalized.substring(atIdx + 1);
  return domain === 'sece.ac.in' || domain.endsWith('.sece.ac.in');
}

export function getUtf8ByteLength(value: string): number {
  return UTF8_ENCODER.encode(value).length;
}

function validateParticipant(
  participant: ParticipantFormState,
  prefix: string,
  errors: RegistrationFieldErrors
): void {
  const fullName = participant.fullName.trim().replace(/\s+/g, ' ');
  if (!fullName) {
    errors[`${prefix}.fullName`] = 'Full name is required';
  } else if (fullName.length < 2 || fullName.length > 150) {
    errors[`${prefix}.fullName`] = 'Full name must be between 2 and 150 characters';
  }

  const email = participant.email.trim().toLowerCase();
  if (!email) {
    errors[`${prefix}.email`] = 'Email is required';
  } else if (!EMAIL_REGEX.test(email)) {
    errors[`${prefix}.email`] = 'Email must be a valid email address';
  } else if (email.length > 255) {
    errors[`${prefix}.email`] = 'Email must not exceed 255 characters';
  } else if (isExcludedSeceEmail(email)) {
    errors[`${prefix}.email`] =
      'Participants using SECE email domains are not eligible for this intercollege registration';
  }

  const rawPhone = participant.phone.trim();
  const compactPhone = rawPhone.replace(/[\s-]+/g, '');
  if (!rawPhone) {
    errors[`${prefix}.phone`] = 'Phone number is required';
  } else if (
    !PHONE_RAW_REGEX.test(rawPhone) ||
    !PHONE_NORMALIZED_REGEX.test(compactPhone) ||
    compactPhone.length > 20
  ) {
    errors[`${prefix}.phone`] = 'Phone number must contain 10 to 15 digits (optional leading +)';
  }

  const department = participant.department.trim().replace(/\s+/g, ' ');
  if (!department) {
    errors[`${prefix}.department`] = 'Department is required';
  } else if (department.length < 2 || department.length > 120) {
    errors[`${prefix}.department`] = 'Department must be between 2 and 120 characters';
  }

  const password = participant.password;
  if (!password || password.trim().length === 0) {
    errors[`${prefix}.password`] = 'Password is required';
  } else if (password.length < 8 || password.length > 72) {
    errors[`${prefix}.password`] = 'Password must be between 8 and 72 characters';
  } else if (getUtf8ByteLength(password) > 72) {
    errors[`${prefix}.password`] = 'Password must not exceed 72 UTF-8 bytes';
  }

  if (!participant.confirmPassword) {
    errors[`${prefix}.confirmPassword`] = 'Please confirm the password';
  } else if (participant.confirmPassword !== password) {
    errors[`${prefix}.confirmPassword`] = 'Passwords do not match';
  }
}

export function validateRegistrationForm(state: TeamRegistrationFormState): RegistrationFieldErrors {
  const errors: RegistrationFieldErrors = {};

  const teamName = state.teamName.trim().replace(/\s+/g, ' ');
  if (!teamName) {
    errors.teamName = 'Team name is required';
  } else if (teamName.length < 2 || teamName.length > 150) {
    errors.teamName = 'Team name must be between 2 and 150 characters';
  }

  const collegeName = state.collegeName.trim().replace(/\s+/g, ' ');
  if (!collegeName) {
    errors.collegeName = 'College name is required';
  } else if (collegeName.length < 2 || collegeName.length > 255) {
    errors.collegeName = 'College name must be between 2 and 255 characters';
  } else if (isExcludedSeceCollege(collegeName)) {
    errors.collegeName =
      'Participants from Sri Eshwar College of Engineering (SECE) are not eligible for this intercollege registration';
  }

  if (state.members.length < 2 || state.members.length > 3) {
    errors.members = 'A team must have 1 leader and 2 or 3 additional members (3 to 4 participants total)';
  }

  validateParticipant(state.leader, 'leader', errors);
  state.members.forEach((member, idx) => {
    validateParticipant(member, `members[${idx}]`, errors);
  });

  // Check duplicate emails within the team
  const seenEmails = new Map<string, string>();
  const allEntries: Array<{ key: string; email: string }> = [
    { key: 'leader.email', email: state.leader.email.trim().toLowerCase() },
    ...state.members.map((m, idx) => ({
      key: `members[${idx}].email`,
      email: m.email.trim().toLowerCase(),
    })),
  ];

  for (const entry of allEntries) {
    if (!entry.email || errors[entry.key]) continue;
    if (seenEmails.has(entry.email)) {
      errors[entry.key] = `Duplicate email '${entry.email}' found within the team registration`;
    } else {
      seenEmails.set(entry.email, entry.key);
    }
  }

  return errors;
}

export function toTeamRegistrationRequest(state: TeamRegistrationFormState): TeamRegistrationRequest {
  const mapParticipant = (p: ParticipantFormState) => ({
    fullName: p.fullName.trim(),
    email: p.email.trim(),
    phone: p.phone.trim(),
    department: p.department.trim(),
    password: p.password,
  });

  return {
    teamName: state.teamName.trim(),
    collegeName: state.collegeName.trim(),
    leader: mapParticipant(state.leader),
    members: state.members.map(mapParticipant),
  };
}
