import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import HealthCheckPage from '../pages/HealthCheckPage';
import HomePage from '../pages/HomePage';
import LoginPlaceholderPage from '../pages/LoginPlaceholderPage';
import RegisterPlaceholderPage from '../pages/RegisterPlaceholderPage';

export default function AppRouter() {
  return (
    <BrowserRouter>
      <Routes>
        <Route path="/" element={<HomePage />} />
        <Route path="/health-check" element={<HealthCheckPage />} />
        <Route path="/register" element={<RegisterPlaceholderPage />} />
        <Route path="/login" element={<LoginPlaceholderPage />} />
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </BrowserRouter>
  );
}
