import { useState } from 'react';
import { Link } from 'react-router-dom';
import { motion } from 'framer-motion';
import { FINAL_CTA_CONTENT } from '../data/simulathonContent';

export default function FinalCtaSection() {
  const [copiedPhone, setCopiedPhone] = useState(null);

  const handleCopy = async (phone) => {
    try {
      if (navigator?.clipboard?.writeText) {
        await navigator.clipboard.writeText(phone);
      }
      setCopiedPhone(phone);
      setTimeout(() => {
        setCopiedPhone((current) => (current === phone ? null : current));
      }, 2000);
    } catch {
      // Clipboard API unavailable in restricted contexts
    }
  };

  return (
    <section id="register-cta" className="py-12 sm:py-16 relative z-10">
      <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
        <motion.div
          initial={{ opacity: 0, y: 16 }}
          whileInView={{ opacity: 1, y: 0 }}
          viewport={{ once: true, amount: 0.12 }}
          transition={{ duration: 0.4 }}
          className="section-card rounded-3xl overflow-hidden p-6 sm:p-10 lg:p-12"
        >
          <div className="max-w-2xl space-y-4">
            <p className="text-xs font-bold tracking-widest uppercase text-[#0066cc]">
              FINAL CALL TO ACTION
            </p>
            <h2 className="font-display font-extrabold text-3xl sm:text-4xl tracking-tight text-slate-950 leading-tight">
              {FINAL_CTA_CONTENT.heading}
            </h2>

            <div className="space-y-2.5 text-sm sm:text-base text-slate-600 leading-relaxed">
              {FINAL_CTA_CONTENT.paragraphs.map((paragraph, idx) => (
                <p key={idx}>{paragraph}</p>
              ))}
            </div>

            <div className="pt-1 flex flex-wrap items-center gap-2.5">
              <span className="font-mono-code text-xs font-semibold px-3 py-1 rounded-full bg-blue-50 text-[#0066cc] border border-blue-200">
                {FINAL_CTA_CONTENT.tagline}
              </span>
              <span className="font-mono-code text-xs font-semibold px-3 py-1 rounded-full bg-amber-50 text-amber-800 border border-amber-200">
                📅 {FINAL_CTA_CONTENT.date}
              </span>
            </div>

            <div className="pt-1 flex flex-wrap items-center gap-3">
              <Link
                to="/register"
                className="inline-flex items-center gap-2 px-6 py-3 rounded-xl bg-[#0066cc] hover:bg-[#0052a3] text-white font-semibold text-sm shadow-md shadow-blue-600/15 transition-colors"
              >
                <span>{FINAL_CTA_CONTENT.ctaLabel}</span>
                <span aria-hidden="true">↗</span>
              </Link>
              <Link
                to="/login"
                className="inline-flex items-center gap-2 px-5 py-3 rounded-xl bg-white hover:bg-slate-50 text-slate-800 font-medium text-sm border border-slate-200 transition-colors"
              >
                <span>Login</span>
              </Link>
            </div>

            <p className="text-xs sm:text-sm text-slate-500 pt-1">
              {FINAL_CTA_CONTENT.organiserLine1} ·{' '}
              {FINAL_CTA_CONTENT.organiserLine2}
            </p>
          </div>

          {/* Event Coordinators Strip */}
          <div className="mt-8 pt-6 border-t border-slate-200/80">
            <p className="text-sm font-semibold text-slate-900 mb-4">
              Event coordinators
            </p>

            <div className="divide-y divide-slate-200/75 rounded-2xl border border-slate-200/80 bg-white/85">
              {FINAL_CTA_CONTENT.coordinators.map((coord) => {
                const isCopied = copiedPhone === coord.phone;
                return (
                  <div
                    key={coord.name}
                    className="px-4 sm:px-6 py-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3"
                  >
                    <div>
                      <p className="text-xs text-slate-500">{coord.role}</p>
                      <p className="font-display font-bold text-base text-slate-950">
                        {coord.name}
                      </p>
                    </div>

                    <div className="flex items-center gap-3">
                      <a
                        href={`tel:${coord.phone.replace(/\s+/g, '')}`}
                        className="font-mono-code text-xs sm:text-sm font-semibold text-[#0066cc] hover:underline"
                      >
                        {coord.phone}
                      </a>
                      <button
                        type="button"
                        onClick={() => handleCopy(coord.phone)}
                        className="px-3 py-1.5 rounded-lg border border-slate-200 bg-slate-50 hover:bg-slate-100 text-xs font-medium text-slate-700 transition-colors"
                      >
                        {isCopied ? 'Copied' : 'Copy'}
                      </button>
                    </div>
                  </div>
                );
              })}
            </div>
          </div>
        </motion.div>
      </div>
    </section>
  );
}
