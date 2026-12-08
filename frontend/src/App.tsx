import React, { useEffect, useRef, useState } from 'react';
import {
  Activity,
  ArrowRight,
  ArrowUpRight,
  BarChart3,
  Box,
  Calendar,
  Check,
  CheckCircle2,
  ChevronDown,
  Clock,
  Copy,
  MapPin,
  Menu,
  Phone,
  Sparkles,
  Trophy,
  X,
} from 'lucide-react';
import { BackgroundCadCanvas, DogBubbleState } from './components/BackgroundCadCanvas';
import {
  COMPETITION_ROUNDS,
  COORDINATORS,
  EVALUATION_CRITERIA,
  EVENT_DETAILS_ROWS,
  EVENT_INFO,
  FAQS,
  OVERVIEW_STAGE_HIGHLIGHTS,
  PRIZES,
  RULES_LIST,
  TECHNICAL_DOMAINS,
  WHY_PARTICIPATE_ITEMS,
} from './data/eventData';

export function App() {
  const [openFaqIdx, setOpenFaqIdx] = useState<number>(0);
  const [mobileMenuOpen, setMobileMenuOpen] = useState<boolean>(false);
  const [registerModalOpen, setRegisterModalOpen] = useState<boolean>(false);
  const [copiedPhone, setCopiedPhone] = useState<string | null>(null);
  const [scrollPercent, setScrollPercent] = useState<number>(0);
  const [posterTilt, setPosterTilt] = useState<{ rx: number; ry: number }>({ rx: 0, ry: 0 });

  const posterRef = useRef<HTMLDivElement | null>(null);
  const overviewRef = useRef<HTMLElement | null>(null);
  const challengeRef = useRef<HTMLElement | null>(null);
  const scheduleRef = useRef<HTMLElement | null>(null);
  const participationRef = useRef<HTMLElement | null>(null);
  const prizesRef = useRef<HTMLElement | null>(null);
  const sponsorsRef = useRef<HTMLElement | null>(null);

  const [dogBubble, setDogBubble] = useState<DogBubbleState>({
    visible: false,
    text: '',
    screenX: 0,
    screenY: 0,
  });

  useEffect(() => {
    const onScroll = () => {
      const max = Math.max(1, document.documentElement.scrollHeight - window.innerHeight);
      setScrollPercent(Math.min(100, Math.max(0, (window.scrollY / max) * 100)));
    };
    window.addEventListener('scroll', onScroll, { passive: true });
    return () => window.removeEventListener('scroll', onScroll);
  }, []);

  const handlePosterMove = (e: React.MouseEvent<HTMLDivElement>) => {
    if (posterRef.current?.dataset.choreoActive === '1') return;
    const rect = e.currentTarget.getBoundingClientRect();
    const nx = (e.clientX - rect.left) / rect.width - 0.5;
    const ny = (e.clientY - rect.top) / rect.height - 0.5;
    setPosterTilt({ rx: -ny * 7, ry: nx * 7 });
  };

  const handleCopyPhone = (phone: string) => {
    navigator.clipboard?.writeText(phone).catch(() => {});
    setCopiedPhone(phone);
    setTimeout(() => setCopiedPhone(null), 1800);
  };

  const navItems = [
    { label: 'About', href: '#overview' },
    { label: 'Rounds', href: '#challenge' },
    { label: 'Domains', href: '#schedule' },
    { label: 'Rules', href: '#participation' },
    { label: 'Prizes', href: '#prizes' },
    { label: 'FAQ', href: '#faq' },
  ];

  const pillarIcons = [
    <Box key="box" size={20} strokeWidth={1.8} />,
    <Activity key="act" size={20} strokeWidth={1.8} />,
    <BarChart3 key="bar" size={20} strokeWidth={1.8} />,
  ];

  return (
    <div>
      {/* Full-Page Interactive 3D CAD Experience (press & drag any 3D model to inspect from any angle) */}
      <BackgroundCadCanvas
        posterRef={posterRef}
        overviewRef={overviewRef}
        challengeRef={challengeRef}
        scheduleRef={scheduleRef}
        participationRef={participationRef}
        prizesRef={prizesRef}
        sponsorsRef={sponsorsRef}
        onBubbleChange={setDogBubble}
      />

      {dogBubble.visible && (
        <div
          className="dog-speech-bubble"
          style={{ left: dogBubble.screenX, top: dogBubble.screenY }}
        >
          <span className="dog-speech-dot" />
          <span>{dogBubble.text}</span>
        </div>
      )}

      {/* Sticky Header with Scroll Progress Indicator */}
      <header className="navbar">
        <div className="container navbar-inner">
          <a href="#top" className="brand-lockup">
            <div className="brand-badge">T</div>
            <div>
              <div className="brand-text-top">{EVENT_INFO.brand}</div>
              <div className="brand-text-sub">{EVENT_INFO.brandSubtitle}</div>
            </div>
          </a>

          <nav className="nav-links" aria-label="Primary Navigation">
            {navItems.map((item) => (
              <a key={item.href} href={item.href}>
                {item.label}
              </a>
            ))}
          </nav>

          <div className="nav-actions">
            <button
              type="button"
              className="btn-primary btn-sm"
              onClick={() => setRegisterModalOpen(true)}
            >
              <span>Register</span>
              <ArrowUpRight size={15} />
            </button>

            <button
              type="button"
              className="mobile-menu-btn"
              aria-label="Toggle Menu"
              onClick={() => setMobileMenuOpen((v) => !v)}
            >
              {mobileMenuOpen ? <X size={20} /> : <Menu size={20} />}
            </button>
          </div>
        </div>

        <div className="navbar-scroll-bar" style={{ width: `${scrollPercent}%` }} />

        {mobileMenuOpen && (
          <div
            className="container"
            style={{
              paddingBottom: '16px',
              display: 'flex',
              flexDirection: 'column',
              gap: '12px',
              borderTop: '1px solid var(--border-light)',
              paddingTop: '12px',
            }}
          >
            {navItems.map((item) => (
              <a
                key={item.href}
                href={item.href}
                style={{ color: 'var(--ink-secondary)', fontSize: '0.94rem', fontWeight: 500 }}
                onClick={() => setMobileMenuOpen(false)}
              >
                {item.label}
              </a>
            ))}
          </div>
        )}
      </header>

      <main id="top">
        {/* SECTION 1: HERO WITH 3D POSTER & ROBOT DOG */}
        <section className="hero-section">
          <div className="container hero-grid">
            <div className="hero-copy-card">
              <div className="hero-event-badge-row">
                <span className="event-chip blue">{EVENT_INFO.hardwareEdition}</span>
                <span className="event-chip gold">{EVENT_INFO.dateUpper}</span>
                <span className="event-chip magenta">{EVENT_INFO.prizePoolSummary}</span>
              </div>

              <h1 className="hero-title">
                SIMULA<span className="accent">THON</span>{' '}
                <span style={{ fontSize: '0.68em', letterSpacing: '-0.02em', fontWeight: 700 }}>
                  2027
                </span>
              </h1>

              <p className="hero-subtitle">{EVENT_INFO.motto}</p>

              <p className="hero-desc">{EVENT_INFO.description}</p>

              <div className="hero-meta-row">
                <div className="hero-meta-item">
                  <Calendar size={16} />
                  <span>{EVENT_INFO.dateUpper}</span>
                </div>
                <div className="hero-meta-item">
                  <MapPin size={16} />
                  <span>{EVENT_INFO.venue}</span>
                </div>
              </div>

              <div className="hero-prize-strip">
                <span className="hero-prize-total">🏆 {EVENT_INFO.prizePoolSummary}</span>
                <span className="hero-prize-split">{EVENT_INFO.prizeBreakdownLine}</span>
              </div>

              <div className="hero-cta-row">
                <button
                  type="button"
                  className="btn-primary"
                  onClick={() => setRegisterModalOpen(true)}
                >
                  <span>REGISTER NOW</span>
                  <ArrowUpRight size={16} />
                </button>
                <a href="#challenge" className="btn-secondary">
                  <span>Explore the rounds</span>
                  <ArrowRight size={16} />
                </a>
              </div>
            </div>

            <div style={{ perspective: '1000px' }}>
              <div
                ref={posterRef}
                className="poster-card"
                onMouseMove={handlePosterMove}
                onMouseLeave={() => setPosterTilt({ rx: 0, ry: 0 })}
                style={
                  posterTilt.rx !== 0 || posterTilt.ry !== 0
                    ? { transform: `rotateX(${posterTilt.rx}deg) rotateY(${posterTilt.ry}deg)` }
                    : undefined
                }
              >
                <div className="poster-image-wrap">
                  <img
                    src="/simulathon-poster.jpg"
                    alt="SIMULATHON THIRAN 2027 Official Event Poster"
                    className="poster-image"
                  />
                </div>
                <div className="cad-card-footer">
                  <div>
                    <div className="cad-card-footer-kicker">
                      DEPARTMENT OF MECHANICAL ENGINEERING · {EVENT_INFO.institution.toUpperCase()}
                    </div>
                    <div className="cad-card-footer-title">THIRAN · 2027</div>
                  </div>
                  <button
                    type="button"
                    className="cad-card-footer-btn"
                    style={{ background: 'transparent' }}
                    onClick={() => setRegisterModalOpen(true)}
                    aria-label="Open THIRAN official registration details"
                  >
                    <ArrowUpRight size={17} />
                  </button>
                </div>
              </div>
            </div>
          </div>
        </section>

        {/* SECTION 2: ABOUT SIMULATHON (3D F1 AERO CAR ORBITING) */}
        <section ref={overviewRef} id="overview" className="page-section">
          <div className="container">
            <div className="section-header-split content-surface">
              <div>
                <div className="section-eyebrow">ABOUT SIMULATHON</div>
                <h2 className="section-title">{EVENT_INFO.tagline}.</h2>
                <p className="about-closing-quote">{EVENT_INFO.aboutClosingLine}</p>
              </div>

              <div>
                <div className="about-prose-stack">
                  {EVENT_INFO.aboutParagraphs.map((para) => (
                    <p key={para} className="section-lead">
                      {para}
                    </p>
                  ))}
                </div>

                <div className="pillars-grid">
                  {OVERVIEW_STAGE_HIGHLIGHTS.map((stage, idx) => (
                    <article key={stage.code} className="pillar-card">
                      <span className="pillar-code-tag">{stage.code}</span>
                      <div className="pillar-icon">{pillarIcons[idx]}</div>
                      <h3>{stage.title}</h3>
                      <p>{stage.description}</p>
                      <span className="pillar-spec-pill">{stage.spec}</span>
                    </article>
                  ))}
                </div>
              </div>
            </div>
          </div>
        </section>

        {/* SECTION 3: COMPETITION STRUCTURE / 3 ROUNDS (3D FUTURISTIC SUPERBIKE ORBITING) */}
        <section ref={challengeRef} id="challenge" className="page-section navy">
          <div className="container">
            <div className="section-header-split">
              <div>
                <div className="section-eyebrow">COMPETITION STRUCTURE</div>
                <h2 className="section-title">Three rounds. One engineering challenge.</h2>
              </div>

              <p className="section-lead">
                Progress through three structured evaluation stages — starting from fundamental
                engineering assessment, moving to conceptual design, and culminating in on-campus
                simulation and hardware validation.
              </p>
            </div>

            <div className="rounds-grid">
              {COMPETITION_ROUNDS.map((round) => (
                <article key={round.number} className="round-card">
                  <div className="round-badge-row">
                    <span className="round-number-tag">{round.number}</span>
                    <span className="round-mode-pill">{round.mode}</span>
                  </div>

                  <h3 className="round-heading">{round.title}</h3>

                  {round.participation && (
                    <div className="round-participation">
                      <strong>Participation:</strong> {round.participation}
                    </div>
                  )}

                  {round.intro.map((text) => (
                    <p key={text} className="round-intro">
                      {text}
                    </p>
                  ))}

                  <div className="round-list-heading">{round.listHeading}</div>
                  <ul className="round-items-list">
                    {round.items.map((item) => (
                      <li key={item}>{item}</li>
                    ))}
                  </ul>

                  <div className="round-outcome">
                    <strong>{round.closingLabel}:</strong> {round.closingText}
                  </div>
                </article>
              ))}
            </div>
          </div>
        </section>

        {/* SECTION 4: TECHNICAL DOMAINS (3D CUTAWAY TURBOFAN ENGINE) */}
        <section ref={scheduleRef} id="schedule" className="page-section soft">
          <div className="container">
            <div className="content-surface">
              <div className="section-header-split">
                <div>
                  <div className="section-eyebrow">TECHNICAL DOMAINS</div>
                  <h2 className="section-title">Eight core domains</h2>
                </div>
                <p className="section-lead">
                  Explore engineering challenges across mechanical design, virtual prototyping,
                  structural analysis, thermal systems, CFD, manufacturing, automotive systems, and
                  robotics.
                </p>
              </div>

              <div className="domains-grid">
                {TECHNICAL_DOMAINS.map((domain) => (
                  <article key={domain.code} className="domain-card">
                    <div className="domain-code">{domain.code}</div>
                    <h3 className="domain-title">{domain.title}</h3>
                    <p className="domain-desc">{domain.description}</p>
                  </article>
                ))}
              </div>
            </div>
          </div>
        </section>

        {/* SECTION 5: RULES, EVALUATION CRITERIA & EVENT DETAILS (3D ROBOTIC ARM + GYROSCOPE) */}
        <section ref={participationRef} id="participation" className="page-section">
          <div className="container">
            <div className="content-surface participation-stack">
              <div className="participation-grid">
                <div>
                  <div className="section-eyebrow">RULES &amp; REGULATIONS</div>
                  <h2 className="section-title">Competition guidelines</h2>
                  <ol className="rules-ordered-list">
                    {RULES_LIST.map((rule) => (
                      <li key={rule}>{rule}</li>
                    ))}
                  </ol>
                </div>

                <div>
                  <div className="eval-card">
                    <div className="section-eyebrow">EVALUATION CRITERIA</div>
                    <h3 className="subpanel-title">Judging weightage</h3>
                    <p className="subpanel-lead">
                      Participants will be evaluated based on their engineering knowledge,
                      creativity, technical approach and ability to develop effective solutions.
                    </p>

                    <div className="eval-table">
                      <div className="eval-row eval-head">
                        <span>Evaluation Parameter</span>
                        <span>Weightage</span>
                      </div>
                      {EVALUATION_CRITERIA.map((row) => (
                        <div key={row.parameter} className="eval-row">
                          <span>{row.parameter}</span>
                          <strong>{row.weightage}</strong>
                        </div>
                      ))}
                      <div className="eval-row eval-total">
                        <strong>TOTAL</strong>
                        <strong>100%</strong>
                      </div>
                    </div>
                    <p className="eval-note">
                      *Evaluation weightages are proposed and subject to approval by the organising
                      committee.
                    </p>
                  </div>

                  <div className="event-details-panel">
                    <div className="section-eyebrow">EVENT DETAILS</div>
                    <h3 className="subpanel-title">Official summary</h3>
                    <div className="spec-table" style={{ marginTop: '12px' }}>
                      {EVENT_DETAILS_ROWS.map((row) => (
                        <div key={row.label} className="spec-row">
                          <div className="spec-label">{row.label}</div>
                          <div className="spec-value">{row.value}</div>
                        </div>
                      ))}
                    </div>
                  </div>
                </div>
              </div>
            </div>
          </div>
        </section>

        {/* SECTION 6: AWARDS & RECOGNITION (3D AEROPLANE 360° FLYBY) */}
        <section ref={prizesRef} id="prizes" className="page-section soft">
          <div className="container">
            <div className="content-surface">
              <div className="prizes-header">
                <div>
                  <div className="section-eyebrow">AWARDS &amp; RECOGNITION</div>
                  <h2 className="section-title">Compete. Innovate. Get recognised.</h2>
                  <p className="section-lead" style={{ marginTop: '12px' }}>
                    Demonstrate your engineering capabilities and compete for exciting cash prizes.
                  </p>
                </div>
                <Trophy size={28} color="#0a58ca" strokeWidth={1.8} />
              </div>

              <div className="prizes-grid">
                {PRIZES.map((prize) => (
                  <div key={prize.label} className="prize-cell">
                    <div className="prize-rank">
                      {prize.medal} {prize.label}
                    </div>
                    <div className="prize-amount">{prize.amount}</div>
                    <div className="prize-sublabel">{prize.sublabel}</div>
                  </div>
                ))}
              </div>

              <div className="prize-pool-banner">
                <div>
                  <div className="section-eyebrow">TOTAL PRIZE POOL</div>
                  <div className="prize-pool-big">{EVENT_INFO.prizePoolAmount}</div>
                </div>
                <div className="prize-pool-note">
                  Participation certificates for eligible participants.
                </div>
              </div>
            </div>
          </div>
        </section>

        {/* SECTION 7: WHY PARTICIPATE (3D 6-WHEEL MARS ROVER ORBITING) */}
        <section ref={sponsorsRef} id="sponsors" className="page-section">
          <div className="container">
            <div className="content-surface">
              <div className="section-header-split">
                <div>
                  <div className="section-eyebrow">WHY PARTICIPATE?</div>
                  <h2 className="section-title">Challenge yourself. Showcase your engineering.</h2>
                </div>

                <div className="why-grid">
                  {WHY_PARTICIPATE_ITEMS.map((item) => (
                    <div key={item} className="why-item">
                      <CheckCircle2 size={18} className="why-check-icon" />
                      <span>{item}</span>
                    </div>
                  ))}
                </div>
              </div>
            </div>
          </div>
        </section>

        {/* SECTION 8: FAQ (CLOSING ROBOT DOG) */}
        <section id="faq" className="page-section soft">
          <div className="container">
            <div className="faq-grid content-surface">
              <div>
                <div className="section-eyebrow">GOOD TO KNOW</div>
                <h2 className="section-title">
                  Frequently asked
                  <br />
                  questions
                </h2>
                <p className="section-lead" style={{ marginTop: '16px' }}>
                  Everything you need to know about Simulathon 2027 rounds, eligibility, team
                  formation, awards, and venue details.
                </p>
              </div>

              <div className="faq-list">
                {FAQS.map((item, idx) => {
                  const isOpen = openFaqIdx === idx;
                  return (
                    <div key={item.question} className="faq-item">
                      <button
                        type="button"
                        className="faq-trigger"
                        aria-expanded={isOpen}
                        onClick={() => setOpenFaqIdx(isOpen ? -1 : idx)}
                      >
                        <span className="faq-question">{item.question}</span>
                        <ChevronDown
                          size={18}
                          style={{
                            flexShrink: 0,
                            color: 'var(--ink-muted)',
                            transform: isOpen ? 'rotate(180deg)' : 'rotate(0deg)',
                            transition: 'transform 0.2s ease',
                          }}
                        />
                      </button>
                      {isOpen && (
                        <div className="faq-answer">
                          <p style={{ margin: 0 }}>{item.answer}</p>
                          {item.bullets && (
                            <ul className="faq-bullets">
                              {item.bullets.map((b) => (
                                <li key={b}>{b}</li>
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
          </div>
        </section>

        {/* SECTION 9: FINAL CALL TO ACTION & COORDINATORS */}
        <section id="contact" className="page-section">
          <div className="container">
            <div className="content-surface final-cta-surface">
              <div className="final-cta-block">
                <div className="section-eyebrow">FINAL CALL TO ACTION</div>
                <h2 className="section-title">Ready to engineer the extraordinary?</h2>
                <p className="section-lead" style={{ marginTop: '14px', maxWidth: '640px' }}>
                  Your engineering knowledge is your foundation. Your creativity is your advantage.
                  Your innovation is your identity.
                </p>
                <p className="section-lead" style={{ marginTop: '10px', maxWidth: '640px' }}>
                  Step into Simulathon 2027 and demonstrate what you can create when engineering
                  meets imagination.
                </p>

                <div className="final-cta-meta">
                  <span className="final-motto">
                    <Sparkles size={15} />
                    <span>{EVENT_INFO.motto}</span>
                  </span>
                  <span className="final-date-tag">
                    <Clock size={15} />
                    <span>{EVENT_INFO.dateUpper}</span>
                  </span>
                </div>

                <div style={{ marginTop: '24px' }}>
                  <button
                    type="button"
                    className="btn-primary"
                    onClick={() => setRegisterModalOpen(true)}
                  >
                    <span>REGISTER NOW</span>
                    <ArrowUpRight size={16} />
                  </button>
                </div>

                <p className="organised-by-line">
                  Organised by the {EVENT_INFO.department} · {EVENT_INFO.institution},{' '}
                  {EVENT_INFO.city}.
                </p>
              </div>

              <div className="team-contact-divider">
                <h3 className="team-sub">Event coordinators</h3>
                <div>
                  {COORDINATORS.map((coord) => (
                    <div key={coord.name} className="coordinator-row">
                      <div>
                        <div className="coordinator-role">{coord.role}</div>
                        <div className="coordinator-name">{coord.name}</div>
                      </div>

                      <div className="coordinator-actions">
                        <a href={`tel:${coord.tel}`} className="phone-link">
                          <Phone size={15} />
                          <span>{coord.phone}</span>
                        </a>
                        <button
                          type="button"
                          className="copy-btn"
                          onClick={() => handleCopyPhone(coord.phone)}
                        >
                          {copiedPhone === coord.phone ? (
                            <>
                              <Check size={13} color="#059669" />
                              <span>Copied</span>
                            </>
                          ) : (
                            <>
                              <Copy size={13} />
                              <span>Copy</span>
                            </>
                          )}
                        </button>
                      </div>
                    </div>
                  ))}
                </div>
              </div>
            </div>
          </div>
        </section>
      </main>

      {/* Footer */}
      <footer className="site-footer" style={{ position: 'relative', zIndex: 2 }}>
        <div className="container footer-inner">
          <div>
            <strong style={{ color: 'var(--ink-primary)' }}>
              {EVENT_INFO.titleYear} · {EVENT_INFO.hardwareEdition}
            </strong>{' '}
            — {EVENT_INFO.department}, {EVENT_INFO.venueFull}
          </div>
          <div>
            Official portal:{' '}
            <a
              href={EVENT_INFO.registrationUrl}
              target="_blank"
              rel="noreferrer"
              style={{ color: 'var(--brand-blue)', fontWeight: 600 }}
            >
              {EVENT_INFO.registrationDisplay}
            </a>
          </div>
        </div>
      </footer>

      {/* Registration Modal */}
      {registerModalOpen && (
        <div
          className="modal-backdrop"
          role="dialog"
          aria-modal="true"
          aria-labelledby="register-modal-title"
          onClick={() => setRegisterModalOpen(false)}
        >
          <div className="modal-card" onClick={(e) => e.stopPropagation()}>
            <div
              style={{
                display: 'flex',
                justifyContent: 'space-between',
                alignItems: 'flex-start',
                gap: '12px',
              }}
            >
              <div>
                <div className="section-eyebrow">EVENT REGISTRATION</div>
                <h2
                  id="register-modal-title"
                  style={{
                    fontFamily: 'var(--font-display)',
                    fontSize: '1.5rem',
                    margin: '6px 0 0',
                    color: 'var(--ink-primary)',
                  }}
                >
                  SIMULATHON 2027 · THIRAN
                </h2>
              </div>
              <button
                type="button"
                aria-label="Close modal"
                onClick={() => setRegisterModalOpen(false)}
                style={{
                  background: '#ffffff',
                  border: '1px solid var(--border-light)',
                  color: 'var(--ink-secondary)',
                  borderRadius: '8px',
                  padding: '6px',
                }}
              >
                <X size={18} />
              </button>
            </div>

            <div
              style={{
                marginTop: '18px',
                padding: '16px',
                borderRadius: '10px',
                background: 'var(--bg-soft)',
                border: '1px solid var(--border-light)',
                display: 'grid',
                gap: '10px',
                fontSize: '0.9rem',
              }}
            >
              <div style={{ display: 'flex', justifyContent: 'space-between', gap: '12px' }}>
                <span style={{ color: 'var(--ink-secondary)' }}>Edition</span>
                <strong>{EVENT_INFO.hardwareEdition}</strong>
              </div>
              <div style={{ display: 'flex', justifyContent: 'space-between', gap: '12px' }}>
                <span style={{ color: 'var(--ink-secondary)' }}>Event Date</span>
                <strong>{EVENT_INFO.dateFull}</strong>
              </div>
              <div style={{ display: 'flex', justifyContent: 'space-between', gap: '12px' }}>
                <span style={{ color: 'var(--ink-secondary)' }}>Reporting Time</span>
                <strong>{EVENT_INFO.timeWindow}</strong>
              </div>
              <div style={{ display: 'flex', justifyContent: 'space-between', gap: '12px' }}>
                <span style={{ color: 'var(--ink-secondary)' }}>Total Prize Pool</span>
                <strong style={{ color: 'var(--brand-blue)' }}>{EVENT_INFO.prizePoolAmount}</strong>
              </div>
              <div style={{ display: 'flex', justifyContent: 'space-between', gap: '12px' }}>
                <span style={{ color: 'var(--ink-secondary)' }}>Venue</span>
                <strong>{EVENT_INFO.venue}</strong>
              </div>
            </div>

            <p
              style={{
                margin: '16px 0 20px',
                color: 'var(--ink-secondary)',
                fontSize: '0.88rem',
                lineHeight: 1.6,
              }}
            >
              Registrations are managed on the official THIRAN portal at{' '}
              <strong style={{ color: 'var(--brand-blue)' }}>
                {EVENT_INFO.registrationDisplay}
              </strong>
              .
            </p>

            <div style={{ display: 'flex', gap: '10px', flexWrap: 'wrap' }}>
              <a
                href={EVENT_INFO.registrationUrl}
                target="_blank"
                rel="noreferrer"
                className="btn-primary"
                style={{ flex: 1 }}
              >
                <span>Open {EVENT_INFO.registrationDisplay}</span>
                <ArrowUpRight size={16} />
              </a>
              <button
                type="button"
                className="btn-secondary"
                onClick={() => setRegisterModalOpen(false)}
              >
                Close
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}

export default App;
