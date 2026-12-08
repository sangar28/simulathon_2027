import React from 'react';

export type AppCardVariant = 'surface' | 'panel' | 'muted';
export type AppCardAccent = 'none' | 'blue' | 'amber' | 'magenta';
export type AppCardPadding = 'none' | 'sm' | 'md' | 'lg';

export interface AppCardProps extends React.HTMLAttributes<HTMLDivElement> {
  variant?: AppCardVariant;
  accent?: AppCardAccent;
  padding?: AppCardPadding;
  header?: React.ReactNode;
  navyFooter?: React.ReactNode;
}

const VARIANT_CLASSES: Record<AppCardVariant, string> = {
  surface: 'ds-card-surface',
  panel: 'ds-card-panel',
  muted: 'ds-card-muted',
};

const ACCENT_CLASSES: Record<AppCardAccent, string> = {
  none: '',
  blue: 'ds-card-accent-blue',
  amber: 'ds-card-accent-amber',
  magenta: 'ds-card-accent-magenta',
};

const PADDING_CLASSES: Record<AppCardPadding, string> = {
  none: '',
  sm: 'ds-card-pad-sm',
  md: 'ds-card-pad-md',
  lg: 'ds-card-pad-lg',
};

export const AppCard: React.FC<AppCardProps> = ({
  variant = 'surface',
  accent = 'none',
  padding = 'md',
  header,
  navyFooter,
  className = '',
  children,
  ...rest
}) => {
  const outerClasses = ['ds-card', VARIANT_CLASSES[variant], ACCENT_CLASSES[accent], className]
    .filter(Boolean)
    .join(' ');

  const innerPadding = PADDING_CLASSES[padding];

  return (
    <div className={outerClasses} {...rest}>
      <div className={innerPadding}>
        {header && <div className="ds-card-header">{header}</div>}
        {children}
      </div>
      {navyFooter && <div className="ds-card-navy-footer">{navyFooter}</div>}
    </div>
  );
};
