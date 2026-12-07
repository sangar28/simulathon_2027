import { motion } from 'framer-motion';
import { AWARDS_CONTENT } from '../data/simulathonContent';

export default function PrizesSection() {
  return (
    <section id="prizes" className="pt-12 pb-36 sm:pt-16 sm:pb-48 relative z-10">
      <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
        <motion.div
          initial={{ opacity: 0, y: 16 }}
          whileInView={{ opacity: 1, y: 0 }}
          viewport={{ once: true, amount: 0.12 }}
          transition={{ duration: 0.4 }}
          className="section-card rounded-3xl p-6 sm:p-10 lg:p-12"
        >
          {/* Header Row */}
          <div className="flex items-start justify-between gap-4 mb-8">
            <div className="space-y-2 max-w-2xl">
              <p className="text-xs font-bold tracking-widest uppercase text-[#0066cc]">
                {AWARDS_CONTENT.eyebrow}
              </p>
              <h2 className="font-display font-bold text-3xl sm:text-4xl tracking-tight text-slate-950">
                {AWARDS_CONTENT.heading}
              </h2>
              <p className="text-sm sm:text-base text-slate-600">
                {AWARDS_CONTENT.subtitle}
              </p>
            </div>
            <span
              aria-hidden="true"
              className="hidden sm:inline-flex w-11 h-11 rounded-2xl bg-blue-50 border border-blue-200/70 items-center justify-center text-xl shrink-0"
            >
              🏆
            </span>
          </div>

          {/* 3 Prize Tiers */}
          <div className="grid grid-cols-1 md:grid-cols-3 border border-slate-200/80 rounded-2xl overflow-hidden bg-white/90 divide-y md:divide-y-0 md:divide-x divide-slate-200/80">
            {AWARDS_CONTENT.tiers.map((tier) => (
              <div
                key={tier.title}
                className={`p-6 sm:p-7 border-t-[3px] ${tier.borderClass}`}
              >
                <p className="font-mono-code text-xs font-bold tracking-wider uppercase text-[#0066cc] flex items-center gap-1.5">
                  <span aria-hidden="true">{tier.medal}</span>
                  <span>{tier.title}</span>
                </p>
                <p className="mt-3 font-display font-extrabold text-3xl sm:text-4xl text-slate-950 tabular-nums">
                  {tier.amount}
                </p>
                <p className="mt-1.5 text-sm text-slate-500">{tier.perk}</p>
              </div>
            ))}
          </div>

          {/* Total Prize Pool Banner */}
          <div className="mt-6 rounded-2xl bg-gradient-to-r from-blue-50/90 via-sky-50/80 to-indigo-50/75 border border-blue-200/70 px-6 py-5 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
            <div>
              <p className="font-mono-code text-[11px] font-bold tracking-widest uppercase text-slate-600">
                {AWARDS_CONTENT.poolHeading}
              </p>
              <p className="font-display font-extrabold text-3xl sm:text-4xl text-[#0066cc] tabular-nums mt-0.5">
                {AWARDS_CONTENT.poolAmount}
              </p>
            </div>
            <p className="text-sm font-medium text-slate-700">
              {AWARDS_CONTENT.poolNote}
            </p>
          </div>
        </motion.div>
      </div>
    </section>
  );
}
