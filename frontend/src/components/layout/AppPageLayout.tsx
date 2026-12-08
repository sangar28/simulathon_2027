import React from 'react';
import { PortalFooter, PortalFooterProps } from './PortalFooter';
import { PortalNavbar, PortalNavbarProps } from './PortalNavbar';

export interface AppPageLayoutProps {
  navbar?: PortalNavbarProps;
  footer?: PortalFooterProps;
  mainClassName?: string;
  children: React.ReactNode;
}

export const AppPageLayout: React.FC<AppPageLayoutProps> = ({
  navbar,
  footer,
  mainClassName = '',
  children,
}) => {
  return (
    <div className="portal-shell">
      <PortalNavbar {...navbar} />
      <main className={['portal-main', mainClassName].filter(Boolean).join(' ')}>
        <div className="container">{children}</div>
      </main>
      <PortalFooter {...footer} />
    </div>
  );
};
