import { useMemo, useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { api, newIdempotencyKey } from '../api/client';
import type { PurchaseOrder } from '../api/types';
import { usePermissions } from '../auth/AuthContext';
import { Empty, ErrorNotice, Field, Loading, PageHeader, Panel } from '../components/ui';
import { lineAmounts, money, today } from '../lib/format';
import { useRelationships } from '../lib/useOrgNames';

interface LineDraft { key: number; itemCode: string; description: string; quantity: string; unitOfMeasure: string; unitPrice: string; taxRate: string }

let nextKey = 1;
const blankLine = (): LineDraft => ({ key: nextKey++, itemCode: '', description: '', quantity: '1', unitOfMeasure: 'EA', unitPrice: '', taxRate: '15' });

export function PurchaseOrderNewPage() {
  const p = usePermissions();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const relationships = useRelationships();
  const suppliers = (relationships.data?.content ?? []).filter((r) => r.status === 'ACTIVE' && r.customerTenantId === p.tenantId);
  // One key per form: a double-click or network retry cannot create the order twice.
  const [idempotencyKey] = useState(newIdempotencyKey);
  const [header, setHeader] = useState({ supplierTenantId: '', orderNumber: '', externalReference: '', orderDate: today(), currencyCode: 'ZAR' });
  const [lines, setLines] = useState<LineDraft[]>([blankLine()]);

  const totals = useMemo(() => lines.reduce((sum, line) => {
    const amounts = lineAmounts(Number(line.quantity) || 0, Number(line.unitPrice) || 0, Number(line.taxRate) || 0);
    return { net: sum.net + amounts.net, tax: sum.tax + amounts.tax };
  }, { net: 0, tax: 0 }), [lines]);

  const create = useMutation({
    mutationFn: async (sendToSupplier: boolean) => {
      const po = await api<PurchaseOrder>('/purchase-orders', {
        idempotencyKey,
        body: {
          supplierTenantId: header.supplierTenantId,
          orderNumber: header.orderNumber.trim(),
          externalReference: header.externalReference.trim() || undefined,
          orderDate: header.orderDate,
          currencyCode: header.currencyCode,
          items: lines.map((line, index) => ({
            lineNumber: index + 1,
            itemCode: line.itemCode.trim(),
            description: line.description.trim(),
            quantity: Number(line.quantity),
            unitOfMeasure: line.unitOfMeasure.trim(),
            unitPrice: Number(line.unitPrice),
            taxRate: Number(line.taxRate),
          })),
        },
      });
      if (sendToSupplier) await api(`/purchase-orders/${po.id}/submit`, { method: 'POST' });
      return po;
    },
    onSuccess: (po) => {
      void queryClient.invalidateQueries({ queryKey: ['purchase-orders'] });
      navigate(`/purchase-orders/${po.id}`);
    },
  });

  const updateLine = (key: number, field: keyof LineDraft, value: string) =>
    setLines((current) => current.map((line) => (line.key === key ? { ...line, [field]: value } : line)));

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const submitter = (event.nativeEvent as SubmitEvent).submitter as HTMLButtonElement | null;
    create.mutate(submitter?.dataset.send === 'true');
  }

  if (relationships.isPending) return <Loading />;
  if (suppliers.length === 0) {
    return (
      <>
        <PageHeader title="New purchase order" back={{ to: '/purchase-orders', label: 'Purchase orders' }} />
        <Panel>
          <Empty title="You need an active supplier first"
            action={<Link className="btn" to="/relationships">Invite a supplier</Link>}>
            Orders can only be sent to suppliers who have accepted a relationship with your organisation.
          </Empty>
        </Panel>
      </>
    );
  }

  const valid = header.supplierTenantId && header.orderNumber.trim() && lines.every((l) =>
    l.itemCode.trim() && l.description.trim() && Number(l.quantity) > 0 && l.unitPrice !== '' && Number(l.unitPrice) >= 0);

  return (
    <>
      <PageHeader title="New purchase order" back={{ to: '/purchase-orders', label: 'Purchase orders' }}
        subtitle="Saved orders stay as drafts, visible only to you, until you submit them to the supplier." />
      <form className="stack" onSubmit={submit}>
        <ErrorNotice error={create.error} />
        <Panel title="Order details">
          <div className="form">
            <div className="form-row">
              <Field label="Supplier" htmlFor="supplier">
                <select id="supplier" required value={header.supplierTenantId}
                  onChange={(e) => setHeader({ ...header, supplierTenantId: e.target.value })}>
                  <option value="">Choose a supplier</option>
                  {suppliers.map((s) => (
                    <option key={s.supplierTenantId} value={s.supplierTenantId}>
                      {s.supplierName}{s.supplierCode ? ` (${s.supplierCode})` : ''}
                    </option>
                  ))}
                </select>
              </Field>
              <Field label="Order number" htmlFor="orderNumber">
                <input id="orderNumber" type="text" required maxLength={100} value={header.orderNumber}
                  onChange={(e) => setHeader({ ...header, orderNumber: e.target.value })} />
              </Field>
              <Field label="ERP reference" htmlFor="externalReference" hint="Optional. The order number in your ERP.">
                <input id="externalReference" type="text" maxLength={150} value={header.externalReference}
                  onChange={(e) => setHeader({ ...header, externalReference: e.target.value })} />
              </Field>
            </div>
            <div className="form-row">
              <Field label="Order date" htmlFor="orderDate">
                <input id="orderDate" type="date" required value={header.orderDate}
                  onChange={(e) => setHeader({ ...header, orderDate: e.target.value })} />
              </Field>
              <Field label="Currency" htmlFor="currency">
                <select id="currency" value={header.currencyCode} onChange={(e) => setHeader({ ...header, currencyCode: e.target.value })}>
                  {['ZAR', 'USD', 'EUR', 'GBP', 'AUD', 'BWP', 'ZMW'].map((c) => <option key={c}>{c}</option>)}
                </select>
              </Field>
            </div>
          </div>
        </Panel>

        <Panel title="Lines" flush actions={<button type="button" className="btn small" onClick={() => setLines([...lines, blankLine()])}>Add line</button>}>
          <div className="table-wrap">
            <table className="grid lines-table">
              <thead>
                <tr><th>#</th><th>Item code</th><th>Description</th><th>Quantity</th><th>Unit</th><th>Unit price (excl.)</th><th>Tax %</th><th className="num">Line total</th><th /></tr>
              </thead>
              <tbody>
                {lines.map((line, index) => {
                  const amounts = lineAmounts(Number(line.quantity) || 0, Number(line.unitPrice) || 0, Number(line.taxRate) || 0);
                  return (
                    <tr key={line.key}>
                      <td className="muted">{index + 1}</td>
                      <td style={{ minWidth: 110 }}><input aria-label={`Line ${index + 1} item code`} type="text" required maxLength={100} value={line.itemCode} onChange={(e) => updateLine(line.key, 'itemCode', e.target.value)} /></td>
                      <td style={{ minWidth: 200 }}><input aria-label={`Line ${index + 1} description`} type="text" required maxLength={500} value={line.description} onChange={(e) => updateLine(line.key, 'description', e.target.value)} /></td>
                      <td style={{ width: 100 }}><input aria-label={`Line ${index + 1} quantity`} type="number" min="0.0001" step="any" required value={line.quantity} onChange={(e) => updateLine(line.key, 'quantity', e.target.value)} /></td>
                      <td style={{ width: 80 }}><input aria-label={`Line ${index + 1} unit`} type="text" required maxLength={30} value={line.unitOfMeasure} onChange={(e) => updateLine(line.key, 'unitOfMeasure', e.target.value)} /></td>
                      <td style={{ width: 130 }}><input aria-label={`Line ${index + 1} unit price`} type="number" min="0" step="0.01" required value={line.unitPrice} onChange={(e) => updateLine(line.key, 'unitPrice', e.target.value)} /></td>
                      <td style={{ width: 80 }}><input aria-label={`Line ${index + 1} tax rate`} type="number" min="0" max="100" step="any" required value={line.taxRate} onChange={(e) => updateLine(line.key, 'taxRate', e.target.value)} /></td>
                      <td className="num">{money(amounts.net, header.currencyCode)}</td>
                      <td>
                        {lines.length > 1 && (
                          <button type="button" className="btn small quiet" aria-label={`Remove line ${index + 1}`}
                            onClick={() => setLines(lines.filter((l) => l.key !== line.key))}>Remove</button>
                        )}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
              <tfoot>
                <tr><td colSpan={7} className="num muted">Subtotal</td><td className="num">{money(totals.net, header.currencyCode)}</td><td /></tr>
                <tr><td colSpan={7} className="num muted">Tax</td><td className="num">{money(totals.tax, header.currencyCode)}</td><td /></tr>
                <tr><td colSpan={7} className="num">Total</td><td className="num">{money(totals.net + totals.tax, header.currencyCode)}</td><td /></tr>
              </tfoot>
            </table>
          </div>
        </Panel>

        <div className="actions">
          <button type="submit" className="btn" data-send="false" disabled={!valid || create.isPending}>
            Save draft
          </button>
          <button type="submit" className="btn primary" data-send="true" disabled={!valid || create.isPending}>
            {create.isPending ? 'Saving…' : 'Save and send to supplier'}
          </button>
        </div>
      </form>
    </>
  );
}
