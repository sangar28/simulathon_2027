import { motion } from 'framer-motion';
import { ABOUT_CONTENT } from '../data/simulathonContent';

export default function AboutSection() {
  return (
    <section id="about" className="pt-12 pb-36 sm:pt-16 sm:pb-48 relative z-10">
      <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
        <motion.div
          initial={{ opacity: 0, y: 16 }}
          whileInView={{ opacity: 1, y: 0 }}
          viewport={{ once: true, amount: 0.12 }}
          transition={{ duration: 0.4 }}
          className="grid grid-cols-1 lg:grid-cols-12 gap-8 lg:gap-12 items-start"
        >
          {/* Left Title & Motto Column */}
          <div className="lg:col-span-4 space-y-3 pt-2">
            <p className="text-xs font-bold tracking-widest uppercase text-[#0066cc]">
              {ABOUT_CONTENT.eyebrow}
            </p>
            <h2 className="font-display font-bold text-3xl sm:text-4xl tracking-tight text-slate-950 leading-tight">
              {ABOUT_CONTENT.heading}
            </h2>
            <p className="font-display font-bold text-sm sm:text-base text-[#0066cc] pt-1">
              {ABOUT_CONTENT.closingMotto}
            </p>
          </div>

          {/* Right Frosted Card with Verbatim Paragraphs + Stage Boxes */}
          <div className="lg:col-span-8 section-card rounded-3xl p-6 sm:p-8 lg:p-10 space-y-6">
            <div className="space-y-4 text-slate-600 text-[15px] sm:text-base leading-relaxed">
              {ABOUT_CONTENT.paragraphs.map((paragraph, idx) => (
                <p key={idx}>{paragraph}</p>
              ))}
            </div>

            <div className="pt-2 grid grid-cols-1 sm:grid-cols-3 gap-3.5">
              {ABOUT_CONTENT.stages.map((stage) => (
                <div
                  key={stage.label}
                  className="rounded-xl bg-white/80 border border-slate-200/80 p-4"
                >
                  <p className="font-mono-code text-[11px] font-bold uppercase tracking-wider text-slate-500">
                    {stage.label}
                  </p>
                  <p className="mt-1 font-display font-bold text-sm text-slate-950 leading-snug">
                    {stage.title}
                  </p>
                  <p className="mt-1 text-xs text-slate-500">{stage.subtitle}</p>
                </div>
              ))}
            </div>
          </div>
        </motion.div>
      </div>
    </section>
  );
}
