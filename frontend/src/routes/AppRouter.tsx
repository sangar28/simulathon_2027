import React from 'react';
import { Navigate, Route, Routes } from 'react-router-dom';
import App from '../App';
import { AdminReservedPage } from '../pages/admin/AdminReservedPage';
import { ParticipantLoginPage } from '../pages/auth/ParticipantLoginPage';
import { TeamRegistrationPage } from '../pages/auth/TeamRegistrationPage';
import { ParticipantReservedPage } from '../pages/participant/ParticipantReservedPage';
import { ProtectedRoute } from './ProtectedRoute';

export const AppRouter: React.FC = () => {
  return (
    <Routes>
      <Route path="/" element={<App />} />
      <Route path="/register" element={<TeamRegistrationPage />} />
      <Route path="/login" element={<ParticipantLoginPage />} />
      <Route element={<ProtectedRoute />}>
        <Route path="/participant/*" element={<ParticipantReservedPage />} />
      </Route>
      <Route path="/admin/*" element={<AdminReservedPage />} />
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
};
