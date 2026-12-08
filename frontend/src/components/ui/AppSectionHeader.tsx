import React from 'react';

export interface AppSectionHeaderProps {
  eyebrow?: string;
  title: string;
  subtitle?: string;
  actions?: React.ReactNode;
  headingAs?: 'h1' | 'h2' | 'h3';
  className?: string;
}

export const AppSectionHeader: React.FC<AppSectionHeaderProps> = ({
  eyebrow,
  title,
  subtitle,
  actions,
  headingAs = 'h2',
  className = '',
}) => {
  const HeadingTag = headingAs;

  return (
    <div className={['ds-section-header', className].filter(Boolean).join(' ')}>
      <div className="ds-section-header-copy">
        {eyebrow && <div className="section-eyebrow">{eyebrow}</div>}
        <HeadingTag className="section-title">{title}</HeadingTag>
        {subtitle && (
          <p className="section-lead" style={{ marginTop: '10px' }}>
            {subtitle}
          </p>
        )}
      </div>
      {actions && <div className="ds-section-actions">{actions}</div>}
    </div>
  );
};
