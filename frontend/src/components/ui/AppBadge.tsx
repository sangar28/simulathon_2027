import React from 'react';

export type AppBadgeTone = 'blue' | 'gold' | 'magenta' | 'neutral' | 'success' | 'danger';

export interface AppBadgeProps extends React.HTMLAttributes<HTMLSpanElement> {
  tone?: AppBadgeTone;
  dot?: boolean;
  icon?: React.ReactNode;
}

const TONE_CLASSES: Record<AppBadgeTone, string> = {
  blue: 'ds-badge-blue',
  gold: 'ds-badge-gold',
  magenta: 'ds-badge-magenta',
  neutral: 'ds-badge-neutral',
  success: 'ds-badge-success',
  danger: 'ds-badge-danger',
};

export const AppBadge: React.FC<AppBadgeProps> = ({
  tone = 'blue',
  dot = false,
  icon,
  className = '',
  children,
  ...rest
}) => {
  const classes = ['ds-badge', TONE_CLASSES[tone], className].filter(Boolean).join(' ');

  return (
    <span className={classes} {...rest}>
      {dot && <span className="ds-badge-dot" aria-hidden="true" />}
      {!dot && icon}
      <span>{children}</span>
    </span>
  );
};
