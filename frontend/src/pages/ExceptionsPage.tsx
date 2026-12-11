import { useEffect } from 'react';
import { useNavigate, useParams, useSearchParams } from 'react-router-dom';
import { useQueries, useQuery } from '@tanstack/react-query';
import { api, query } from '../api/client';
import type { Discrepancy, Page, Reconciliation } from '../api/types';
import { Empty, ErrorNotice, Loading, PageHeader, Pager, Panel, StatusChip } from '../components/ui';
import { dateTime, humanise } from '../lib/format';

/** Open invoice discrepancies, grouped by the invoice they belong to. */
export function ExceptionsPage() {
  const navigate = useNavigate();
  const [params, setParams] = useSearchParams();
  const status = params.get('status') ?? 'OPEN';
  const page = Number(params.get('page') ?? 0);
  const discrepancies = useQuery({
    queryKey: ['discrepancies', status, page],
    queryFn: () => api<Page<Discrepancy>>(`/reconciliation/exceptions${query({ status, page, size: 50 })}`),
  });
  const reconciliationIds = [...new Set((discrepancies.data?.content ?? []).map((d) => d.reconciliationId))];
  const reconciliations = useQueries({
    queries: reconciliationIds.map((id) => ({
      queryKey: ['reconciliation', id],
      queryFn: () => api<Reconciliation>(`/reconciliation/${id}`),
      staleTime: 60_000,
    })),
  });
  const invoiceFor = new Map(reconciliations.flatMap((q) => (q.data ? [[q.data.id, q.data.invoiceId] as const] : [])));

  return (
    <>
      <PageHeader title="Invoice discrepancies" subtitle="Differences found when matching invoices against orders and goods received. Open an invoice to approve or reject it." />
      <div className="tabs" role="tablist">
        {['OPEN', 'ACCEPTED', 'REJECTED'].map((s) => (
          <button key={s} role="tab" aria-selected={status === s} onClick={() => setParams({ status: s })}>
            {s === 'OPEN' ? 'Open' : s === 'ACCEPTED' ? 'Accepted' : 'Rejected'}
          </button>
        ))}
      </div>
      <Panel flush>
        {discrepancies.error && <div className="body"><ErrorNotice error={discrepancies.error} /></div>}
        {discrepancies.isPending ? <Loading /> : discrepancies.data && discrepancies.data.content.length === 0 ? (
          <Empty title={status === 'OPEN' ? 'No open discrepancies' : 'Nothing here'}>
            {status === 'OPEN' ? 'Every matched invoice agrees with its order and goods received.' : null}
          </Empty>
        ) : discrepancies.data && (
          <>
            <div className="table-wrap">
              <table className="grid">
                <thead><tr><th>Check</th><th>Where</th><th className="num">Expected</th><th className="num">Invoiced</th><th>Found</th><th>Status</th></tr></thead>
                <tbody>
                  {discrepancies.data.content.map((d) => {
                    const invoiceId = invoiceFor.get(d.reconciliationId);
                    return (
                      <tr key={d.id} className="clickable" onClick={() => invoiceId && navigate(`/invoices/${invoiceId}`)}>
                        <td><strong>{humanise(d.type)}</strong><div className="small muted">{d.message}</div></td>
                        <td>{d.lineReference ?? 'Invoice'}</td>
                        <td className="num">{d.expectedValue ?? '—'}</td>
                        <td className="num">{d.actualValue ?? '—'}</td>
                        <td className="nowrap">{dateTime(d.createdAt)}</td>
                        <td><StatusChip status={d.status} /></td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
            <Pager page={discrepancies.data.page} totalPages={discrepancies.data.totalPages} totalElements={discrepancies.data.totalElements}
              onChange={(next) => setParams({ status, page: String(next) })} />
          </>
        )}
      </Panel>
    </>
  );
}

/** /reconciliations/:id: links from notifications land here and continue to the invoice. */
export function ReconciliationRedirect() {
  const { id } = useParams<{ id: string }>();
  const navigate = useNavigate();
  const reconciliation = useQuery({ queryKey: ['reconciliation', id], queryFn: () => api<Reconciliation>(`/reconciliation/${id}`) });
  useEffect(() => {
    if (reconciliation.data) navigate(`/invoices/${reconciliation.data.invoiceId}`, { replace: true });
  }, [reconciliation.data, navigate]);
  return reconciliation.error ? <ErrorNotice error={reconciliation.error} /> : <Loading />;
}
