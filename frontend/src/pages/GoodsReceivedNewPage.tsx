import { useEffect, useMemo, useState, type FormEvent } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api, newIdempotencyKey } from '../api/client';
import type { Delivery, Page, PurchaseOrder } from '../api/types';
import { ErrorNotice, Field, Loading, PageHeader, Panel } from '../components/ui';
import { date, qty, today } from '../lib/format';

interface LineInput { received: string; rejected: string; reason: string }

export function GoodsReceivedNewPage() {
  const [params] = useSearchParams();
  const poId = params.get('po') ?? '';
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const [idempotencyKey] = useState(newIdempotencyKey);
  const po = useQuery({ queryKey: ['purchase-order', poId], queryFn: () => api<PurchaseOrder>(`/purchase-orders/${poId}`), enabled: !!poId });
  const deliveries = useQuery({ queryKey: ['deliveries', 'po', poId], queryFn: () => api<Page<Delivery>>(`/deliveries?purchaseOrderId=${poId}&size=100`), enabled: !!poId });
  const [deliveryId, setDeliveryId] = useState(params.get('delivery') ?? '');
  const [reference, setReference] = useState(() => `GRN-${today().replace(/-/g, '')}-${Math.random().toString(36).slice(2, 6).toUpperCase()}`);
  const [notes, setNotes] = useState('');
  const [lines, setLines] = useState<Record<string, LineInput>>({});

  const receivable = (deliveries.data?.content ?? []).filter((d) => d.status !== 'CANCELLED' && d.status !== 'FAILED');
  const delivery = receivable.find((d) => d.id === deliveryId);
  const onDelivery = useMemo(() => new Map((delivery?.items ?? []).map((i) => [i.purchaseOrderItemId, i.quantity])), [delivery]);

  // Pre-fill: everything on the selected delivery (capped at what is outstanding), or all outstanding quantities.
  useEffect(() => {
    if (!po.data) return;
    setLines(Object.fromEntries(po.data.items.map((line) => {
      const expected = delivery ? Math.min(onDelivery.get(line.id) ?? 0, line.quantityOutstanding) : line.quantityOutstanding;
      return [line.id, { received: String(expected), rejected: '0', reason: '' }];
    })));
    // Re-fill only when the order or the chosen delivery changes, not on background refetches.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [po.data?.id, deliveryId, deliveries.isSuccess]);

  const record = useMutation({
    mutationFn: () => api('/goods-received', {
      idempotencyKey,
      body: {
        purchaseOrderId: poId,
        deliveryId: deliveryId || undefined,
        receiptReference: reference.trim(),
        notes: notes || undefined,
        items: Object.entries(lines)
          .filter(([, l]) => Number(l.received) > 0 || Number(l.rejected) > 0)
          .map(([purchaseOrderItemId, l]) => ({
            purchaseOrderItemId,
            quantityReceived: Number(l.received) || 0,
            quantityRejected: Number(l.rejected) || 0,
            rejectionReason: Number(l.rejected) > 0 ? l.reason : undefined,
          })),
      },
    }),
    onSuccess: () => {
      void queryClient.invalidateQueries();
      navigate(`/purchase-orders/${poId}`);
    },
  });

  if (!poId) return <ErrorNotice error={new Error('Open a purchase order and choose "Record goods received".')} />;
  if (po.isPending || deliveries.isPending) return <Loading />;
  if (po.error) return <ErrorNotice error={po.error} />;
  const order = po.data;

  const entries = Object.values(lines);
  const anything = entries.some((l) => Number(l.received) > 0 || Number(l.rejected) > 0);
  const missingReason = entries.some((l) => Number(l.rejected) > 0 && !l.reason.trim());
  const set = (lineId: string, field: keyof LineInput, value: string) =>
    setLines((current) => ({ ...current, [lineId]: { ...current[lineId], [field]: value } }));

  function submit(event: FormEvent) {
    event.preventDefault();
    record.mutate();
  }

  return (
    <>
      <PageHeader title="Record goods received" back={{ to: `/purchase-orders/${order.id}`, label: order.orderNumber }}
        subtitle="Count what arrived. Record damaged or wrong items as rejected; the supplier can replace them." />
      <form className="stack" onSubmit={submit}>
        <ErrorNotice error={record.error} />
        <Panel title="Receipt">
          <div className="form-row">
            <Field label="Delivery" htmlFor="delivery" hint={receivable.length === 0 ? 'No deliveries scheduled. You can still receive against the order.' : undefined}>
              <select id="delivery" value={deliveryId} onChange={(e) => setDeliveryId(e.target.value)}>
                <option value="">Not linked to a delivery</option>
                {receivable.map((d) => <option key={d.id} value={d.id}>{d.deliveryReference} (expected {date(d.expectedDate)})</option>)}
              </select>
            </Field>
            <Field label="Receipt reference" htmlFor="reference" hint="Your GRN number">
              <input id="reference" type="text" required maxLength={100} value={reference} onChange={(e) => setReference(e.target.value)} />
            </Field>
            <Field label="Notes" htmlFor="notes" hint="Optional">
              <input id="notes" type="text" maxLength={1000} value={notes} onChange={(e) => setNotes(e.target.value)} />
            </Field>
          </div>
        </Panel>
        <Panel title="Counted quantities" flush>
          <div className="table-wrap">
            <table className="grid lines-table">
              <thead>
                <tr><th>Item</th><th className="num">Outstanding</th>{delivery && <th className="num">On delivery</th>}<th style={{ width: 110 }}>Accepted</th><th style={{ width: 110 }}>Rejected</th><th>Reason for rejection</th></tr>
              </thead>
              <tbody>
                {order.items.map((line) => {
                  const input = lines[line.id] ?? { received: '0', rejected: '0', reason: '' };
                  const needsReason = Number(input.rejected) > 0;
                  return (
                    <tr key={line.id}>
                      <td><strong>{line.itemCode}</strong><div className="small muted">{line.description}</div></td>
                      <td className="num">{qty(line.quantityOutstanding)} {line.unitOfMeasure}</td>
                      {delivery && <td className="num">{qty(onDelivery.get(line.id) ?? 0)}</td>}
                      <td><input type="number" min="0" max={line.quantityOutstanding} step="any" aria-label={`Accepted quantity for ${line.itemCode}`}
                        value={input.received} onChange={(e) => set(line.id, 'received', e.target.value)} /></td>
                      <td><input type="number" min="0" step="any" aria-label={`Rejected quantity for ${line.itemCode}`}
                        value={input.rejected} onChange={(e) => set(line.id, 'rejected', e.target.value)} /></td>
                      <td><input type="text" maxLength={500} aria-label={`Rejection reason for ${line.itemCode}`} disabled={!needsReason}
                        aria-invalid={needsReason && !input.reason.trim()} placeholder={needsReason ? 'Required' : ''}
                        value={input.reason} onChange={(e) => set(line.id, 'reason', e.target.value)} /></td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        </Panel>
        <div className="actions">
          <button type="submit" className="btn primary" disabled={!anything || missingReason || !reference.trim() || record.isPending}>
            {record.isPending ? 'Recording…' : 'Record goods received'}
          </button>
          {missingReason && <span className="small" style={{ color: 'var(--signal)' }}>Give a reason for each rejected quantity.</span>}
        </div>
      </form>
    </>
  );
}
