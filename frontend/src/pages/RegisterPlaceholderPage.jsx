import { Link } from 'react-router-dom';
import PublicLayout from '../layouts/PublicLayout';

export default function RegisterPlaceholderPage() {
  return (
    <PublicLayout>
      <section className="py-16 sm:py-24">
        <div className="max-w-xl mx-auto px-4 sm:px-6">
          <div className="section-card rounded-3xl overflow-hidden">
            <div className="h-1.5 w-full bg-gradient-to-r from-[#0066cc] via-purple-600 to-pink-600" />
            <div className="p-8 sm:p-10 text-center space-y-4">
              <p className="font-mono-code text-xs font-bold uppercase tracking-widest text-[#0066cc]">
                SIMULATHON 2027 · REGISTRATION PORTAL
              </p>
              <h1 className="font-display font-bold text-2xl sm:text-3xl text-slate-950">
                Registration Coming Soon
              </h1>
              <p className="text-sm sm:text-base text-slate-600 leading-relaxed">
                This is a temporary placeholder route for Milestone 2. Participant
                registration for Simulathon 2027 (28 January 2027) will be
                enabled in an upcoming milestone.
              </p>
              <div className="pt-3 flex flex-wrap items-center justify-center gap-3">
                <Link
                  to="/"
                  className="inline-flex items-center gap-2 px-5 py-2.5 rounded-xl bg-[#0066cc] hover:bg-[#0052a3] text-white text-sm font-semibold transition-colors"
                >
                  <span aria-hidden="true">←</span>
                  <span>Back to Simulathon 2027</span>
                </Link>
                <Link
                  to="/login"
                  className="inline-flex items-center px-5 py-2.5 rounded-xl border border-slate-200 bg-white hover:bg-slate-50 text-slate-700 text-sm font-medium transition-colors"
                >
                  Go to Login Placeholder
                </Link>
              </div>
            </div>
          </div>
        </div>
      </section>
    </PublicLayout>
  );
}
