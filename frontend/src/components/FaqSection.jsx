import { useState } from 'react';
import { motion } from 'framer-motion';
import { FAQ_CONTENT } from '../data/simulathonContent';

export default function FaqSection() {
  const [openId, setOpenId] = useState(1);

  const toggleItem = (id) => {
    setOpenId((prev) => (prev === id ? null : id));
  };

  return (
    <section id="faq" className="pt-12 pb-20 sm:pt-16 sm:pb-28 relative z-10">
      <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
        <motion.div
          initial={{ opacity: 0, y: 16 }}
          whileInView={{ opacity: 1, y: 0 }}
          viewport={{ once: true, amount: 0.12 }}
          transition={{ duration: 0.4 }}
          className="section-card rounded-3xl p-6 sm:p-10 lg:p-12"
        >
          <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 lg:gap-12 items-start">
            {/* Left Intro */}
            <div className="lg:col-span-5 space-y-3">
              <p className="text-xs font-bold tracking-widest uppercase text-[#0066cc]">
                {FAQ_CONTENT.eyebrow}
              </p>
              <h2 className="font-display font-bold text-3xl sm:text-4xl tracking-tight text-slate-950 leading-tight">
                {FAQ_CONTENT.heading}
              </h2>
              <p className="text-sm sm:text-base text-slate-600 leading-relaxed max-w-md">
                {FAQ_CONTENT.subtitle}
              </p>
            </div>

            {/* Right Accordion */}
            <div className="lg:col-span-7 divide-y divide-slate-200/80">
              {FAQ_CONTENT.items.map((item) => {
                const isOpen = openId === item.id;
                const panelId = `faq-panel-${item.id}`;
                const buttonId = `faq-button-${item.id}`;

                return (
                  <div key={item.id} className="py-4 first:pt-1 last:pb-1">
                    <button
                      id={buttonId}
                      type="button"
                      onClick={() => toggleItem(item.id)}
                      aria-expanded={isOpen}
                      aria-controls={panelId}
                      className="w-full flex items-center justify-between gap-4 text-left py-1 focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600 rounded-lg"
                    >
                      <span className="font-display font-semibold text-sm sm:text-base text-slate-950">
                        {item.question}
                      </span>
                      <svg
                        className={`w-4 h-4 text-slate-500 shrink-0 transition-transform duration-200 ${
                          isOpen ? 'rotate-180' : ''
                        }`}
                        fill="none"
                        viewBox="0 0 24 24"
                        stroke="currentColor"
                        strokeWidth={2}
                        aria-hidden="true"
                      >
                        <path
                          strokeLinecap="round"
                          strokeLinejoin="round"
                          d="M19 9l-7 7-7-7"
                        />
                      </svg>
                    </button>

                    {isOpen && (
                      <div
                        id={panelId}
                        role="region"
                        aria-labelledby={buttonId}
                        className="mt-2.5 pr-6 text-sm text-slate-600 leading-relaxed space-y-2"
                      >
                        <p>{item.answer}</p>
                        {item.bullets && (
                          <ul className="space-y-1 pl-4 list-disc text-slate-600">
                            {item.bullets.map((bullet) => (
                              <li key={bullet}>{bullet}</li>
                            ))}
                          </ul>
                        )}
                      </div>
                    )}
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
