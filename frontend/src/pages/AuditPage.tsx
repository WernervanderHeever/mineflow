import { Fragment, useState, type FormEvent } from 'react';
import { useSearchParams } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { api, query } from '../api/client';
import type { AuditEvent, Page } from '../api/types';
import { usePermissions } from '../auth/AuthContext';
import { Empty, ErrorNotice, Field, Loading, PageHeader, Pager, Panel } from '../components/ui';
import { dateTime, humanise } from '../lib/format';

const ENTITY_TYPES = ['PurchaseOrder', 'Delivery', 'GoodsReceived', 'Invoice', 'Reconciliation', 'SupplierRelationship',
  'Integration', 'Tenant', 'User', 'Membership'];

/** "PurchaseOrderSubmitted" or "STATUS_CHANGED" -> readable text */
function actionLabel(action: string): string {
  return action.includes('_') || action === action.toUpperCase()
    ? humanise(action)
    : humanise(action.replace(/([a-z])([A-Z])/g, '$1_$2'));
}

export function AuditPage() {
  const p = usePermissions();
  const [params, setParams] = useSearchParams();
  const [draft, setDraft] = useState({ entityType: params.get('entityType') ?? '', entityId: params.get('entityId') ?? '' });
  const [expanded, setExpanded] = useState<string | null>(null);
  const page = Number(params.get('page') ?? 0);
  const filters = { entityType: params.get('entityType') ?? '', entityId: params.get('entityId') ?? '' };
  const events = useQuery({
    queryKey: ['audit', filters, page],
    queryFn: () => api<Page<AuditEvent>>(`/audit-events${query({ ...filters, page, size: 50 })}`),
  });

  function submit(event: FormEvent) {
    event.preventDefault();
    setParams(Object.fromEntries(Object.entries(draft).filter(([, v]) => v)));
  }

  return (
    <>
      <PageHeader title="Audit history" subtitle="Every business change is recorded permanently, with who made it and when. Records cannot be edited or deleted." />
      <Panel>
        <form className="form-row" style={{ alignItems: 'end' }} onSubmit={submit}>
          <Field label="Record type" htmlFor="entityType">
            <select id="entityType" value={draft.entityType} onChange={(e) => setDraft({ ...draft, entityType: e.target.value })}>
              <option value="">All</option>
              {ENTITY_TYPES.map((t) => <option key={t} value={t}>{actionLabel(t)}</option>)}
            </select>
          </Field>
          <Field label="Record ID" htmlFor="entityId">
            <input id="entityId" type="search" value={draft.entityId} onChange={(e) => setDraft({ ...draft, entityId: e.target.value.trim() })} />
          </Field>
          <div><button className="btn" type="submit">Filter</button></div>
        </form>
      </Panel>
      <div style={{ height: '1.25rem' }} />
      <Panel flush>
        {events.error && <div className="body"><ErrorNotice error={events.error} /></div>}
        {events.isPending ? <Loading /> : events.data && events.data.content.length === 0 ? <Empty title="No matching events" /> : events.data && (
          <>
            <div className="table-wrap">
              <table className="grid">
                <thead><tr><th>When</th><th>Record</th><th>Change</th><th>By</th><th /></tr></thead>
                <tbody>
                  {events.data.content.map((e) => (
                    <Fragment key={e.id}>
                      <tr>
                        <td className="nowrap">{dateTime(e.createdAt)}</td>
                        <td>{actionLabel(e.entityType)}<div className="mono-id">{e.entityId}</div></td>
                        <td>{actionLabel(e.action)}</td>
                        <td>{!e.actorUserId ? 'MineFlow (automatic)' : e.actorTenantId === p.tenantId ? 'Your organisation' : 'Trading partner'}</td>
                        <td className="num">
                          {(e.oldValues || e.newValues) && (
                            <button className="btn small quiet" aria-expanded={expanded === e.id} onClick={() => setExpanded(expanded === e.id ? null : e.id)}>
                              {expanded === e.id ? 'Hide' : 'Details'}
                            </button>
                          )}
                        </td>
                      </tr>
                      {expanded === e.id && (
                        <tr>
                          <td colSpan={5}>
                            <div className="form-row">
                              {e.oldValues && <div><div className="small muted">Before</div><pre className="json">{JSON.stringify(e.oldValues, null, 2)}</pre></div>}
                              {e.newValues && <div><div className="small muted">After</div><pre className="json">{JSON.stringify(e.newValues, null, 2)}</pre></div>}
                            </div>
                            {e.correlationId && <div className="mono-id" style={{ marginTop: '0.4rem' }}>Correlation ID {e.correlationId}</div>}
                          </td>
                        </tr>
                      )}
                    </Fragment>
                  ))}
                </tbody>
              </table>
            </div>
            <Pager page={events.data.page} totalPages={events.data.totalPages} totalElements={events.data.totalElements}
              onChange={(next) => setParams({ ...Object.fromEntries(Object.entries(filters).filter(([, v]) => v)), page: String(next) })} />
          </>
        )}
      </Panel>
    </>
  );
}
