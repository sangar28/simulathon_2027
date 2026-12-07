import { motion } from 'framer-motion';
import { WHY_PARTICIPATE_CONTENT } from '../data/simulathonContent';

function ReasonIcon() {
  return (
    <svg
      className="w-4 h-4 text-[#0066cc]"
      fill="none"
      viewBox="0 0 24 24"
      stroke="currentColor"
      strokeWidth={2}
      aria-hidden="true"
    >
      <path
        strokeLinecap="round"
        strokeLinejoin="round"
        d="M9 12l2 2 4-4m6 2a9 9 0 11-18 0 9 9 0 0118 0z"
      />
    </svg>
  );
}

export default function WhyParticipateSection() {
  return (
    <section
      id="why-participate"
      className="pt-12 pb-36 sm:pt-16 sm:pb-48 relative z-10"
    >
      <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
        <motion.div
          initial={{ opacity: 0, y: 16 }}
          whileInView={{ opacity: 1, y: 0 }}
          viewport={{ once: true, amount: 0.12 }}
          transition={{ duration: 0.4 }}
          className="section-card rounded-3xl p-6 sm:p-10 lg:p-12"
        >
          <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 lg:gap-10 items-start">
            {/* Left Heading Column (matching video 00:56–01:03) */}
            <div className="lg:col-span-4 space-y-2.5">
              <p className="text-xs font-bold tracking-widest uppercase text-[#0066cc]">
                {WHY_PARTICIPATE_CONTENT.eyebrow}
              </p>
              <h2 className="font-display font-bold text-3xl sm:text-4xl tracking-tight text-slate-950 leading-tight">
                {WHY_PARTICIPATE_CONTENT.heading}
              </h2>
            </div>

            {/* Right 2x4 Feature Cards Grid */}
            <div className="lg:col-span-8 grid grid-cols-1 sm:grid-cols-2 gap-4">
              {WHY_PARTICIPATE_CONTENT.points.map((point) => (
                <div
                  key={point}
                  className="rounded-2xl bg-white/80 backdrop-blur-[2px] border border-slate-200/80 p-4 sm:p-5 shadow-xs flex items-start gap-3.5"
                >
                  <span className="w-8 h-8 rounded-full bg-blue-50 border border-blue-200/80 flex items-center justify-center shrink-0 mt-0.5">
                    <ReasonIcon />
                  </span>
                  <p className="text-sm sm:text-[15px] text-slate-700 leading-relaxed font-medium">
                    {point}
                  </p>
                </div>
              ))}
            </div>
          </div>
        </motion.div>
      </div>
    </section>
  );
}
