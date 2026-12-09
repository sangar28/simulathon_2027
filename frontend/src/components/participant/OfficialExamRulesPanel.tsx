import React, { useCallback, useEffect, useRef, useState } from 'react';
import { CheckCircle2, ShieldCheck } from 'lucide-react';
import { AppAlert, AppBadge } from '../ui';

export interface OfficialExamRuleSection {
  heading: string;
  items: string[];
}

export const OFFICIAL_EXAM_ACKNOWLEDGEMENT_TEXT =
  'I have read and agree to follow the official THIRAN 2027 examination rules.';

export const OFFICIAL_EXAM_RULES_SECTIONS: OfficialExamRuleSection[] = [
  {
    heading: 'RULE 1 – INDIVIDUAL PARTICIPATION',
    items: [
      'Every registered team member must attend the examination using their own participant account.',
      'Do not allow another person to take the examination on your behalf.',
      'Do not share your account or examination session.',
    ],
  },
  {
    heading: 'RULE 2 – NO EXTERNAL ASSISTANCE',
    items: [
      'Do not communicate with other participants during the examination.',
      'Do not use search engines, AI assistants, messaging applications, external websites or unauthorized reference material.',
      'Do not seek answers from another person or device.',
    ],
  },
  {
    heading: 'RULE 3 – FULLSCREEN REQUIREMENT',
    items: [
      'Enter fullscreen before starting if fullscreen is required for this quiz.',
      'Remain in the examination window until submission.',
      'Exiting fullscreen or switching away from the examination may be recorded.',
      'Repeated violations may result in an administrative review according to the configured examination policy.',
    ],
  },
  {
    heading: 'RULE 4 – RESTRICTED ACTIONS',
    items: [
      'Copying, cutting, pasting and context-menu actions are restricted where supported by the browser.',
      'Do not attempt to bypass examination restrictions.',
      'Do not use browser developer tools or other unauthorized tools during the examination.',
    ],
  },
  {
    heading: 'RULE 5 – EXAMINATION TIMER',
    items: [
      'The examination timer is controlled by the server.',
      'Refreshing the page or reconnecting will not extend the examination duration.',
      "The examination will be submitted according to the server's deadline and configured submission policy.",
    ],
  },
  {
    heading: 'RULE 6 – ANSWER SUBMISSION',
    items: [
      'Review your answers before final submission.',
      'Once submitted, answers cannot be changed.',
      'Do not close the examination intentionally before submission.',
      'If a technical or network interruption occurs, return to the same examination and follow the recovery instructions.',
    ],
  },
  {
    heading: 'RULE 7 – EXAMINATION MONITORING',
    items: [
      'Tab visibility changes, fullscreen exits and certain browser interactions may be recorded.',
      'Repeated or suspicious activity may be flagged for administrative review.',
      'Examination violations may be considered when reviewing competition integrity.',
      'Do not assume that leaving the examination window will erase recorded activity.',
    ],
  },
  {
    heading: 'RULE 8 – CONSEQUENCES',
    items: [
      'Violations will be handled according to the examination policy configured by the organizers.',
      'Attempts flagged for review may be examined by the organizing committee.',
      'The committee reserves the right to investigate suspected unfair practices and take appropriate action under the published competition rules.',
      'A single browser focus event must not automatically be treated as proof of cheating.',
    ],
  },
];

export interface OfficialExamRulesPanelProps {
  acknowledged: boolean;
  onAcknowledgeChange: (checked: boolean) => void;
  disabled?: boolean;
}

