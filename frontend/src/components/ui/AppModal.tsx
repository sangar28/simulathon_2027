import React, { useEffect, useId } from 'react';
import { X } from 'lucide-react';

export interface AppModalProps {
  open: boolean;
  onClose: () => void;
  title: string;
  eyebrow?: string;
  footer?: React.ReactNode;
  closeOnBackdrop?: boolean;
  maxWidth?: number;
  children: React.ReactNode;
}

export const AppModal: React.FC<AppModalProps> = ({
  open,
  onClose,
  title,
  eyebrow,
  footer,
  closeOnBackdrop = true,
  maxWidth = 520,
  children,
}) => {
  const titleId = useId();

  useEffect(() => {
    if (!open) return;
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        onClose();
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [open, onClose]);

  if (!open) return null;

  return (
    <div
      className="modal-backdrop"
      role="dialog"
      aria-modal="true"
      aria-labelledby={titleId}
      onClick={() => {
        if (closeOnBackdrop) onClose();
      }}
    >
      <div
        className="modal-card"
        style={{ maxWidth }}
        onClick={(event) => event.stopPropagation()}
      >
        <div className="ds-modal-header">
          <div>
            {eyebrow && <div className="section-eyebrow">{eyebrow}</div>}
            <h2 id={titleId} className="ds-modal-title">
              {title}
            </h2>
          </div>
          <button
            type="button"
            className="ds-modal-close ds-focusable"
            aria-label="Close modal"
            onClick={onClose}
          >
            <X size={18} />
          </button>
        </div>

        <div className="ds-modal-body">{children}</div>

        {footer && <div className="ds-modal-footer">{footer}</div>}
      </div>
    </div>
  );
};
