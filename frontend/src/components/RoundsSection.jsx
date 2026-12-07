import { motion } from 'framer-motion';
import { ABOUT_CONTENT, ROUNDS, ROUNDS_HEADER } from '../data/simulathonContent';

export default function RoundsSection() {
  return (
    <section id="rounds" className="pt-12 pb-36 sm:pt-16 sm:pb-48 relative z-10">
      <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
        {/* Split Header Row (matching rounds.png & reference.mp4) */}
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-end mb-10">
          <div className="lg:col-span-6 space-y-2.5">
            <p className="text-xs font-bold tracking-widest uppercase text-[#0066cc]">
              {ROUNDS_HEADER.eyebrow}
            </p>
            <h2 className="font-display font-bold text-3xl sm:text-4xl lg:text-[42px] tracking-tight text-slate-950 leading-[1.12]">
              {ROUNDS_HEADER.heading}
            </h2>
          </div>

          <div className="lg:col-span-6">
            <p className="text-sm sm:text-[15px] text-slate-600 leading-relaxed max-w-xl lg:ml-auto">
              {ABOUT_CONTENT.paragraphs[3]}
            </p>
          </div>
        </div>

        {/* 3 Round Cards */}
        <div className="grid grid-cols-1 lg:grid-cols-3 gap-6 items-stretch">
          {ROUNDS.map((round, index) => (
            <motion.article
              key={round.id}
              initial={{ opacity: 0, y: 16 }}
              whileInView={{ opacity: 1, y: 0 }}
              viewport={{ once: true, amount: 0.1 }}
              transition={{ duration: 0.4, delay: index * 0.06 }}
              className="section-card rounded-2xl overflow-hidden flex flex-col"
            >
              {/* Colored Top Accent Bar */}
              <div className={`h-1 w-full ${round.accentColor}`} />

              <div className="p-6 sm:p-7 flex-1 flex flex-col">
                <p className="font-mono-code text-[11px] font-semibold uppercase tracking-wider text-[#0066cc]">
                  {round.code}
                </p>

                <div className="mt-3">
                  <span
                    className={`inline-block text-xs font-semibold px-3 py-1 rounded-full border ${round.badgeBg}`}
                  >
                    Mode: {round.mode}
                  </span>
                </div>

                <h3 className="mt-4 font-display font-bold text-lg text-slate-950 tracking-tight">
                  {round.subtitle}
                </h3>

                {round.participation && (
                  <div className="mt-3 px-3.5 py-2.5 rounded-xl bg-slate-50/90 border border-slate-200/70 text-xs sm:text-[13px] text-slate-700 leading-relaxed">
                    <span className="font-semibold text-slate-900">
                      Participation:{' '}
                    </span>
                    {round.participation}
                  </div>
                )}

                <div className="mt-4 space-y-3 text-sm text-slate-600 leading-relaxed">
                  {round.paragraphs.map((text, idx) => (
                    <p key={idx}>{text}</p>
                  ))}
                </div>

                <div className="mt-5 pt-4 border-t border-slate-200/70">
                  <p className="font-mono-code text-[11px] font-bold tracking-wider uppercase text-slate-900">
                    {round.listHeading}
                  </p>
                  <ul className="mt-2.5 space-y-1.5 text-sm text-slate-600">
                    {round.items.map((item) => (
                      <li key={item} className="flex items-start gap-2">
                        <span
                          aria-hidden="true"
                          className="mt-2 w-1.5 h-1.5 rounded-full bg-slate-400 shrink-0"
                        />
                        <span>{item}</span>
                      </li>
                    ))}
                  </ul>
                </div>

                <div className="mt-auto pt-5">
                  <div className="rounded-xl bg-slate-50/90 border border-slate-200/70 p-3.5 text-xs sm:text-[13px] text-slate-600 leading-relaxed">
                    <span className="font-semibold text-slate-900">
                      {round.footerLabel}{' '}
                    </span>
                    {round.footerText}
                  </div>
                </div>
              </div>
            </motion.article>
          ))}
        </div>
      </div>
    </section>
  );
}