export const OfficialExamRulesPanel: React.FC<OfficialExamRulesPanelProps> = ({
  acknowledged,
  onAcknowledgeChange,
  disabled = false,
}) => {
  const scrollContainerRef = useRef<HTMLDivElement | null>(null);
  const [hasReviewedAllRules, setHasReviewedAllRules] = useState(false);

  const checkScrollCompletion = useCallback(() => {
    const el = scrollContainerRef.current;
    if (!el) return;
    if (el.scrollHeight <= el.clientHeight + 4) {
      setHasReviewedAllRules(true);
      return;
    }
    if (el.scrollTop + el.clientHeight >= el.scrollHeight - 12) {
      setHasReviewedAllRules(true);
    }
  }, []);

  useEffect(() => {
    checkScrollCompletion();
    window.addEventListener('resize', checkScrollCompletion);
    return () => window.removeEventListener('resize', checkScrollCompletion);
  }, [checkScrollCompletion]);

  return (
    <div className="portal-stack" style={{ gap: '14px' }}>
      <div
        style={{
          display: 'flex',
          flexWrap: 'wrap',
          alignItems: 'center',
          justifyContent: 'space-between',
          gap: '8px',
        }}
      >
        <div
          style={{
            display: 'inline-flex',
            alignItems: 'center',
            gap: '8px',
            fontFamily: 'var(--font-display)',
            fontSize: '0.98rem',
            fontWeight: 700,
            color: 'var(--ink-primary)',
          }}
        >
          <ShieldCheck size={18} color="var(--brand-blue)" aria-hidden="true" />
          <span>THIRAN 2027 – ROUND 1 OFFICIAL EXAMINATION RULES</span>
        </div>
        <AppBadge
          tone={hasReviewedAllRules ? 'success' : 'gold'}
          icon={hasReviewedAllRules ? <CheckCircle2 size={12} /> : undefined}
        >
          {hasReviewedAllRules ? 'Full Rules Reviewed' : 'Scroll Rules to Acknowledge'}
        </AppBadge>
      </div>

      <div
        ref={scrollContainerRef}
        onScroll={checkScrollCompletion}
        tabIndex={0}
        aria-label="THIRAN 2027 – Round 1 Official Examination Rules"
        className="exam-rules-scrollbox ds-focusable"
      >
        <p style={{ margin: '0 0 12px', fontSize: '0.88rem', lineHeight: 1.6, color: 'var(--ink-primary)' }}>
          You are about to participate in the official Round 1 Engineering Olympiad of THIRAN 2027
          SIMULATHON.
        </p>
        <p style={{ margin: '0 0 16px', fontSize: '0.88rem', lineHeight: 1.6, color: 'var(--ink-secondary)' }}>
          This is an individual, monitored examination. Your answers and examination activity may be
          recorded for assessment integrity and administrative review.
        </p>

        <div className="exam-rules-list">
          {OFFICIAL_EXAM_RULES_SECTIONS.map((section) => (
            <section key={section.heading} className="exam-rule-block">
              <h3 className="exam-rule-heading">{section.heading}</h3>
              <ul className="exam-rule-bullets">
                {section.items.map((item) => (
                  <li key={item}>{item}</li>
                ))}
              </ul>
            </section>
          ))}
        </div>

        <div style={{ marginTop: '16px' }}>
          <AppAlert tone="info" title="IMPORTANT DISCLAIMER">
            A normal browser application cannot guarantee prevention of operating-system shortcuts,
            other applications or external assistance.
          </AppAlert>
        </div>
      </div>

      <label
        className={`ds-checkbox-card ${disabled || !hasReviewedAllRules ? 'disabled' : ''}`}
      >
        <input
          type="checkbox"
          className="ds-checkbox-input"
          checked={acknowledged}
          disabled={disabled || !hasReviewedAllRules}
          onChange={(e) => onAcknowledgeChange(e.target.checked)}
        />
        <div>
          <div className="ds-field-label" style={{ fontSize: '0.88rem', lineHeight: 1.45 }}>
            {OFFICIAL_EXAM_ACKNOWLEDGEMENT_TEXT}
          </div>
          {!hasReviewedAllRules && (
            <div style={{ fontSize: '0.77rem', color: 'var(--ink-muted)', marginTop: '3px' }}>
              Please scroll to the bottom of the examination rules box above to enable this
              acknowledgement.
            </div>
          )}
        </div>
      </label>
    </div>
  );
};

export default OfficialExamRulesPanel;
