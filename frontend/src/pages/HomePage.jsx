import { lazy, Suspense, useEffect } from 'react';
import { useLocation } from 'react-router-dom';
import AboutSection from '../components/AboutSection';
import DomainsSection from '../components/DomainsSection';
import FaqSection from '../components/FaqSection';
import FinalCtaSection from '../components/FinalCtaSection';
import GuidelinesSection from '../components/GuidelinesSection';
import HeroSection from '../components/HeroSection';
import PrizesSection from '../components/PrizesSection';
import RoundsSection from '../components/RoundsSection';
import WhyParticipateSection from '../components/WhyParticipateSection';
import PublicLayout from '../layouts/PublicLayout';

const ScrollChoreographedStage = lazy(
  () => import('../components/models/ScrollChoreographedStage')
);

export default function HomePage() {
  const location = useLocation();

  useEffect(() => {
    if (!location.hash) return;
    const id = location.hash.replace('#', '');
    const target = document.getElementById(id);
    if (target) {
      target.scrollIntoView({ behavior: 'smooth', block: 'start' });
    }
  }, [location.hash]);

  return (
    <PublicLayout>
      <Suspense fallback={null}>
        <ScrollChoreographedStage />
      </Suspense>
      <HeroSection />
      <AboutSection />
      <RoundsSection />
      <DomainsSection />
      <GuidelinesSection />
      <PrizesSection />
      <WhyParticipateSection />
      <FaqSection />
      <FinalCtaSection />
    </PublicLayout>
  );
}
