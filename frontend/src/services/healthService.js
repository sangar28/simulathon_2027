import apiClient from './apiClient';

export async function fetchBackendHealth() {
  const response = await apiClient.get('/api/v1/public/health');
  return response.data;
}
