import { useEffect, useMemo, useState, type FormEvent } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api, newIdempotencyKey } from '../api/client';
import type { Invoice, Page, PurchaseOrder } from '../api/types';
import { ErrorNotice, Field, Loading, PageHeader, Panel } from '../components/ui';
import { lineAmounts, money, qty, today } from '../lib/format';

interface LineInput { quantity: string; unitPrice: string; taxRate: string }

export function InvoiceNewPage() {
  const [params] = useSearchParams();
  const poId = params.get('po') ?? '';
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const [idempotencyKey] = useState(newIdempotencyKey);
  const po = useQuery({ queryKey: ['purchase-order', poId], queryFn: () => api<PurchaseOrder>(`/purchase-orders/${poId}`), enabled: !!poId });
  const previous = useQuery({ queryKey: ['invoices', 'po', poId], queryFn: () => api<Page<Invoice>>(`/invoices?purchaseOrderId=${poId}&size=100`), enabled: !!poId });
  const [header, setHeader] = useState({ invoiceNumber: '', invoiceDate: today() });
  const [lines, setLines] = useState<Record<string, LineInput>>({});
  const [statedOverride, setStatedOverride] = useState<{ subtotal: string; tax: string; total: string } | null>(null);

  // Pre-fill each line with what has been received but not yet invoiced on live invoices.
  useEffect(() => {
    if (!po.data || !previous.data) return;
    const billed = new Map<string, number>();
    for (const invoice of previous.data.content) {
      if (invoice.status === 'REJECTED') continue;
      for (const item of invoice.items) {
        if (item.purchaseOrderItemId) billed.set(item.purchaseOrderItemId, (billed.get(item.purchaseOrderItemId) ?? 0) + item.quantity);
      }
    }
    setLines(Object.fromEntries(po.data.items.map((line) => [line.id, {
      quantity: String(Math.max(0, line.quantityReceived - (billed.get(line.id) ?? 0))),
      unitPrice: String(line.unitPrice),
      taxRate: String(line.taxRate),
    }])));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [po.data?.id, previous.isSuccess]);

  const computed = useMemo(() => Object.values(lines).reduce((sum, l) => {
    const amounts = lineAmounts(Number(l.quantity) || 0, Number(l.unitPrice) || 0, Number(l.taxRate) || 0);
    return { net: sum.net + amounts.net, tax: sum.tax + amounts.tax };
  }, { net: 0, tax: 0 }), [lines]);
  const stated = statedOverride ?? { subtotal: computed.net.toFixed(2), tax: computed.tax.toFixed(2), total: (computed.net + computed.tax).toFixed(2) };

  const submit = useMutation({
    mutationFn: () => {
      const order = po.data!;
      const items = order.items
        .filter((line) => Number(lines[line.id]?.quantity) > 0)
        .map((line, index) => ({
          lineNumber: index + 1,
          purchaseOrderItemId: line.id,
          itemCode: line.itemCode,
          description: line.description,
          quantity: Number(lines[line.id].quantity),
          unitPrice: Number(lines[line.id].unitPrice),
          taxRate: Number(lines[line.id].taxRate),
        }));
      return api<Invoice>('/invoices', {
        idempotencyKey,
        body: {
          purchaseOrderId: order.id,
          invoiceNumber: header.invoiceNumber.trim(),
          invoiceDate: header.invoiceDate,
          currencyCode: order.currencyCode,
          subtotal: Number(stated.subtotal),
          taxAmount: Number(stated.tax),
          totalAmount: Number(stated.total),
          items,
        },
      });
    },
    onSuccess: (invoice) => {
      void queryClient.invalidateQueries({ queryKey: ['invoices'] });
      navigate(`/invoices/${invoice.id}`);
    },
  });

  if (!poId) return <ErrorNotice error={new Error('Open a purchase order and choose "Submit invoice".')} />;
  if (po.isPending || previous.isPending) return <Loading />;
  if (po.error) return <ErrorNotice error={po.error} />;
  const order = po.data;
  const hasLines = Object.values(lines).some((l) => Number(l.quantity) > 0);
  const set = (id: string, field: keyof LineInput, value: string) => {
    setStatedOverride(null);
    setLines((current) => ({ ...current, [id]: { ...current[id], [field]: value } }));
  };

  function onSubmit(event: FormEvent) {
    event.preventDefault();
    submit.mutate();
  }

  return (
    <>
      <PageHeader title="Submit an invoice" back={{ to: `/purchase-orders/${order.id}`, label: order.orderNumber }}
        subtitle="Quantities start at what the customer has received and you have not yet invoiced. MineFlow matches the invoice against the order and goods received as soon as you submit it." />
      <form className="stack" onSubmit={onSubmit}>
        <ErrorNotice error={submit.error} />
        <Panel title="Invoice">
          <div className="form-row">
            <Field label="Invoice number" htmlFor="invoiceNumber">
              <input id="invoiceNumber" type="text" required maxLength={100} value={header.invoiceNumber}
                onChange={(e) => setHeader({ ...header, invoiceNumber: e.target.value })} />
            </Field>
            <Field label="Invoice date" htmlFor="invoiceDate">
              <input id="invoiceDate" type="date" required value={header.invoiceDate}
                onChange={(e) => setHeader({ ...header, invoiceDate: e.target.value })} />
            </Field>
            <Field label="Currency" htmlFor="currency"><input id="currency" type="text" value={order.currencyCode} disabled /></Field>
          </div>
        </Panel>
        <Panel title="Lines" flush>
          <div className="table-wrap">
            <table className="grid lines-table">
              <thead><tr><th>Item</th><th className="num">Received</th><th style={{ width: 110 }}>Quantity</th><th style={{ width: 130 }}>Unit price</th><th style={{ width: 90 }}>Tax %</th><th className="num">Line total</th></tr></thead>
              <tbody>
                {order.items.map((line) => {
                  const input = lines[line.id] ?? { quantity: '0', unitPrice: '0', taxRate: '0' };
                  const amounts = lineAmounts(Number(input.quantity) || 0, Number(input.unitPrice) || 0, Number(input.taxRate) || 0);
                  return (
                    <tr key={line.id}>
                      <td><strong>{line.itemCode}</strong><div className="small muted">{line.description}</div></td>
                      <td className="num">{qty(line.quantityReceived)} {line.unitOfMeasure}</td>
                      <td><input type="number" min="0" step="any" aria-label={`Quantity for ${line.itemCode}`} value={input.quantity} onChange={(e) => set(line.id, 'quantity', e.target.value)} /></td>
                      <td><input type="number" min="0" step="0.01" aria-label={`Unit price for ${line.itemCode}`} value={input.unitPrice} onChange={(e) => set(line.id, 'unitPrice', e.target.value)} /></td>
                      <td><input type="number" min="0" max="100" step="any" aria-label={`Tax rate for ${line.itemCode}`} value={input.taxRate} onChange={(e) => set(line.id, 'taxRate', e.target.value)} /></td>
                      <td className="num">{money(amounts.net, order.currencyCode)}</td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        </Panel>
        <Panel title="Totals as shown on your invoice">
          <div className="form-row">
            {(['subtotal', 'tax', 'total'] as const).map((key) => (
              <Field key={key} label={key === 'tax' ? 'Tax' : key === 'total' ? 'Total' : 'Subtotal (excl. tax)'} htmlFor={`stated-${key}`}>
                <input id={`stated-${key}`} type="number" min="0" step="0.01" value={stated[key]}
                  onChange={(e) => setStatedOverride({ ...stated, [key]: e.target.value })} />
              </Field>
            ))}
          </div>
          <p className="small muted" style={{ marginTop: '0.75rem' }}>
            Calculated from the lines: {money(computed.net, order.currencyCode)} + {money(computed.tax, order.currencyCode)} tax.
            Totals that differ are flagged for the customer's finance team.
          </p>
        </Panel>
        <div className="actions">
          <button type="submit" className="btn primary" disabled={!hasLines || !header.invoiceNumber.trim() || submit.isPending}>
            {submit.isPending ? 'Submitting…' : 'Submit invoice'}
          </button>
        </div>
      </form>
    </>
  );
}
