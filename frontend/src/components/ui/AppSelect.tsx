import React, { useId } from 'react';

export interface AppSelectOption {
  value: string;
  label: string;
  disabled?: boolean;
}

export interface AppSelectProps extends React.SelectHTMLAttributes<HTMLSelectElement> {
  label: string;
  options: AppSelectOption[];
  placeholder?: string;
  hint?: string;
  error?: string;
}

export const AppSelect = React.forwardRef<HTMLSelectElement, AppSelectProps>(
  ({ label, options, placeholder, hint, error, id, required, className = '', ...rest }, ref) => {
    const generatedId = useId();
    const selectId = id ?? generatedId;
    const errorId = `${selectId}-error`;
    const hintId = `${selectId}-hint`;
    const describedBy = [hint ? hintId : '', error ? errorId : ''].filter(Boolean).join(' ') || undefined;

    const selectClasses = ['ds-select', error ? 'ds-input-error' : '', className]
      .filter(Boolean)
      .join(' ');

    return (
      <div className="ds-field">
        <div className="ds-field-label-row">
          <label htmlFor={selectId} className="ds-field-label">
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

        <select
          ref={ref}
          id={selectId}
          required={required}
          aria-invalid={error ? true : undefined}
          aria-describedby={describedBy}
          className={selectClasses}
          {...rest}
        >
          {placeholder && (
            <option value="" disabled={required}>
              {placeholder}
            </option>
          )}
          {options.map((opt) => (
            <option key={opt.value} value={opt.value} disabled={opt.disabled}>
              {opt.label}
            </option>
          ))}
        </select>

        {error && (
          <span id={errorId} className="ds-field-error" role="alert">
            {error}
          </span>
        )}
      </div>
    );
  }
);

AppSelect.displayName = 'AppSelect';
