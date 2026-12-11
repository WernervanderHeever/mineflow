import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError, api } from '../api/client';
import type { Invoice, Reconciliation } from '../api/types';
import { usePermissions } from '../auth/AuthContext';
import { ErrorNotice, Facts, Field, Loading, PageHeader, Panel, StatusChip } from '../components/ui';
import { date, dateTime, humanise, money, qty } from '../lib/format';
import { useOrgNames } from '../lib/useOrgNames';

const EXPLANATIONS: Record<string, string> = {
  QUANTITY_MISMATCH: 'More was invoiced than has been received and not yet invoiced.',
  PRICE_MISMATCH: 'The unit price differs from the purchase order beyond the allowed tolerance.',
  TAX_MISMATCH: 'The tax rate or tax amount does not agree with the order or the lines.',
  TOTAL_MISMATCH: 'The stated totals do not add up.',
  MISSING_GOODS_RECEIVED: 'Nothing has been received against this order yet.',
  DUPLICATE_INVOICE: 'Another invoice from this supplier has the same date and total.',
  ITEM_MISMATCH: 'A line could not be matched to the purchase order.',
  CURRENCY_MISMATCH: 'The invoice currency differs from the order currency.',
  SUPPLIER_MISMATCH: 'The invoice was issued by a different supplier from the order.',
  MISSING_PURCHASE_ORDER: 'The invoice does not reference a known order.',
};

