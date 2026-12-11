import { useState, type FormEvent } from 'react';
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom';
import { ApiError } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { ErrorNotice, Field } from '../components/ui';
import { AuthLayout } from './AuthLayout';

export function LoginPage() {
  const { status, signIn } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [tenantId, setTenantId] = useState('');
  const [needsOrganisation, setNeedsOrganisation] = useState(false);
  const [error, setError] = useState<unknown>(null);
  const [busy, setBusy] = useState(false);

  if (status === 'signed-in') return <Navigate to="/" replace />;

  async function submit(event: FormEvent) {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      await signIn(email, password, tenantId || undefined);
      const from = (location.state as { from?: string } | null)?.from;
      navigate(from && from !== '/login' ? from : '/', { replace: true });
    } catch (e) {
      if (e instanceof ApiError && e.code === 'organisation-selection-required') setNeedsOrganisation(true);
      setError(e);
    } finally {
      setBusy(false);
    }
  }

  return (
    <AuthLayout>
      <div>
        <h1>Sign in</h1>
        <p className="muted" style={{ marginTop: '0.4rem' }}>Use the work email your organisation registered.</p>
      </div>
      <form className="form" onSubmit={submit} noValidate>
        <ErrorNotice error={error} />
        <Field label="Email" htmlFor="email">
          <input id="email" type="email" autoComplete="username" required value={email}
            onChange={(e) => setEmail(e.target.value)} />
        </Field>
        <Field label="Password" htmlFor="password">
          <input id="password" type="password" autoComplete="current-password" required value={password}
            onChange={(e) => setPassword(e.target.value)} />
        </Field>
        {needsOrganisation && (
          <Field label="Organisation ID" htmlFor="tenantId" hint="Your account belongs to more than one organisation. Paste the ID of the one to open.">
            <input id="tenantId" type="text" value={tenantId} onChange={(e) => setTenantId(e.target.value.trim())} />
          </Field>
        )}
        <button className="btn primary" type="submit" disabled={busy || !email || !password}>
          {busy ? 'Signing in…' : 'Sign in'}
        </button>
      </form>
      <p className="small muted">
        New to MineFlow? <Link to="/register">Register your organisation</Link>
      </p>
    </AuthLayout>
  );
}
