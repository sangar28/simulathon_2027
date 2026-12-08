import React from 'react';
import { EVENT_INFO } from '../../data/eventData';

export interface PortalFooterProps {
  leftContent?: React.ReactNode;
  rightContent?: React.ReactNode;
}

export const PortalFooter: React.FC<PortalFooterProps> = ({ leftContent, rightContent }) => {
  return (
    <footer className="site-footer">
      <div className="container footer-inner">
        <div>
          {leftContent ?? (
            <>
              <strong style={{ color: 'var(--ink-primary)' }}>
                {EVENT_INFO.titleYear} · {EVENT_INFO.hardwareEdition}
              </strong>{' '}
              — {EVENT_INFO.department}, {EVENT_INFO.venueFull}
            </>
          )}
        </div>
        <div>
          {rightContent ?? (
            <>
              Official portal:{' '}
              <a
                href={EVENT_INFO.registrationUrl}
                target="_blank"
                rel="noreferrer"
                style={{ color: 'var(--brand-blue)', fontWeight: 600 }}
              >
                {EVENT_INFO.registrationDisplay}
              </a>
            </>
          )}
        </div>
      </div>
    </footer>
  );
};
