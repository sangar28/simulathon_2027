import React, { useMemo, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  ArrowLeft,
  ArrowRight,
  Check,
  CheckCircle2,
  Copy,
  ShieldCheck,
  Trash2,
  UserPlus,
  Users,
} from 'lucide-react';
import { AppPageLayout } from '../../components/layout';
import {
  AppAlert,
  AppBadge,
  AppButton,
  AppCard,
  AppInput,
  AppSectionHeader,
  AppSpecTable,
} from '../../components/ui';
import { ApiClientError } from '../../services/apiClient';
import { registerTeam, TeamRegistrationResponse } from '../../services/registrationService';
import {
  createEmptyParticipant,
  getUtf8ByteLength,
  ParticipantFormState,
  RegistrationFieldErrors,
  TeamRegistrationFormState,
  toTeamRegistrationRequest,
  validateRegistrationForm,
} from '../../utils/registrationValidation';

const MAX_ADDITIONAL_MEMBERS = 3;
const MIN_ADDITIONAL_MEMBERS = 2;

function createInitialFormState(): TeamRegistrationFormState {
  return {
    teamName: '',
    collegeName: '',
    leader: createEmptyParticipant(),
    members: [createEmptyParticipant(), createEmptyParticipant()],
  };
}

export const TeamRegistrationPage: React.FC = () => {
  const [form, setForm] = useState<TeamRegistrationFormState>(createInitialFormState);
  const [fieldErrors, setFieldErrors] = useState<RegistrationFieldErrors>({});
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [result, setResult] = useState<TeamRegistrationResponse | null>(null);
  const [submittedCollege, setSubmittedCollege] = useState('');
  const [submittedLeaderEmail, setSubmittedLeaderEmail] = useState('');
  const [copiedId, setCopiedId] = useState(false);

  const errorBannerRef = useRef<HTMLDivElement | null>(null);

  const totalParticipants = 1 + form.members.length;
  const leaderPasswordBytes = useMemo(
    () => getUtf8ByteLength(form.leader.password),
    [form.leader.password]
  );

  const clearError = (key: string) => {
    setFieldErrors((prev) => {
      if (!prev[key]) return prev;
      const next = { ...prev };
      delete next[key];
      return next;
    });
  };

  const updateTeamField = (field: 'teamName' | 'collegeName', value: string) => {
    setForm((prev) => ({ ...prev, [field]: value }));
    clearError(field);
    if (submitError) setSubmitError(null);
  };

  const updateLeaderField = (field: keyof ParticipantFormState, value: string) => {
    setForm((prev) => ({
      ...prev,
      leader: { ...prev.leader, [field]: value },
    }));
    clearError(`leader.${field}`);
    if (field === 'password') clearError('leader.confirmPassword');
    if (submitError) setSubmitError(null);
  };

  const updateMemberField = (
    index: number,
    field: keyof ParticipantFormState,
    value: string
  ) => {
    setForm((prev) => {
      const updated = prev.members.map((member, idx) =>
        idx === index ? { ...member, [field]: value } : member
      );
      return { ...prev, members: updated };
    });
    clearError(`members[${index}].${field}`);
    if (field === 'password') clearError(`members[${index}].confirmPassword`);
    if (submitError) setSubmitError(null);
  };

  const handleAddMember = () => {
    if (form.members.length >= MAX_ADDITIONAL_MEMBERS) return;
    setForm((prev) => ({
      ...prev,
      members: [...prev.members, createEmptyParticipant()],
    }));
    clearError('members');
  };

  const handleRemoveMember = (index: number) => {
    if (form.members.length <= MIN_ADDITIONAL_MEMBERS) return;
    setForm((prev) => ({
      ...prev,
      members: prev.members.filter((_, idx) => idx !== index),
    }));
    setFieldErrors((prev) => {
      const next: RegistrationFieldErrors = {};
      for (const [key, val] of Object.entries(prev)) {
        if (!key.startsWith('members[')) {
          next[key] = val;
        }
      }
      return next;
    });
  };

  const handleReset = () => {
    setForm(createInitialFormState());
    setFieldErrors({});
    setSubmitError(null);
    setResult(null);
    setSubmittedCollege('');
    setSubmittedLeaderEmail('');
    setCopiedId(false);
  };

  const handleCopyRegistrationId = (id: string) => {
    navigator.clipboard?.writeText(id).catch(() => {});
    setCopiedId(true);
    window.setTimeout(() => setCopiedId(false), 1800);
  };

  const handleSubmit = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (isSubmitting) return;

    const validationErrors = validateRegistrationForm(form);
    if (Object.keys(validationErrors).length > 0) {
      setFieldErrors(validationErrors);
      setSubmitError('Please fix the highlighted validation errors before submitting.');
      errorBannerRef.current?.scrollIntoView({ behavior: 'smooth', block: 'center' });
      return;
    }

    setIsSubmitting(true);
    setSubmitError(null);
    setFieldErrors({});

    try {
      const payload = toTeamRegistrationRequest(form);
      const response = await registerTeam(payload);
      setSubmittedCollege(payload.collegeName);
      setSubmittedLeaderEmail(payload.leader.email.toLowerCase());
      setResult(response);
      window.scrollTo({ top: 0, behavior: 'smooth' });
    } catch (err) {
      if (err instanceof ApiClientError) {
        if (err.validationErrors && Object.keys(err.validationErrors).length > 0) {
          setFieldErrors(err.validationErrors);
        }
        setSubmitError(err.message);
      } else {
        setSubmitError('An unexpected error occurred while submitting team registration.');
      }
      errorBannerRef.current?.scrollIntoView({ behavior: 'smooth', block: 'center' });
    } finally {
      setIsSubmitting(false);
    }
  };

  const navItems = [
    { label: 'Public Site', to: '/', end: true },
    { label: 'Register', to: '/register', end: true },
    { label: 'Login', to: '/login', end: true },
  ];

  const formatParticipantPreview = (p: ParticipantFormState) => {
    const parts = [p.fullName.trim(), p.email.trim(), p.phone.trim(), p.department.trim()].filter(
      Boolean
    );
    return parts.length > 0 ? parts.join(' · ') : 'Not entered yet';
  };

  return (
    <AppPageLayout
      navbar={{
        navItems,
        rightSlot: (
          <Link to="/" className="btn-secondary btn-sm ds-focusable">
            <ArrowLeft size={15} />
            <span>Back to Site</span>
          </Link>
        ),
      }}
    >
      <div className="portal-stack">
        {result ? (
          <AppCard
            variant="surface"
            accent="blue"
            padding="lg"
            navyFooter={
              <>
                <span style={{ fontSize: '0.84rem', color: '#cbd5e1' }}>
                  Save your Team Registration ID for participant portal sign-in.
                </span>
                <span className="cad-card-footer-title" style={{ margin: 0 }}>
                  {result.teamRegistrationId}
                </span>
              </>
            }
          >
            <AppSectionHeader
              eyebrow="REGISTRATION CONFIRMED"
              title="Team registered successfully"
              subtitle="Your team and participant accounts have been created. Share your Team Registration ID with all team members."
              headingAs="h1"
              actions={
                <AppBadge tone="success" dot>
                  REGISTERED · {result.participantCount} PARTICIPANTS
                </AppBadge>
              }
            />

            <div style={{ marginTop: '22px' }}>
              <AppAlert tone="success" title={result.message}>
                Each team member will sign in using this Team Registration ID along with their
                individual email address and password.
              </AppAlert>
            </div>

            <div className="hero-prize-strip" style={{ width: '100%', justifyContent: 'space-between' }}>
              <div>
                <div className="section-eyebrow" style={{ marginBottom: '4px' }}>
                  TEAM REGISTRATION ID
                </div>
                <div
                  className="hero-prize-total"
                  style={{ fontSize: '1.35rem', fontFamily: 'var(--font-mono)' }}
                  data-testid="team-registration-id"
                >
                  {result.teamRegistrationId}
                </div>
              </div>
              <button
                type="button"
                className="copy-btn ds-focusable"
                onClick={() => handleCopyRegistrationId(result.teamRegistrationId)}
              >
                {copiedId ? (
                  <>
                    <Check size={14} color="#16a34a" />
                    <span>Copied</span>
                  </>
                ) : (
                  <>
                    <Copy size={14} />
                    <span>Copy ID</span>
                  </>
                )}
              </button>
            </div>

            <div style={{ marginTop: '24px' }}>
              <AppSpecTable
                rows={[
                  { label: 'Team Registration ID', value: result.teamRegistrationId, mono: true },
                  { label: 'Team Name', value: result.teamName },
                  { label: 'College Name', value: submittedCollege },
                  { label: 'Participant Count', value: `${result.participantCount} Participants`, mono: true },
                  { label: 'Team Leader Email', value: submittedLeaderEmail, mono: true },
                ]}
              />
            </div>

            <div className="hero-cta-row" style={{ marginTop: '28px' }}>
              <Link to="/login" className="btn-primary ds-focusable">
                <span>Go to Participant Login</span>
                <ArrowRight size={16} />
              </Link>
              <AppButton variant="secondary" onClick={handleReset}>
                Register Another Team
              </AppButton>
              <Link to="/" className="ds-btn-ghost ds-focusable">
                Back to Public Site
              </Link>
            </div>
          </AppCard>
        ) : (
          <>
            <AppCard variant="surface" accent="blue" padding="lg">
              <AppSectionHeader
                eyebrow="INTERCOLLEGE REGISTRATION"
                title="Team Registration"
                subtitle="Register an intercollege team of 3 to 4 participants (1 Team Leader and 2 or 3 additional members). Every participant gets an individual login using your generated Team Registration ID."
                headingAs="h1"
                actions={
                  <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap' }}>
                    <AppBadge tone="blue" dot>
                      TEAM SIZE: {totalParticipants} / 4
                    </AppBadge>
                    <AppBadge tone="gold">INTERCOLLEGE ONLY</AppBadge>
                  </div>
                }
              />

              <div style={{ marginTop: '20px' }}>
                <AppAlert tone="info" title="Intercollege Eligibility Notice">
                  Students from Sri Eshwar College of Engineering (SECE) and `@sece.ac.in` email
                  domains are not eligible for this registration portal. Team names and all
                  participant emails must be unique.
                </AppAlert>
              </div>
            </AppCard>

            <div ref={errorBannerRef}>
              {submitError && (
                <AppAlert
                  tone="danger"
                  title="Registration could not be completed"
                  onDismiss={() => setSubmitError(null)}
                >
                  {submitError}
                </AppAlert>
              )}
            </div>

            <form className="portal-stack" onSubmit={handleSubmit} noValidate>
              {/* A. Team Information */}
              <AppCard
                variant="panel"
                accent="blue"
                padding="md"
                header={
                  <AppSectionHeader
                    eyebrow="SECTION A · TEAM INFORMATION"
                    title="Team Details"
                    subtitle="Enter a unique team name and your college name. Participant departments are entered per participant below."
                    headingAs="h2"
                  />
                }
              >
                <div className="ds-form-grid-2">
                  <AppInput
                    name="teamName"
                    label="Team Name"
                    placeholder="e.g. Torque Titans"
                    hint="UNIQUE · 2–150 CHARS"
                    value={form.teamName}
                    onChange={(e) => updateTeamField('teamName', e.target.value)}
                    error={fieldErrors.teamName}
                    required
                    disabled={isSubmitting}
                  />
                  <AppInput
                    name="collegeName"
                    label="College Name"
                    placeholder="e.g. PSG College of Technology"
                    hint="NON-SECE · 2–255 CHARS"
                    value={form.collegeName}
                    onChange={(e) => updateTeamField('collegeName', e.target.value)}
                    error={fieldErrors.collegeName}
                    required
                    disabled={isSubmitting}
                  />
                </div>
              </AppCard>

              {/* B. Team Leader */}
              <AppCard
                variant="panel"
                accent="amber"
                padding="md"
                header={
                  <AppSectionHeader
                    eyebrow="SECTION B · TEAM LEADER"
                    title="Participant 1 — Team Leader"
                    subtitle="Exactly one Team Leader registers the entire team and manages team details."
                    headingAs="h2"
                    actions={
                      <AppBadge tone="gold" dot>
                        ROLE: LEADER
                      </AppBadge>
                    }
                  />
                }
              >
                <div className="ds-form-grid-2">
                  <AppInput
                    name="leader.fullName"
                    label="Leader Full Name"
                    placeholder="e.g. Aarav Kumar"
                    value={form.leader.fullName}
                    onChange={(e) => updateLeaderField('fullName', e.target.value)}
                    error={fieldErrors['leader.fullName']}
                    required
                    disabled={isSubmitting}
                  />
                  <AppInput
                    name="leader.email"
                    type="email"
                    label="Leader Email"
                    placeholder="aarav@psgtech.ac.in"
                    hint="UNIQUE · USED FOR LOGIN"
                    value={form.leader.email}
                    onChange={(e) => updateLeaderField('email', e.target.value)}
                    error={fieldErrors['leader.email']}
                    required
                    disabled={isSubmitting}
                  />
                  <AppInput
                    name="leader.phone"
                    type="tel"
                    label="Leader Mobile Number"
                    placeholder="9876543210"
                    hint="10–15 DIGITS"
                    value={form.leader.phone}
                    onChange={(e) => updateLeaderField('phone', e.target.value)}
                    error={fieldErrors['leader.phone']}
                    required
                    disabled={isSubmitting}
                  />
                  <AppInput
                    name="leader.department"
                    label="Leader Department"
                    placeholder="e.g. Mechanical Engineering"
                    value={form.leader.department}
                    onChange={(e) => updateLeaderField('department', e.target.value)}
                    error={fieldErrors['leader.department']}
                    required
                    disabled={isSubmitting}
                  />
                </div>
              </AppCard>

              {/* C. Team Members */}
              <AppCard
                variant="panel"
                accent="magenta"
                padding="md"
                header={
                  <AppSectionHeader
                    eyebrow="SECTION C · TEAM MEMBERS"
                    title="Additional Team Members (2 to 3)"
                    subtitle="Add 2 or 3 team members (3 to 4 participants total including the Team Leader). Set an individual login password for each member."
                    headingAs="h2"
                    actions={
                      <div style={{ display: 'flex', alignItems: 'center', gap: '10px', flexWrap: 'wrap' }}>
                        <AppBadge tone="magenta">
                          <Users size={13} />
                          <span>{totalParticipants} OF 4 PARTICIPANTS</span>
                        </AppBadge>
                        <AppButton
                          variant="secondary"
                          size="sm"
                          leftIcon={<UserPlus size={15} />}
                          onClick={handleAddMember}
                          disabled={isSubmitting || form.members.length >= MAX_ADDITIONAL_MEMBERS}
                        >
                          Add Member 4
                        </AppButton>
                      </div>
                    }
                  />
                }
              >
                {fieldErrors.members && (
                  <div style={{ marginBottom: '16px' }}>
                    <AppAlert tone="danger">{fieldErrors.members}</AppAlert>
                  </div>
                )}

                <div className="portal-stack" style={{ gap: '18px' }}>
                  {form.members.map((member, index) => {
                    const participantNumber = index + 2;
                    const memberBytes = getUtf8ByteLength(member.password);

                    return (
                      <AppCard
                        key={index}
                        variant="muted"
                        padding="md"
                        header={
                          <div
                            style={{
                              display: 'flex',
                              flexWrap: 'wrap',
                              alignItems: 'center',
                              justifyContent: 'space-between',
                              gap: '10px',
                            }}
                          >
                            <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
                              <strong
                                style={{
                                  fontFamily: 'var(--font-display)',
                                  fontSize: '1.04rem',
                                  color: 'var(--ink-primary)',
                                }}
                              >
                                Participant {participantNumber} — Team Member
                              </strong>
                              <AppBadge tone="blue">ROLE: MEMBER</AppBadge>
                            </div>

                            {form.members.length > MIN_ADDITIONAL_MEMBERS && (
                              <AppButton
                                variant="ghost"
                                size="sm"
                                leftIcon={<Trash2 size={14} />}
                                onClick={() => handleRemoveMember(index)}
                                disabled={isSubmitting}
                                aria-label={`Remove Participant ${participantNumber}`}
                              >
                                Remove Member
                              </AppButton>
                            )}
                          </div>
                        }
                      >
                        <div className="ds-form-grid-2">
                          <AppInput
                            name={`members[${index}].fullName`}
                            label={`Member ${participantNumber} Full Name`}
                            placeholder="Full name"
                            value={member.fullName}
                            onChange={(e) => updateMemberField(index, 'fullName', e.target.value)}
                            error={fieldErrors[`members[${index}].fullName`]}
                            required
                            disabled={isSubmitting}
                          />
                          <AppInput
                            name={`members[${index}].email`}
                            type="email"
                            label={`Member ${participantNumber} Email`}
                            placeholder="member@college.edu"
                            hint="UNIQUE"
                            value={member.email}
                            onChange={(e) => updateMemberField(index, 'email', e.target.value)}
                            error={fieldErrors[`members[${index}].email`]}
                            required
                            disabled={isSubmitting}
                          />
                          <AppInput
                            name={`members[${index}].phone`}
                            type="tel"
                            label={`Member ${participantNumber} Mobile Number`}
                            placeholder="9876543211"
                            hint="10–15 DIGITS"
                            value={member.phone}
                            onChange={(e) => updateMemberField(index, 'phone', e.target.value)}
                            error={fieldErrors[`members[${index}].phone`]}
                            required
                            disabled={isSubmitting}
                          />
                          <AppInput
                            name={`members[${index}].department`}
                            label={`Member ${participantNumber} Department`}
                            placeholder="e.g. Mechatronics"
                            value={member.department}
                            onChange={(e) => updateMemberField(index, 'department', e.target.value)}
                            error={fieldErrors[`members[${index}].department`]}
                            required
                            disabled={isSubmitting}
                          />
                          <AppInput
                            name={`members[${index}].password`}
                            type="password"
                            label={`Member ${participantNumber} Password`}
                            placeholder="Minimum 8 characters"
                            hint={`${memberBytes} / 72 BYTES`}
                            allowPasswordToggle
                            value={member.password}
                            onChange={(e) => updateMemberField(index, 'password', e.target.value)}
                            error={fieldErrors[`members[${index}].password`]}
                            required
                            disabled={isSubmitting}
                          />
                          <AppInput
                            name={`members[${index}].confirmPassword`}
                            type="password"
                            label={`Confirm Member ${participantNumber} Password`}
                            placeholder="Re-enter password"
                            allowPasswordToggle
                            value={member.confirmPassword}
                            onChange={(e) =>
                              updateMemberField(index, 'confirmPassword', e.target.value)
                            }
                            error={fieldErrors[`members[${index}].confirmPassword`]}
                            required
                            disabled={isSubmitting}
                          />
                        </div>
                      </AppCard>
                    );
                  })}
                </div>
              </AppCard>

              {/* D. Account Security (Team Leader Password) */}
              <AppCard
                variant="panel"
                accent="blue"
                padding="md"
                header={
                  <AppSectionHeader
                    eyebrow="SECTION D · ACCOUNT SECURITY"
                    title="Team Leader Account Password"
                    subtitle="Choose a strong password for the Team Leader account (8 to 72 characters, maximum 72 UTF-8 bytes)."
                    headingAs="h2"
                    actions={
                      <AppBadge tone="neutral">
                        <ShieldCheck size={13} />
                        <span>BCRYPT PROTECTED</span>
                      </AppBadge>
                    }
                  />
                }
              >
                <div className="ds-form-grid-2">
                  <AppInput
                    name="leader.password"
                    type="password"
                    label="Team Leader Password"
                    placeholder="Minimum 8 characters"
                    hint={`${leaderPasswordBytes} / 72 UTF-8 BYTES`}
                    allowPasswordToggle
                    value={form.leader.password}
                    onChange={(e) => updateLeaderField('password', e.target.value)}
                    error={fieldErrors['leader.password']}
                    required
                    disabled={isSubmitting}
                  />
                  <AppInput
                    name="leader.confirmPassword"
                    type="password"
                    label="Confirm Team Leader Password"
                    placeholder="Re-enter leader password"
                    allowPasswordToggle
                    value={form.leader.confirmPassword}
                    onChange={(e) => updateLeaderField('confirmPassword', e.target.value)}
                    error={fieldErrors['leader.confirmPassword']}
                    required
                    disabled={isSubmitting}
                  />
                </div>
              </AppCard>

              {/* E. Review and Submit */}
              <AppCard
                variant="surface"
                accent="blue"
                padding="lg"
                header={
                  <AppSectionHeader
                    eyebrow="SECTION E · REVIEW & SUBMIT"
                    title="Review Team Details"
                    subtitle="Confirm your team and participant details before submitting. Passwords are hidden for security."
                    headingAs="h2"
                  />
                }
                navyFooter={
                  <>
                    <span style={{ fontSize: '0.84rem', color: '#cbd5e1' }}>
                      A unique Team Registration ID (such as TH27-SIM-0001) will be issued on
                      submission.
                    </span>
                    <span className="cad-card-footer-kicker">THIRAN 2027 · SIMULATHON</span>
                  </>
                }
              >
                <AppSpecTable
                  rows={[
                    { label: 'Team Name', value: form.teamName.trim() || 'Not entered yet' },
                    { label: 'College Name', value: form.collegeName.trim() || 'Not entered yet' },
                    {
                      label: 'Team Size',
                      value: `${totalParticipants} Participants (1 Leader + ${form.members.length} Members)`,
                      mono: true,
                    },
                    {
                      label: 'Participant 1 (LEADER)',
                      value: formatParticipantPreview(form.leader),
                    },
                    ...form.members.map((member, idx) => ({
                      label: `Participant ${idx + 2} (MEMBER)`,
                      value: formatParticipantPreview(member),
                    })),
                  ]}
                />

                <div
                  style={{
                    marginTop: '26px',
                    display: 'flex',
                    flexWrap: 'wrap',
                    alignItems: 'center',
                    justifyContent: 'space-between',
                    gap: '12px',
                  }}
                >
                  <AppButton
                    type="button"
                    variant="ghost"
                    onClick={handleReset}
                    disabled={isSubmitting}
                  >
                    Reset Form
                  </AppButton>

                  <AppButton
                    type="submit"
                    variant="primary"
                    loading={isSubmitting}
                    disabled={isSubmitting}
                    rightIcon={<CheckCircle2 size={16} />}
                  >
                    {isSubmitting ? 'Submitting Registration...' : 'Submit Team Registration'}
                  </AppButton>
                </div>
              </AppCard>
            </form>
          </>
        )}
      </div>
    </AppPageLayout>
  );
};
