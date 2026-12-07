import { Link, useLocation, useNavigate } from 'react-router-dom';
import { NAV_LINKS } from '../data/simulathonContent';

export default function Footer() {
  const location = useLocation();
  const navigate = useNavigate();

  const handleSectionClick = (e, href) => {
    e.preventDefault();
    const id = href.replace('#', '');
    if (location.pathname !== '/') {
      navigate(`/${href}`);
      return;
    }
    const target = document.getElementById(id);
    if (target) {
      target.scrollIntoView({ behavior: 'smooth', block: 'start' });
    }
  };

  return (
    <footer className="relative z-10 border-t border-slate-200/80 bg-white/85 backdrop-blur-sm">
      <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-7 space-y-3">
        <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-4">
          <div className="space-y-1 text-xs sm:text-[13px] text-slate-600">
            <p>
              <span className="font-display font-bold text-slate-950">
                SIMULATHON 2027
              </span>{' '}
              · Mechanical Engineering – Hardware Edition · Department of
              Mechanical Engineering, Sri Eshwar College of Engineering,
              Coimbatore
            </p>
            <p>
              Official portal:{' '}
              <a
                href="https://thiran.sece.ac.in"
                target="_blank"
                rel="noopener noreferrer"
                className="text-[#0066cc] font-medium hover:underline"
              >
                thiran.sece.ac.in
              </a>
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-x-4 gap-y-2 text-xs sm:text-sm font-medium text-slate-600">
            {NAV_LINKS.map((link) => (
              <a
                key={link.href}
                href={link.href}
                onClick={(e) => handleSectionClick(e, link.href)}
                className="hover:text-[#0066cc] transition-colors"
              >
                {link.label}
              </a>
            ))}
            <span className="text-slate-300">|</span>
            <Link
              to="/login"
              className="hover:text-[#0066cc] transition-colors"
            >
              Login
            </Link>
            <Link
              to="/register"
              className="text-[#0066cc] font-semibold hover:underline"
            >
              Register ↗
            </Link>
          </div>
        </div>
      </div>
    </footer>
  );
}
