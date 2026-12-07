import { motion } from 'framer-motion';
import {
  EVALUATION_CRITERIA,
  EVENT_DETAILS,
  RULES_LIST,
} from '../data/simulathonContent';

export default function GuidelinesSection() {
  return (
    <section id="rules" className="pt-12 pb-28 sm:pt-16 sm:pb-36 relative z-10">
      <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
        <div className="section-card rounded-3xl p-6 sm:p-10 lg:p-12">
          <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 lg:gap-10 items-start">
            {/* Left Column: Rules & Regulations */}
            <motion.div
              initial={{ opacity: 0, y: 14 }}
              whileInView={{ opacity: 1, y: 0 }}
              viewport={{ once: true, amount: 0.1 }}
              transition={{ duration: 0.4 }}
              className="lg:col-span-5"
            >
              <p className="text-xs font-bold tracking-widest uppercase text-[#0066cc]">
                RULES &amp; REGULATIONS
              </p>
              <h2 className="mt-2 font-display font-bold text-3xl sm:text-4xl tracking-tight text-slate-950 leading-tight">
                Competition guidelines
              </h2>

              <ol className="mt-6 space-y-3.5 text-sm text-slate-700 leading-relaxed">
                {RULES_LIST.map((rule, index) => (
                  <li key={index} className="flex items-start gap-3">
                    <span className="font-mono-code text-xs font-bold text-[#0066cc] min-w-[1.5rem] pt-0.5">
                      {index + 1}.
                    </span>
                    <span>{rule}</span>
                  </li>
                ))}
              </ol>
            </motion.div>

            {/* Right Column: Evaluation Criteria + Event Details */}
            <div className="lg:col-span-7 space-y-6">
              <motion.div
                id="evaluation"
                initial={{ opacity: 0, y: 14 }}
                whileInView={{ opacity: 1, y: 0 }}
                viewport={{ once: true, amount: 0.1 }}
                transition={{ duration: 0.4, delay: 0.05 }}
                className="rounded-2xl bg-white/85 backdrop-blur-[2px] border border-slate-200/85 p-6 sm:p-7 shadow-xs"
              >
                <p className="text-xs font-bold tracking-widest uppercase text-[#0066cc]">
                  {EVALUATION_CRITERIA.eyebrow}
                </p>
                <h3 className="mt-1.5 font-display font-bold text-2xl text-slate-950">
                  {EVALUATION_CRITERIA.heading}
                </h3>
                <p className="mt-2 text-sm text-slate-600 leading-relaxed">
                  {EVALUATION_CRITERIA.description}
                </p>

                <div className="mt-5 overflow-x-auto">
                  <table className="w-full text-left border-collapse">
                    <thead>
                      <tr className="border-b border-slate-200 text-[11px] font-mono-code uppercase tracking-wider text-slate-500">
                        <th className="py-2.5 pr-4 font-semibold">
                          EVALUATION PARAMETER
                        </th>
                        <th className="py-2.5 text-right font-semibold">
                          WEIGHTAGE
                        </th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-100 text-sm">
                      {EVALUATION_CRITERIA.rows.map((row) => (
                        <tr key={row.parameter}>
                          <td className="py-2.5 pr-4 text-slate-700">
                            {row.parameter}
                          </td>
                          <td className="py-2.5 text-right font-semibold text-slate-900 tabular-nums">
                            {row.weightage}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                    <tfoot>
                      <tr className="bg-blue-50/80 text-[#0066cc] font-bold text-sm">
                        <td className="py-2.5 px-3 rounded-l-lg">
                          {EVALUATION_CRITERIA.total.parameter}
                        </td>
                        <td className="py-2.5 px-3 text-right rounded-r-lg tabular-nums">
                          {EVALUATION_CRITERIA.total.weightage}
                        </td>
                      </tr>
                    </tfoot>
                  </table>
                </div>

                <p className="mt-4 text-xs italic text-slate-500">
                  {EVALUATION_CRITERIA.note}
                </p>
              </motion.div>

              <motion.div
                id="details"
                initial={{ opacity: 0, y: 14 }}
                whileInView={{ opacity: 1, y: 0 }}
                viewport={{ once: true, amount: 0.1 }}
                transition={{ duration: 0.4, delay: 0.1 }}
                className="rounded-2xl bg-white/85 backdrop-blur-[2px] border border-slate-200/85 p-6 sm:p-7 shadow-xs"
              >
                <p className="text-xs font-bold tracking-widest uppercase text-[#0066cc]">
                  EVENT DETAILS
                </p>
                <h3 className="mt-1.5 font-display font-bold text-2xl text-slate-950">
                  Official summary
                </h3>

                <dl className="mt-4 divide-y divide-slate-100 text-sm">
                  {EVENT_DETAILS.map((item) => (
                    <div
                      key={item.label}
                      className="py-2.5 grid grid-cols-1 sm:grid-cols-12 gap-1 sm:gap-4"
                    >
                      <dt className="sm:col-span-5 text-slate-500 font-medium">
                        {item.label}
                      </dt>
                      <dd className="sm:col-span-7 text-slate-900 font-semibold sm:text-right">
                        {item.value}
                      </dd>
                    </div>
                  ))}
                </dl>
              </motion.div>
            </div>
          </div>
        </div>
      </div>
    </section>
  );
}
