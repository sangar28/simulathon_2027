import React from 'react';
import { AlertCircle, AlertTriangle, CheckCircle2, Info, X } from 'lucide-react';

export type AppAlertTone = 'info' | 'success' | 'warning' | 'danger';

export interface AppAlertProps {
  tone?: AppAlertTone;
  title?: string;
  children: React.ReactNode;
  onDismiss?: () => void;
  className?: string;
}

const ALERT_ICONS: Record<AppAlertTone, React.ReactNode> = {
  info: <Info size={18} />,
  success: <CheckCircle2 size={18} />,
  warning: <AlertTriangle size={18} />,
  danger: <AlertCircle size={18} />,
};

export const AppAlert: React.FC<AppAlertProps> = ({
  tone = 'info',
  title,
  children,
  onDismiss,
  className = '',
}) => {
  const role = tone === 'danger' || tone === 'warning' ? 'alert' : 'status';
  const classes = ['ds-alert', `ds-alert-${tone}`, className].filter(Boolean).join(' ');

  return (
    <div className={classes} role={role}>
      <div className="ds-alert-body">
        <span className="ds-alert-icon" aria-hidden="true">
          {ALERT_ICONS[tone]}
        </span>
        <div>
          {title && <div className="ds-alert-title">{title}</div>}
          <div>{children}</div>
        </div>
      </div>
      {onDismiss && (
        <button
          type="button"
          className="ds-alert-dismiss ds-focusable"
          onClick={onDismiss}
          aria-label="Dismiss notification"
        >
          <X size={16} />
        </button>
      )}
    </div>
  );
};
