import { motion } from 'framer-motion';
import { DOMAINS_HEADER, TECHNICAL_DOMAINS } from '../data/simulathonContent';

export default function DomainsSection() {
  return (
    <section id="domains" className="pt-12 pb-32 sm:pt-16 sm:pb-44 relative z-10">
      <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
        <div className="section-card rounded-3xl p-6 sm:p-10 lg:p-12">
          {/* Header Row */}
          <div className="grid grid-cols-1 lg:grid-cols-12 gap-4 items-end mb-8">
            <div className="lg:col-span-6 space-y-2">
              <p className="text-xs font-bold tracking-widest uppercase text-[#0066cc]">
                {DOMAINS_HEADER.eyebrow}
              </p>
              <h2 className="font-display font-bold text-3xl sm:text-4xl tracking-tight text-slate-950">
                {DOMAINS_HEADER.heading}
              </h2>
            </div>
            <div className="lg:col-span-6 lg:text-right">
              <p className="text-sm sm:text-base text-slate-600">
                {DOMAINS_HEADER.subtitle}
              </p>
            </div>
          </div>

          {/* 8 Domain Cards Grid */}
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
            {TECHNICAL_DOMAINS.map((domain, index) => (
              <motion.div
                key={domain.code}
                initial={{ opacity: 0, y: 12 }}
                whileInView={{ opacity: 1, y: 0 }}
                viewport={{ once: true, amount: 0.1 }}
                transition={{ duration: 0.35, delay: index * 0.03 }}
                className="rounded-2xl bg-white/80 backdrop-blur-[2px] border border-slate-200/80 p-5 shadow-xs hover:border-blue-200 transition-colors"
              >
                <p className="font-mono-code text-xs font-bold text-[#0066cc]">
                  {domain.code}
                </p>
                <h3 className="mt-2 font-display font-bold text-sm text-slate-950 tracking-tight">
                  {domain.title}
                </h3>
                <p className="mt-2 text-xs sm:text-[13px] text-slate-600 leading-relaxed">
                  {domain.description}
                </p>
              </motion.div>
            ))}
          </div>
        </div>
      </div>
    </section>
  );
}
