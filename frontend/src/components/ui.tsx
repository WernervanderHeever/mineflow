import type { ReactNode } from 'react';
import { Link } from 'react-router-dom';
import { ApiError } from '../api/client';
import { humanise } from '../lib/format';

export function PageHeader({ title, subtitle, back, actions }: {
  title: ReactNode;
  subtitle?: ReactNode;
  back?: { to: string; label: string };
  actions?: ReactNode;
}) {
  return (
    <div className="page-header">
      <div>
        {back && <Link className="back" to={back.to}>{back.label}</Link>}
        <h1>{title}</h1>
        {subtitle && <p className="subtitle">{subtitle}</p>}
      </div>
      {actions && <div className="actions">{actions}</div>}
    </div>
  );
}

export function Panel({ title, actions, children, attention, flush }: {
  title?: ReactNode;
  actions?: ReactNode;
  children: ReactNode;
  attention?: boolean;
  flush?: boolean;
}) {
  return (
    <section className={`panel${attention ? ' attention' : ''}`}>
      {(title || actions) && (
        <header>
          {title && <h2>{title}</h2>}
          {actions && <div className="actions">{actions}</div>}
        </header>
      )}
      {flush ? children : <div className="body">{children}</div>}
    </section>
  );
}

type Tone = 'done' | 'waiting' | 'problem' | 'neutral';

const TONES: Record<string, Tone> = {
  // organisations and relationships
  ACTIVE: 'done', PENDING: 'waiting', SUSPENDED: 'problem', TERMINATED: 'problem',
  // purchase orders
  DRAFT: 'neutral', SUBMITTED: 'waiting', ACKNOWLEDGED: 'done', PARTIALLY_CONFIRMED: 'waiting',
  REJECTED: 'problem', PARTIALLY_RECEIVED: 'waiting', FULLY_RECEIVED: 'done', CLOSED: 'neutral', CANCELLED: 'problem',
  // deliveries
  PLANNED: 'neutral', DISPATCHED: 'waiting', IN_TRANSIT: 'waiting', DELIVERED: 'done', PARTIALLY_DELIVERED: 'waiting',
  FAILED: 'problem',
  // invoices and reconciliation
  RECEIVED: 'neutral', VALIDATING: 'neutral', MATCHED: 'done', DISCREPANCY: 'problem', APPROVED: 'done',
  EXPORTED: 'neutral', EXCEPTIONS: 'problem', RESOLVED_APPROVED: 'done', RESOLVED_REJECTED: 'problem',
  SUPERSEDED: 'neutral', OPEN: 'problem', ACCEPTED: 'done',
  // integrations
  ERROR: 'problem', DISABLED: 'neutral', SUCCEEDED: 'done', PARTIAL: 'waiting', RUNNING: 'neutral', CONFIRMED: 'done',
};

/** Friendlier wording where the raw status would read oddly. */
const LABELS: Record<string, string> = {
  ACKNOWLEDGED: 'Confirmed',
  SUBMITTED: 'Awaiting confirmation',
  RESOLVED_APPROVED: 'Approved',
  RESOLVED_REJECTED: 'Rejected',
  EXCEPTIONS: 'Discrepancies',
};

export function StatusChip({ status, label }: { status: string; label?: string }) {
  const tone = TONES[status] ?? 'neutral';
  return <span className={`chip ${tone === 'neutral' ? '' : tone}`}>{label ?? LABELS[status] ?? humanise(status)}</span>;
}

export function ErrorNotice({ error }: { error: unknown }) {
  if (!error) return null;
  const apiError = error instanceof ApiError ? error : null;
  const message = apiError?.message ?? (error instanceof Error ? error.message : 'Something went wrong.');
  return (
    <div className="notice error" role="alert">
      {message}
      {apiError && apiError.fieldErrors.length > 0 && (
        <ul>
          {apiError.fieldErrors.map((fieldError) => (
            <li key={fieldError.field}>{humanise(fieldError.field.replace(/\./g, ' '))}: {fieldError.message}</li>
          ))}
        </ul>
      )}
      {apiError?.correlationId && apiError.status >= 500 && (
        <span className="ref">Reference for support: {apiError.correlationId}</span>
      )}
    </div>
  );
}

export function Empty({ title, children, action }: { title: string; children?: ReactNode; action?: ReactNode }) {
  return (
    <div className="empty">
      <strong>{title}</strong>
      {children}
      {action && <div>{action}</div>}
    </div>
  );
}

export function Loading({ label = 'Loading…' }: { label?: string }) {
  return <div className="loading" aria-live="polite">{label}</div>;
}

export function Field({ label, htmlFor, hint, error, children }: {
  label: string;
  htmlFor?: string;
  hint?: ReactNode;
  error?: string;
  children: ReactNode;
}) {
  return (
    <div className="field">
      <label htmlFor={htmlFor}>{label}</label>
      {children}
      {hint && !error && <span className="hint">{hint}</span>}
      {error && <span className="error-text">{error}</span>}
    </div>
  );
}

export function Pager({ page, totalPages, totalElements, onChange }: {
  page: number;
  totalPages: number;
  totalElements: number;
  onChange: (page: number) => void;
}) {
  if (totalPages <= 1) return null;
  return (
    <div className="pager">
      <span className="muted">Page {page + 1} of {totalPages} ({totalElements} records)</span>
      <div className="actions">
        <button className="btn small" disabled={page === 0} onClick={() => onChange(page - 1)}>Previous</button>
        <button className="btn small" disabled={page + 1 >= totalPages} onClick={() => onChange(page + 1)}>Next</button>
      </div>
    </div>
  );
}

export function Facts({ items }: { items: [string, ReactNode][] }) {
  return (
    <dl className="facts">
      {items.map(([term, value]) => (
        <div key={term}>
          <dt>{term}</dt>
          <dd>{value ?? '—'}</dd>
        </div>
      ))}
    </dl>
  );
}