export function InvoiceDetailPage() {
  const { id } = useParams<{ id: string }>();
  const p = usePermissions();
  const orgName = useOrgNames();
  const queryClient = useQueryClient();
  const [comment, setComment] = useState('');

  const invoice = useQuery({
    queryKey: ['invoice', id],
    queryFn: () => api<Invoice>(`/invoices/${id}`),
    // Matching runs in the background straight after submission: poll until it finishes.
    refetchInterval: (q) => (q.state.data && ['RECEIVED', 'VALIDATING'].includes(q.state.data.status) ? 2000 : false),
  });
  const reconciliation = useQuery({
    queryKey: ['reconciliation', 'invoice', id, invoice.data?.status],
    queryFn: () => api<Reconciliation>(`/invoices/${id}/reconciliation`),
    enabled: !!invoice.data && !['RECEIVED', 'VALIDATING'].includes(invoice.data.status),
    retry: false,
  });

  const refresh = () => {
    void queryClient.invalidateQueries({ queryKey: ['invoice', id] });
    void queryClient.invalidateQueries({ queryKey: ['reconciliation'] });
    void queryClient.invalidateQueries({ queryKey: ['invoices'] });
    void queryClient.invalidateQueries({ queryKey: ['dashboard'] });
  };
  const resolve = useMutation({
    mutationFn: (decision: 'APPROVE' | 'REJECT') =>
      api(`/reconciliation/${reconciliation.data!.id}/resolve`, { body: { decision, comment } }),
    onSuccess: () => { setComment(''); refresh(); },
  });
  const revalidate = useMutation({
    mutationFn: () => api(`/invoices/${id}/validate`, { method: 'POST' }),
    onSuccess: refresh,
  });

  if (invoice.isPending) return <Loading />;
  if (invoice.error) return <ErrorNotice error={invoice.error} />;
  const inv = invoice.data;
  const isCustomer = inv.tenantId === p.tenantId;
  const rec = reconciliation.data;
  const notYetMatched = reconciliation.error instanceof ApiError && reconciliation.error.status === 404;
  const canDecide = isCustomer && p.canFinance && rec && (rec.status === 'MATCHED' || rec.status === 'EXCEPTIONS');
  const openIssues = rec?.discrepancies.filter((d) => d.status === 'OPEN') ?? [];

  return (
    <div className="stack">
      <PageHeader back={{ to: '/invoices', label: 'Invoices' }}
        title={<>Invoice {inv.invoiceNumber} <StatusChip status={inv.status} /></>}
        subtitle={<>{isCustomer ? `From ${orgName(inv.supplierTenantId)}` : `To ${orgName(inv.tenantId)}`}, for <Link to={`/purchase-orders/${inv.purchaseOrderId}`}>this purchase order</Link></>}
        actions={isCustomer && p.canFinance && ['RECEIVED', 'MATCHED', 'DISCREPANCY'].includes(inv.status) ? (
          <button className="btn" disabled={revalidate.isPending} onClick={() => revalidate.mutate()}>Run matching again</button>
        ) : undefined} />
      <ErrorNotice error={revalidate.error} />

      {['RECEIVED', 'VALIDATING'].includes(inv.status) && (
        <div className="notice" aria-live="polite">Matching against the purchase order and goods received…</div>
      )}

      {rec && (
        <Panel title={rec.status === 'MATCHED' ? 'Matched against the order and goods received'
          : rec.status === 'EXCEPTIONS' ? `${openIssues.length} discrepanc${openIssues.length === 1 ? 'y' : 'ies'} found`
            : `Reconciliation ${humanise(rec.status.replace('RESOLVED_', '')).toLowerCase()}`}
          attention={!!canDecide} actions={<StatusChip status={rec.status} />} flush>
          {rec.discrepancies.length > 0 ? (
            <div className="table-wrap">
              <table className="grid">
                <thead><tr><th>Check</th><th>Where</th><th className="num">Expected</th><th className="num">Invoiced</th><th>Status</th></tr></thead>
                <tbody>
                  {rec.discrepancies.map((d) => (
                    <tr key={d.id}>
                      <td><strong>{humanise(d.type)}</strong><div className="small muted">{EXPLANATIONS[d.type] ?? d.message}</div></td>
                      <td className="nowrap">{d.lineReference ?? 'Invoice'}</td>
                      <td className="num">{d.expectedValue ?? '—'}</td>
                      <td className="num">{d.actualValue ?? '—'}</td>
                      <td><StatusChip status={d.status} /></td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          ) : (
            <div className="body small">Supplier, currency, items, prices, tax, quantities and totals all agree.</div>
          )}
          {rec.resolutionComment && <div className="body small" style={{ borderTop: '1px solid var(--line)' }}>Decision note ({dateTime(rec.resolvedAt)}): {rec.resolutionComment}</div>}
          {canDecide && (
            <div className="body" style={{ borderTop: '1px solid var(--line)' }}>
              <form className="form" onSubmit={(e) => e.preventDefault()}>
                <ErrorNotice error={resolve.error} />
                <Field label="Decision note" htmlFor="comment" hint="Required. Recorded in the audit history and shown to the supplier.">
                  <textarea id="comment" maxLength={1000} value={comment} onChange={(e) => setComment(e.target.value)} />
                </Field>
                <div className="actions">
                  <button type="button" className="btn primary" disabled={!comment.trim() || resolve.isPending} onClick={() => resolve.mutate('APPROVE')}>
                    Approve invoice
                  </button>
                  <button type="button" className="btn danger" disabled={!comment.trim() || resolve.isPending} onClick={() => resolve.mutate('REJECT')}>
                    Reject invoice
                  </button>
                </div>
              </form>
            </div>
          )}
        </Panel>
      )}
      {notYetMatched && !['RECEIVED', 'VALIDATING'].includes(inv.status) && (
        <div className="notice">This invoice has not been matched yet.</div>
      )}

      <Panel title="Details">
        <Facts items={[
          ['Invoice date', date(inv.invoiceDate)],
          ['Supplier', orgName(inv.supplierTenantId)],
          ['Customer', orgName(inv.tenantId)],
          ['Received', dateTime(inv.createdAt)],
          ['Exported to finance system', inv.exportedAt ? dateTime(inv.exportedAt) : undefined],
        ]} />
      </Panel>

      <Panel title="Lines" flush>
        <div className="table-wrap">
          <table className="grid">
            <thead><tr><th>#</th><th>Item</th><th className="num">Quantity</th><th className="num">Unit price</th><th className="num">Tax</th><th className="num">Line total</th></tr></thead>
            <tbody>
              {inv.items.map((item) => (
                <tr key={item.id}>
                  <td className="muted">{item.lineNumber}</td>
                  <td><strong>{item.itemCode}</strong><div className="small muted">{item.description}</div></td>
                  <td className="num">{qty(item.quantity)}</td>
                  <td className="num">{money(item.unitPrice, inv.currencyCode)}</td>
                  <td className="num">{qty(item.taxRate)}%</td>
                  <td className="num">{money(item.lineTotal, inv.currencyCode)}</td>
                </tr>
              ))}
            </tbody>
            <tfoot>
              <tr><td colSpan={5} className="num muted">Subtotal (stated)</td><td className="num">{money(inv.subtotal, inv.currencyCode)}</td></tr>
              <tr><td colSpan={5} className="num muted">Tax (stated)</td><td className="num">{money(inv.taxAmount, inv.currencyCode)}</td></tr>
              <tr><td colSpan={5} className="num">Total (stated)</td><td className="num">{money(inv.totalAmount, inv.currencyCode)}</td></tr>
            </tfoot>
          </table>
        </div>
      </Panel>
    </div>
  );
}
