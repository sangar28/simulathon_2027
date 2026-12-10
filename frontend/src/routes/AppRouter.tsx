import React, { Suspense } from 'react';
import { Navigate, Route, Routes } from 'react-router-dom';
import App from '../App';
import { AppPageLayout } from '../components/layout';
import { AppCard } from '../components/ui';
import { ParticipantLoginPage } from '../pages/auth/ParticipantLoginPage';
import { TeamRegistrationPage } from '../pages/auth/TeamRegistrationPage';
import { ParticipantLayout } from '../components/participant/ParticipantLayout';
import { AdminProtectedRoute } from './AdminProtectedRoute';
import { ProtectedRoute } from './ProtectedRoute';
import { SuperAdminRoute } from './SuperAdminRoute';

const ParticipantOverviewPage = React.lazy(
  () => import('../pages/participant/ParticipantOverviewPage')
);
const ParticipantTeamPage = React.lazy(
  () => import('../pages/participant/ParticipantTeamPage')
);
const ParticipantRoundsPage = React.lazy(
  () => import('../pages/participant/ParticipantRoundsPage')
);
const ParticipantQuizPage = React.lazy(
  () => import('../pages/participant/ParticipantQuizPage')
);
const ParticipantRound2Page = React.lazy(
  () => import('../pages/participant/ParticipantRound2Page')
);

const AdminLoginPage = React.lazy(() => import('../pages/admin/AdminLoginPage'));
const AdminLayout = React.lazy(() => import('../components/admin/AdminLayout'));
const AdminOverviewPage = React.lazy(() => import('../pages/admin/AdminOverviewPage'));
const AdminPhasesPage = React.lazy(() => import('../pages/admin/AdminPhasesPage'));
const AdminQuizzesPage = React.lazy(() => import('../pages/admin/AdminQuizzesPage'));
const AdminQuizDetailPage = React.lazy(() => import('../pages/admin/AdminQuizDetailPage'));
const AdminTeamsPage = React.lazy(() => import('../pages/admin/AdminTeamsPage'));
const AdminShortlistingPage = React.lazy(
  () => import('../pages/admin/AdminShortlistingPage')
);
const AdminRound2Page = React.lazy(() => import('../pages/admin/AdminRound2Page'));
const AdminAccountsPage = React.lazy(() => import('../pages/admin/AdminAccountsPage'));

const AdminRouteFallback: React.FC = () => (
  <AppPageLayout navbar={{ navItems: [{ label: 'Public Site', to: '/', end: true }] }}>
    <AppCard variant="surface" accent="blue" padding="lg">
      <div
        role="status"
        aria-live="polite"
        style={{
          display: 'inline-flex',
          alignItems: 'center',
          gap: '10px',
          color: 'var(--ink-secondary)',
          fontSize: '0.92rem',
        }}
      >
        <span className="ds-spinner" style={{ color: 'var(--brand-blue)' }} aria-hidden="true" />
        <span>Loading admin view...</span>
      </div>
    </AppCard>
  </AppPageLayout>
);

export const AppRouter: React.FC = () => {
  return (
    <Routes>
      <Route path="/" element={<App />} />
      <Route path="/register" element={<TeamRegistrationPage />} />
      <Route path="/login" element={<ParticipantLoginPage />} />
      <Route element={<ProtectedRoute />}>
        <Route path="/participant" element={<ParticipantLayout />}>
          <Route index element={<ParticipantOverviewPage />} />
          <Route path="team" element={<ParticipantTeamPage />} />
          <Route path="rounds" element={<ParticipantRoundsPage />} />
          <Route path="rounds/quiz/:quizId" element={<ParticipantQuizPage />} />
          <Route path="rounds/round-2" element={<ParticipantRound2Page />} />
          <Route path="*" element={<Navigate to="/participant" replace />} />
        </Route>
      </Route>
      <Route
        path="/admin/login"
        element={
          <Suspense fallback={<AdminRouteFallback />}>
            <AdminLoginPage />
          </Suspense>
        }
      />
      <Route element={<AdminProtectedRoute />}>
        <Route
          path="/admin"
          element={
            <Suspense fallback={<AdminRouteFallback />}>
              <AdminLayout />
            </Suspense>
          }
        >
          <Route index element={<AdminOverviewPage />} />
          <Route path="phases" element={<AdminPhasesPage />} />
          <Route path="quizzes" element={<AdminQuizzesPage />} />
          <Route path="quizzes/:quizId" element={<AdminQuizDetailPage />} />
          <Route path="teams" element={<AdminTeamsPage />} />
          <Route path="shortlisting" element={<AdminShortlistingPage />} />
          <Route path="round-2" element={<AdminRound2Page />} />
          <Route element={<SuperAdminRoute />}>
            <Route path="admins" element={<AdminAccountsPage />} />
          </Route>
          <Route path="*" element={<Navigate to="/admin" replace />} />
        </Route>
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
};
