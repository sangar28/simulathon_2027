import React, { useEffect, useState } from 'react';
import { Link, NavLink } from 'react-router-dom';
import { Menu, X } from 'lucide-react';
import { EVENT_INFO } from '../../data/eventData';

export interface PortalNavItem {
  label: string;
  to: string;
  end?: boolean;
}

export interface PortalNavbarProps {
  brandTitle?: string;
  brandSubtitle?: string;
  brandTo?: string;
  navItems?: PortalNavItem[];
  rightSlot?: React.ReactNode;
  scrollProgress?: number;
}

export const PortalNavbar: React.FC<PortalNavbarProps> = ({
  brandTitle = EVENT_INFO.brand,
  brandSubtitle = EVENT_INFO.brandSubtitle,
  brandTo = '/',
  navItems = [],
  rightSlot,
  scrollProgress,
}) => {
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);
  const [measuredScroll, setMeasuredScroll] = useState(0);

  useEffect(() => {
    if (typeof scrollProgress === 'number') return;
    const onScroll = () => {
      const max = Math.max(1, document.documentElement.scrollHeight - window.innerHeight);
      setMeasuredScroll(Math.min(100, Math.max(0, (window.scrollY / max) * 100)));
    };
    window.addEventListener('scroll', onScroll, { passive: true });
    return () => window.removeEventListener('scroll', onScroll);
  }, [scrollProgress]);

  const progressWidth = typeof scrollProgress === 'number' ? scrollProgress : measuredScroll;

  return (
    <header className="navbar">
      <div className="container navbar-inner">
        <Link to={brandTo} className="brand-lockup ds-focusable">
          <div className="brand-badge">T</div>
          <div>
            <div className="brand-text-top">{brandTitle}</div>
            <div className="brand-text-sub">{brandSubtitle}</div>
          </div>
        </Link>

        {navItems.length > 0 && (
          <nav className="nav-links" aria-label="Portal Navigation">
            {navItems.map((item) => (
              <NavLink
                key={item.to}
                to={item.to}
                end={item.end}
                className={({ isActive }) =>
                  ['portal-nav-link ds-focusable', isActive ? 'active' : ''].filter(Boolean).join(' ')
                }
              >
                {item.label}
              </NavLink>
            ))}
          </nav>
        )}

        <div className="nav-actions">
          {rightSlot}
          {navItems.length > 0 && (
            <button
              type="button"
              className="mobile-menu-btn ds-focusable"
              aria-label="Toggle Menu"
              aria-expanded={mobileMenuOpen}
              onClick={() => setMobileMenuOpen((prev) => !prev)}
            >
              {mobileMenuOpen ? <X size={20} /> : <Menu size={20} />}
            </button>
          )}
        </div>
      </div>

      <div className="navbar-scroll-bar" style={{ width: `${progressWidth}%` }} />

      {mobileMenuOpen && navItems.length > 0 && (
        <div className="container portal-mobile-drawer">
          {navItems.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.end}
              className={({ isActive }) =>
                ['portal-nav-link ds-focusable', isActive ? 'active' : ''].filter(Boolean).join(' ')
              }
              onClick={() => setMobileMenuOpen(false)}
            >
              {item.label}
            </NavLink>
          ))}
        </div>
      )}
    </header>
  );
};
