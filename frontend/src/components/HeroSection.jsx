import { Link } from 'react-router-dom';
import { motion } from 'framer-motion';
import cardPosterImg from '../assets/card.webp';
import { HERO_CONTENT } from '../data/simulathonContent';

function PosterCard() {
  return (
    <div className="relative mx-auto w-full max-w-[330px] sm:max-w-[360px] lg:rotate-[3deg] transition-transform duration-300">
      <div className="rounded-2xl overflow-hidden shadow-[0_24px_60px_-15px_rgba(15,23,42,0.3)] border border-slate-900/15 bg-[#0d192b]">
        <div className="aspect-square w-full overflow-hidden bg-[#facc15]">
          <img
            src={cardPosterImg}
            alt="Simulathon 2027 – From Concepts to Creations official event card"
            className="w-full h-full object-cover"
            loading="eager"
          />
        </div>

        <div className="px-4 py-3.5 bg-[#0d192b] text-white flex items-center justify-between gap-3">
          <div className="text-[10px] leading-snug tracking-wide text-slate-200">
            <p className="font-semibold uppercase">
              Department of Mechanical Engineering · Sri Eshwar College of Engineering
            </p>
            <p className="text-slate-400 font-semibold mt-0.5">THIRAN · 2027</p>
          </div>
          <Link
            to="/register"
            aria-label="Go to Simulathon 2027 registration"
            className="shrink-0 w-8 h-8 rounded-full border border-white/25 bg-white/10 hover:bg-white/20 flex items-center justify-center text-xs transition-colors"
          >
            ↗
          </Link>
        </div>
      </div>
    </div>
  );
}

export default function HeroSection() {
  const handleExploreRounds = (e) => {
    e.preventDefault();
    const target = document.getElementById('rounds');
    if (target) {
      target.scrollIntoView({ behavior: 'smooth', block: 'start' });
    }
  };

  return (
    <section
      id="hero"
      className="relative pt-10 pb-8 sm:pt-14 sm:pb-12"
    >
      <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 relative z-10">
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-10 lg:gap-8 items-center">
          {/* Left Hero Copy */}
          <motion.div
            initial={{ opacity: 0, y: 14 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.45 }}
            className="lg:col-span-7 space-y-5"
          >
            {/* Badges */}
            <div className="flex flex-wrap items-center gap-2.5">
              <span className="font-mono-code text-xs px-3 py-1 rounded-full bg-blue-50/90 text-[#0066cc] border border-blue-200">
                {HERO_CONTENT.edition}
              </span>
              <span className="font-mono-code text-xs px-3 py-1 rounded-full bg-amber-50/90 text-amber-800 border border-amber-200">
                {HERO_CONTENT.date}
              </span>
              <span className="font-mono-code text-xs px-3 py-1 rounded-full bg-pink-50/90 text-pink-700 border border-pink-200">
                {HERO_CONTENT.prizePoolLabel}
              </span>
            </div>

            {/* Display Title */}
            <div>
              <h1 className="font-display font-extrabold text-4xl sm:text-5xl xl:text-[58px] tracking-tight text-slate-950 leading-[1.06]">
                <span>{HERO_CONTENT.titleMain}</span>
                <span className="simulathon-gradient-text">
                  {HERO_CONTENT.titleAccent}
                </span>{' '}
                <span className="text-slate-900 font-bold">{HERO_CONTENT.year}</span>
              </h1>
              <p className="mt-3 font-display font-bold text-sm sm:text-base tracking-wider text-[#0066cc]">
                {HERO_CONTENT.tagline}
              </p>
            </div>

            {/* Intro Description */}
            <p className="max-w-xl text-base sm:text-[17px] leading-relaxed text-slate-600">
              {HERO_CONTENT.description}
            </p>

            {/* Date & Venue */}
            <div className="flex flex-wrap items-center gap-x-5 gap-y-2 text-sm text-slate-700">
              <span className="inline-flex items-center gap-2 font-medium">
                <span aria-hidden="true">📅</span>
                <span>{HERO_CONTENT.date}</span>
              </span>
              <span className="inline-flex items-center gap-2 font-medium">
                <span aria-hidden="true">📍</span>
                <span>{HERO_CONTENT.venue}</span>
              </span>
            </div>

            {/* Prize Pool Summary Pill */}
            <div className="inline-flex flex-wrap items-center gap-x-3 gap-y-1.5 px-4 py-2.5 rounded-xl bg-white/90 backdrop-blur-sm border border-slate-200/90 shadow-sm text-sm">
              <span className="font-bold text-slate-900 inline-flex items-center gap-1.5">
                <span aria-hidden="true">🏆</span>
                <span>{HERO_CONTENT.prizePoolLabel}</span>
              </span>
              <span className="text-slate-300 hidden sm:inline">|</span>
              <div className="flex flex-wrap items-center gap-2.5">
                {HERO_CONTENT.prizesBreakdown.map((item, idx) => (
                  <span
                    key={item.amount}
                    className="inline-flex items-center gap-1 font-semibold text-[#0066cc]"
                  >
                    <span aria-hidden="true">{item.medal}</span>
                    <span>{item.amount}</span>
                    {idx < HERO_CONTENT.prizesBreakdown.length - 1 && (
                      <span className="text-slate-300 ml-1.5">|</span>
                    )}
                  </span>
                ))}
              </div>
            </div>

            {/* Primary CTAs */}
            <div className="flex flex-wrap items-center gap-3.5 pt-1">
              <Link
                to="/register"
                className="inline-flex items-center gap-2 px-6 py-3 rounded-xl bg-[#0066cc] hover:bg-[#0052a3] text-white font-semibold text-sm shadow-md shadow-blue-600/15 transition-colors"
              >
                <span>{HERO_CONTENT.ctaLabel}</span>
                <span aria-hidden="true">↗</span>
              </Link>
              <a
                href="#rounds"
                onClick={handleExploreRounds}
                className="inline-flex items-center gap-2 px-5 py-3 rounded-xl bg-white/95 hover:bg-slate-50 text-slate-800 font-medium text-sm border border-slate-200 shadow-sm transition-colors"
              >
                <span>Explore the rounds</span>
                <span aria-hidden="true">→</span>
              </a>
            </div>
          </motion.div>

          {/* Right Poster Card */}
          <motion.div
            initial={{ opacity: 0, y: 18 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.5, delay: 0.08 }}
            className="lg:col-span-5"
          >
            <PosterCard />
          </motion.div>
        </div>

        {/* Open Showcase Space for the Fixed 3D Quadruped Robot */}
        <div
          aria-hidden="true"
          className="h-56 sm:h-72 lg:h-64 pointer-events-none"
        />
      </div>
    </section>
  );
}
