import React from 'react';
import { PortalPlaceholderPage } from '../auth/PortalPlaceholderPage';

export const AdminReservedPage: React.FC = () => (
  <PortalPlaceholderPage
    eyebrow="ADMIN CONSOLE"
    title="Competition Administration"
    subtitle="Reserved route for authenticated admins to manage administrators, teams, participants, quizzes, phases, submissions, announcements, and analytics."
    badgeText="ADMIN ROUTE RESERVED"
    badgeTone="magenta"
    routePath="/admin/*"
  />
);
