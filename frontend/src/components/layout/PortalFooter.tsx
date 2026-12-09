import React from 'react';
import { Link } from 'react-router-dom';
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
            <div style={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: '14px' }}>
              <span>
                Official portal:{' '}
                <a
                  href={EVENT_INFO.registrationUrl}
                  target="_blank"
                  rel="noreferrer"
                  style={{ color: 'var(--brand-blue)', fontWeight: 600 }}
                >
                  {EVENT_INFO.registrationDisplay}
                </a>
              </span>
              <span aria-hidden="true" style={{ color: 'var(--border-medium)' }}>
                |
              </span>
              <Link
                to="/admin/login"
                className="ds-focusable"
                style={{ color: 'var(--ink-secondary)', fontWeight: 600 }}
              >
                Admin Login
              </Link>
            </div>
          )}
        </div>
      </div>
    </footer>
  );
};
