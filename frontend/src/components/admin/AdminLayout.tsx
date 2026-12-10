import React, { Suspense, useEffect, useState } from 'react';
import { Link, NavLink, Outlet, useLocation } from 'react-router-dom';
import {
  ArrowUpRight,
  Award,
  CalendarRange,
  FileSpreadsheet,
  FolderKanban,
  LayoutDashboard,
  LogOut,
  LucideIcon,
  Menu,
  ShieldCheck,
  Users,
  X,
} from 'lucide-react';
import { AppBadge, AppButton } from '../ui';
import { useAdminAuth } from '../../context/AdminAuthContext';
import { EVENT_INFO } from '../../data/eventData';

export interface AdminNavItem {
  label: string;
  to: string;
  end?: boolean;
  icon: LucideIcon;
}

const BASE_ADMIN_NAV_ITEMS: AdminNavItem[] = [
  { label: 'Overview', to: '/admin', end: true, icon: LayoutDashboard },
  { label: 'Phase Management', to: '/admin/phases', icon: CalendarRange },
  { label: 'Quiz Management', to: '/admin/quizzes', icon: FileSpreadsheet },
  { label: 'Team Monitoring', to: '/admin/teams', icon: Users },
  { label: 'Shortlisting', to: '/admin/shortlisting', icon: Award },
  { label: 'Round 2 Review', to: '/admin/round-2', icon: FolderKanban },
];

const SUPER_ADMIN_NAV_ITEM: AdminNavItem = {
  label: 'Admin Accounts',
  to: '/admin/admins',
  icon: ShieldCheck,
};

const ROUTE_TITLES: Array<{ match: (pathname: string) => boolean; title: string }> = [
  { match: (p) => p === '/admin' || p === '/admin/', title: 'Dashboard Overview' },
  { match: (p) => p.startsWith('/admin/phases'), title: 'Phase Management' },
  { match: (p) => p.startsWith('/admin/quizzes'), title: 'Quiz Management' },
  { match: (p) => p.startsWith('/admin/teams'), title: 'Team Monitoring' },
  { match: (p) => p.startsWith('/admin/shortlisting'), title: 'Shortlisting' },
  { match: (p) => p.startsWith('/admin/round-2'), title: 'Round 2 Review & Evaluation' },
  { match: (p) => p.startsWith('/admin/admins'), title: 'Admin Account Management' },
];

function resolvePageTitle(pathname: string): string {
  const found = ROUTE_TITLES.find((entry) => entry.match(pathname));
  return found ? found.title : 'Admin Console';
}

