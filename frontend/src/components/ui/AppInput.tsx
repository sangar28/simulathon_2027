import React, { useId, useState } from 'react';
import { Eye, EyeOff } from 'lucide-react';

export interface AppInputProps extends React.InputHTMLAttributes<HTMLInputElement> {
  label: string;
  hint?: string;
  error?: string;
  allowPasswordToggle?: boolean;
}

export const AppInput = React.forwardRef<HTMLInputElement, AppInputProps>(
  (
    {
      label,
      hint,
      error,
      id,
      type = 'text',
      required,
      allowPasswordToggle = false,
      className = '',
      ...rest
    },
    ref
  ) => {
    const generatedId = useId();
    const inputId = id ?? generatedId;
    const errorId = `${inputId}-error`;
    const hintId = `${inputId}-hint`;
    const [showPassword, setShowPassword] = useState(false);

    const isPasswordToggleable = type === 'password' && allowPasswordToggle;
    const resolvedType = isPasswordToggleable && showPassword ? 'text' : type;

    const describedBy = [hint ? hintId : '', error ? errorId : ''].filter(Boolean).join(' ') || undefined;

    const inputClasses = [
      'ds-input',
      isPasswordToggleable ? 'ds-input-with-action' : '',
      error ? 'ds-input-error' : '',
      className,
    ]
      .filter(Boolean)
      .join(' ');

    return (
      <div className="ds-field">
        <div className="ds-field-label-row">
          <label htmlFor={inputId} className="ds-field-label">
            <span>{label}</span>
            {required && (
              <span className="ds-field-required" aria-hidden="true">
                *
              </span>
            )}
          </label>
          {hint && (
            <span id={hintId} className="ds-field-hint">
              {hint}
            </span>
          )}
        </div>

        <div className="ds-input-wrap">
          <input
            ref={ref}
            id={inputId}
            type={resolvedType}
            required={required}
            aria-invalid={error ? true : undefined}
            aria-describedby={describedBy}
            className={inputClasses}
            {...rest}
          />
          {isPasswordToggleable && (
            <button
              type="button"
              className="ds-input-action ds-focusable"
              onClick={() => setShowPassword((prev) => !prev)}
              aria-label={showPassword ? 'Hide password' : 'Show password'}
              aria-pressed={showPassword}
            >
              {showPassword ? <EyeOff size={16} /> : <Eye size={16} />}
            </button>
          )}
        </div>

        {error && (
          <span id={errorId} className="ds-field-error" role="alert">
            {error}
          </span>
        )}
      </div>
    );
  }
);

AppInput.displayName = 'AppInput';
