import React from 'react';

export interface AppSpecRow {
  label: React.ReactNode;
  value: React.ReactNode;
  mono?: boolean;
}

export interface AppSpecTableProps {
  rows: AppSpecRow[];
  className?: string;
}

export const AppSpecTable: React.FC<AppSpecTableProps> = ({ rows, className = '' }) => {
  return (
    <div className={['spec-table', className].filter(Boolean).join(' ')}>
      {rows.map((row, idx) => (
        <div key={idx} className="spec-row">
          <div className="spec-label">{row.label}</div>
          <div className={['spec-value', row.mono ? 'spec-value-mono' : ''].filter(Boolean).join(' ')}>
            {row.value}
          </div>
        </div>
      ))}
    </div>
  );
};