export const AdminLayout: React.FC = () => {
  const { admin, profile, isSuperAdmin, logout } = useAdminAuth();
  const location = useLocation();
  const [drawerOpen, setDrawerOpen] = useState(false);

  const navItems = isSuperAdmin
    ? [...BASE_ADMIN_NAV_ITEMS, SUPER_ADMIN_NAV_ITEM]
    : BASE_ADMIN_NAV_ITEMS;

  const activeUsername = profile?.identifier ?? admin?.username ?? 'Administrator';
  const activeRole = profile?.role ?? admin?.role ?? 'ADMIN';
  const pageTitle = resolvePageTitle(location.pathname);

  useEffect(() => {
    setDrawerOpen(false);
  }, [location.pathname]);

  useEffect(() => {
    if (!drawerOpen) return;
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setDrawerOpen(false);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [drawerOpen]);

  const renderSidebarContents = (isMobileDrawer: boolean) => (
    <>
      <div className="admin-sidebar-accent" />
      <div className="admin-sidebar-brand">
        <Link
          to="/admin"
          className="brand-lockup ds-focusable"
          onClick={isMobileDrawer ? () => setDrawerOpen(false) : undefined}
        >
          <div className="brand-badge">T</div>
          <div>
            <div className="brand-text-top">{EVENT_INFO.brand}</div>
            <div className="brand-text-sub">Admin Console</div>
          </div>
        </Link>
        {isMobileDrawer && (
          <button
            type="button"
            className="ds-modal-close ds-focusable"
            aria-label="Close navigation menu"
            onClick={() => setDrawerOpen(false)}
          >
            <X size={18} />
          </button>
        )}
      </div>

      <div className="admin-sidebar-body">
        <div className="admin-sidebar-section-label">Management Modules</div>
        <nav className="admin-sidebar-nav" aria-label="Admin Navigation">
          {navItems.map((item) => {
            const IconComponent = item.icon;
            return (
              <NavLink
                key={item.to}
                to={item.to}
                end={item.end}
                onClick={isMobileDrawer ? () => setDrawerOpen(false) : undefined}
                className={({ isActive }) =>
                  ['admin-nav-link ds-focusable', isActive ? 'active' : '']
                    .filter(Boolean)
                    .join(' ')
                }
              >
                <IconComponent size={17} className="admin-nav-link-icon" />
                <span>{item.label}</span>
              </NavLink>
            );
          })}
        </nav>
      </div>

      <div className="admin-sidebar-footer">
        <div
          style={{
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'space-between',
            gap: '8px',
          }}
        >
          <span
            className="mono"
            style={{ fontSize: '0.72rem', color: 'var(--ink-secondary)', fontWeight: 600 }}
          >
            {activeUsername}
          </span>
          <AppBadge tone="blue" icon={<ShieldCheck size={11} />}>
            {activeRole}
          </AppBadge>
        </div>

        <Link
          to="/"
          className="admin-public-link ds-focusable"
          onClick={isMobileDrawer ? () => setDrawerOpen(false) : undefined}
        >
          <span>Public Event Site</span>
          <ArrowUpRight size={14} />
        </Link>
      </div>
    </>
  );

  return (
    <div className="admin-shell">
      <aside className="admin-sidebar" aria-label="Admin Sidebar">
        {renderSidebarContents(false)}
      </aside>

      {drawerOpen && (
        <>
          <div
            className="admin-mobile-backdrop"
            aria-hidden="true"
            onClick={() => setDrawerOpen(false)}
          />
          <aside
            className="admin-mobile-drawer"
            role="dialog"
            aria-modal="true"
            aria-label="Admin Mobile Navigation"
          >
            {renderSidebarContents(true)}
          </aside>
        </>
      )}

      <div className="admin-main-wrap">
        <header className="admin-topbar">
          <div className="admin-topbar-left">
            <button
              type="button"
              className="admin-mobile-toggle ds-focusable"
              aria-label="Open navigation menu"
              aria-expanded={drawerOpen}
              onClick={() => setDrawerOpen(true)}
            >
              <Menu size={19} />
            </button>
            <div style={{ minWidth: 0 }}>
              <div className="admin-topbar-eyebrow">THIRAN 2027 · SIMULATHON</div>
              <h1 className="admin-topbar-title">{pageTitle}</h1>
            </div>
          </div>

          <div className="admin-topbar-right">
            <div className="admin-user-chip">
              <span className="admin-user-name">{activeUsername}</span>
              <AppBadge tone="blue" dot>
                {activeRole}
              </AppBadge>
            </div>

            <AppButton
              variant="secondary"
              size="sm"
              leftIcon={<LogOut size={14} />}
              onClick={logout}
            >
              Log Out
            </AppButton>
          </div>
        </header>

        <main className="admin-content">
          <Suspense
            fallback={
              <div
                role="status"
                aria-live="polite"
                style={{
                  display: 'inline-flex',
                  alignItems: 'center',
                  gap: '10px',
                  color: 'var(--ink-secondary)',
                  fontSize: '0.92rem',
                }}
              >
                <span className="ds-spinner" style={{ color: 'var(--brand-blue)' }} aria-hidden="true" />
                <span>Loading module...</span>
              </div>
            }
          >
            <Outlet />
          </Suspense>
        </main>
      </div>
    </div>
  );
};

export default AdminLayout;
