import { useEffect, useState, type FormEvent } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api, newIdempotencyKey } from '../api/client';
import type { Delivery, Page, PurchaseOrder } from '../api/types';
import { ErrorNotice, Field, Loading, PageHeader, Panel } from '../components/ui';
import { qty } from '../lib/format';

export function DeliveryNewPage() {
  const [params] = useSearchParams();
  const poId = params.get('po') ?? '';
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const [idempotencyKey] = useState(newIdempotencyKey);
  const po = useQuery({ queryKey: ['purchase-order', poId], queryFn: () => api<PurchaseOrder>(`/purchase-orders/${poId}`), enabled: !!poId });
  const existing = useQuery({ queryKey: ['deliveries', 'po', poId], queryFn: () => api<Page<Delivery>>(`/deliveries?purchaseOrderId=${poId}&size=100`), enabled: !!poId });
  const [quantities, setQuantities] = useState<Record<string, string>>({});
  const [details, setDetails] = useState({ expectedDate: '', carrier: '', notes: '' });

  // Shippable = ordered + rejected (replacements) - already shipped on live deliveries.
  const shipped = new Map<string, number>();
  for (const delivery of existing.data?.content ?? []) {
    if (delivery.status === 'CANCELLED' || delivery.status === 'FAILED') continue;
    for (const item of delivery.items) shipped.set(item.purchaseOrderItemId, (shipped.get(item.purchaseOrderItemId) ?? 0) + item.quantity);
  }
  const shippable = (lineId: string, quantity: number, rejected: number) => Math.max(0, quantity + rejected - (shipped.get(lineId) ?? 0));

  useEffect(() => {
    if (po.data && existing.data && Object.keys(quantities).length === 0) {
      setQuantities(Object.fromEntries(po.data.items.map((line) => [line.id, String(shippable(line.id, line.quantity, line.quantityRejected))])));
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [po.data, existing.data]);

  const create = useMutation({
    mutationFn: () => api<Delivery>('/deliveries', {
      idempotencyKey,
      body: {
        purchaseOrderId: poId,
        expectedDate: details.expectedDate ? new Date(details.expectedDate).toISOString() : undefined,
        carrier: details.carrier || undefined,
        notes: details.notes || undefined,
        items: Object.entries(quantities).filter(([, value]) => Number(value) > 0)
          .map(([purchaseOrderItemId, value]) => ({ purchaseOrderItemId, quantity: Number(value) })),
      },
    }),
    onSuccess: (delivery) => {
      void queryClient.invalidateQueries({ queryKey: ['deliveries'] });
      navigate(`/deliveries/${delivery.id}`);
    },
  });

  if (!poId) return <ErrorNotice error={new Error('Open a confirmed purchase order and choose "Schedule delivery".')} />;
  if (po.isPending || existing.isPending) return <Loading />;
  if (po.error) return <ErrorNotice error={po.error} />;
  const order = po.data;
  const hasLines = Object.values(quantities).some((value) => Number(value) > 0);

  function submit(event: FormEvent) {
    event.preventDefault();
    create.mutate();
  }

  return (
    <>
      <PageHeader title="Schedule a delivery" back={{ to: `/purchase-orders/${order.id}`, label: order.orderNumber }}
        subtitle="Enter what is going on this shipment. You can split an order over several deliveries." />
      <form className="stack" onSubmit={submit}>
        <ErrorNotice error={create.error} />
        <Panel title="Shipment">
          <div className="form-row">
            <Field label="Expected arrival" htmlFor="expected">
              <input id="expected" type="datetime-local" value={details.expectedDate} onChange={(e) => setDetails({ ...details, expectedDate: e.target.value })} />
            </Field>
            <Field label="Carrier" htmlFor="carrier" hint="Optional">
              <input id="carrier" type="text" maxLength={255} value={details.carrier} onChange={(e) => setDetails({ ...details, carrier: e.target.value })} />
            </Field>
            <Field label="Notes" htmlFor="notes" hint="Optional, e.g. vehicle registration">
              <input id="notes" type="text" maxLength={1000} value={details.notes} onChange={(e) => setDetails({ ...details, notes: e.target.value })} />
            </Field>
          </div>
        </Panel>
        <Panel title="Items on this delivery" flush>
          <div className="table-wrap">
            <table className="grid lines-table">
              <thead><tr><th>#</th><th>Item</th><th className="num">Ordered</th><th className="num">Still to ship</th><th style={{ width: 140 }}>Quantity</th></tr></thead>
              <tbody>
                {order.items.map((line) => {
                  const max = shippable(line.id, line.quantity, line.quantityRejected);
                  return (
                    <tr key={line.id}>
                      <td className="muted">{line.lineNumber}</td>
                      <td><strong>{line.itemCode}</strong><div className="small muted">{line.description}</div></td>
                      <td className="num">{qty(line.quantity)} {line.unitOfMeasure}</td>
                      <td className="num">{qty(max)}</td>
                      <td>
                        <input type="number" min="0" max={max} step="any" aria-label={`Quantity for line ${line.lineNumber}`}
                          value={quantities[line.id] ?? '0'} disabled={max === 0}
                          onChange={(e) => setQuantities({ ...quantities, [line.id]: e.target.value })} />
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        </Panel>
        <div className="actions">
          <button type="submit" className="btn primary" disabled={!hasLines || create.isPending}>{create.isPending ? 'Scheduling…' : 'Schedule delivery'}</button>
        </div>
      </form>
    </>
  );
}
