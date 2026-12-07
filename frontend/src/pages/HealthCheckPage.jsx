import { useState } from 'react';
import { Link } from 'react-router-dom';
import PublicLayout from '../layouts/PublicLayout';
import { fetchBackendHealth } from '../services/healthService';

export default function HealthCheckPage() {
  const [loading, setLoading] = useState(false);
  const [healthData, setHealthData] = useState(null);
  const [errorMessage, setErrorMessage] = useState(null);

  const handleCheckConnection = async () => {
    setLoading(true);
    setErrorMessage(null);
    setHealthData(null);

    try {
      const data = await fetchBackendHealth();
      setHealthData(data);
    } catch (err) {
      const degradedPayload = err?.response?.data;
      if (degradedPayload && degradedPayload.status) {
        setHealthData(degradedPayload);
        setErrorMessage(
          `Backend responded with HTTP ${err.response.status}: ${
            degradedPayload.database?.message || 'Database connectivity check failed'
          }`
        );
      } else {
        setErrorMessage(
          err?.message || 'Unable to reach backend health endpoint.'
        );
      }
    } finally {
      setLoading(false);
    }
  };

  return (
    <PublicLayout>
      <section className="py-12 sm:py-20">
        <div className="max-w-2xl mx-auto px-4 sm:px-6">
          <div className="section-card rounded-3xl overflow-hidden">
            <div className="h-1.5 w-full bg-gradient-to-r from-[#0066cc] via-purple-600 to-pink-600" />
            <div className="p-6 sm:p-10 space-y-6">
              <div className="space-y-2">
                <p className="font-mono-code text-xs font-bold uppercase tracking-widest text-[#0066cc]">
                  TEMPORARY DIAGNOSTIC ROUTE
                </p>
                <h1 className="font-display font-bold text-2xl sm:text-3xl text-slate-950">
                  Backend Connectivity Check
                </h1>
                <p className="text-sm text-slate-600">
                  Verifies connectivity to{' '}
                  <code className="font-mono-code text-xs px-1.5 py-0.5 rounded bg-slate-100 text-slate-800">
                    GET /api/v1/public/health
                  </code>
                  .
                </p>
              </div>

              <div className="flex flex-wrap items-center gap-3">
                <button
                  type="button"
                  onClick={handleCheckConnection}
                  disabled={loading}
                  className="inline-flex items-center gap-2 px-5 py-2.5 rounded-xl bg-[#0066cc] hover:bg-[#0052a3] disabled:opacity-60 disabled:cursor-not-allowed text-white text-sm font-semibold shadow-sm transition-colors"
                >
                  {loading ? 'Checking Backend...' : 'Check Backend Connection'}
                </button>
                <Link
                  to="/"
                  className="inline-flex items-center gap-1.5 px-4 py-2.5 rounded-xl border border-slate-200 bg-white hover:bg-slate-50 text-slate-700 text-sm font-medium transition-colors"
                >
                  <span aria-hidden="true">←</span>
                  <span>Back to Home</span>
                </Link>
              </div>

              {/* Loading State */}
              {loading && (
                <div
                  role="status"
                  className="rounded-2xl border border-blue-200 bg-blue-50/80 px-4 py-3 text-sm text-blue-800 font-medium"
                >
                  Contacting backend server...
                </div>
              )}

              {/* Error State */}
              {!loading && errorMessage && (
                <div
                  role="alert"
                  className="rounded-2xl border border-rose-200 bg-rose-50/90 px-4 py-3.5 text-sm text-rose-800 space-y-1"
                >
                  <p className="font-semibold">Connection check reported an error</p>
                  <p>{errorMessage}</p>
                </div>
              )}

              {/* Success / Health Payload State */}
              {!loading && healthData && (
                <div className="rounded-2xl border border-slate-200/90 bg-white/90 p-5 space-y-3">
                  <div className="flex items-center justify-between gap-2 pb-2 border-b border-slate-100">
                    <span className="text-xs font-mono-code font-bold uppercase tracking-wider text-slate-500">
                      Health Response
                    </span>
                    <span
                      className={`font-mono-code text-xs font-bold px-2.5 py-0.5 rounded-full ${
                        healthData.status === 'UP'
                          ? 'bg-emerald-50 text-emerald-700 border border-emerald-200'
                          : 'bg-amber-50 text-amber-800 border border-amber-200'
                      }`}
                    >
                      {healthData.status}
                    </span>
                  </div>

                  <dl className="divide-y divide-slate-100 text-sm">
                    <div className="py-2 flex items-center justify-between gap-4">
                      <dt className="text-slate-500 font-medium">Backend status</dt>
                      <dd className="font-semibold text-slate-900">
                        {healthData.status ?? 'N/A'}
                      </dd>
                    </div>
                    <div className="py-2 flex items-center justify-between gap-4">
                      <dt className="text-slate-500 font-medium">Service name</dt>
                      <dd className="font-semibold text-slate-900">
                        {healthData.service ?? 'N/A'}
                      </dd>
                    </div>
                    <div className="py-2 flex items-center justify-between gap-4">
                      <dt className="text-slate-500 font-medium">Active profile</dt>
                      <dd className="font-semibold text-slate-900">
                        {healthData.profile ?? 'N/A'}
                      </dd>
                    </div>
                    <div className="py-2 flex items-center justify-between gap-4">
                      <dt className="text-slate-500 font-medium">Database status</dt>
                      <dd className="font-semibold text-slate-900">
                        {healthData.database?.status ?? 'N/A'}
                      </dd>
                    </div>
                    <div className="py-2 flex items-center justify-between gap-4">
                      <dt className="text-slate-500 font-medium">Database name</dt>
                      <dd className="font-semibold text-slate-900">
                        {healthData.database?.database ?? 'N/A'}
                      </dd>
                    </div>
                    <div className="py-2 flex items-center justify-between gap-4">
                      <dt className="text-slate-500 font-medium">Server timestamp</dt>
                      <dd className="font-mono-code text-xs font-semibold text-slate-900">
                        {healthData.timestamp ?? 'N/A'}
                      </dd>
                    </div>
                  </dl>
                </div>
              )}
            </div>
          </div>
        </div>
      </section>
    </PublicLayout>
  );
}
