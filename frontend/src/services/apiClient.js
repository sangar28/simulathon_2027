import axios from 'axios';

const API_BASE_URL =
  import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080';

const apiClient = axios.create({
  baseURL: API_BASE_URL.replace(/\/+$/, ""),
  timeout: 30000,
  headers: {
    "Content-Type": "application/json",
  },
});

export default apiClient;
