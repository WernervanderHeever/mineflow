import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api } from '../api/client';
import type { Delivery, GoodsReceived, Invoice, Page, PurchaseOrder } from '../api/types';
import { usePermissions } from '../auth/AuthContext';
import { Lifecycle, orderStages } from '../components/Lifecycle';
import { ErrorNotice, Facts, Field, Loading, PageHeader, Panel, StatusChip } from '../components/ui';
import { date, dateTime, money, qty } from '../lib/format';
import { useOrgNames } from '../lib/useOrgNames';

function ReasonForm({ label, confirmLabel, danger, pending, onSubmit, onCancel }: {
  label: string; confirmLabel: string; danger?: boolean; pending: boolean;
  onSubmit: (reason: string) => void; onCancel: () => void;
}) {
  const [reason, setReason] = useState('');
  return (
    <form className="form" onSubmit={(e) => { e.preventDefault(); onSubmit(reason); }}>
      <Field label={label} htmlFor="reason">
        <textarea id="reason" required maxLength={1000} value={reason} onChange={(e) => setReason(e.target.value)} autoFocus />
      </Field>
      <div className="actions">
        <button type="submit" className={`btn ${danger ? 'danger' : 'primary'}`} disabled={!reason.trim() || pending}>{confirmLabel}</button>
        <button type="button" className="btn quiet" onClick={onCancel}>Keep the order</button>
      </div>
    </form>
  );
}

function SupplierConfirmation({ po, onDone }: { po: PurchaseOrder; onDone: () => void }) {
  const [form, setForm] = useState({ supplierReference: '', estimatedDeliveryDate: '', comments: '' });
  const [rejecting, setRejecting] = useState(false);
  const respond = useMutation({
    mutationFn: (accepted: boolean) => api(`/purchase-orders/${po.id}/confirm`, {
      body: {
        accepted,
        supplierReference: form.supplierReference || undefined,
        estimatedDeliveryDate: form.estimatedDeliveryDate || undefined,
        comments: form.comments || undefined,
      },
    }),
    onSuccess: onDone,
  });

  return (
    <Panel title="Confirm this order" attention>
      <div className="form">
        <p className="small muted">The customer is waiting for you to accept or reject {po.orderNumber}.</p>
        <ErrorNotice error={respond.error} />
        <div className="form-row">
          <Field label="Your reference" htmlFor="supplierReference" hint="Optional, e.g. your sales order number">
            <input id="supplierReference" type="text" maxLength={100} value={form.supplierReference}
              onChange={(e) => setForm({ ...form, supplierReference: e.target.value })} />
          </Field>
          <Field label="Expected delivery" htmlFor="eta">
            <input id="eta" type="date" value={form.estimatedDeliveryDate}
              onChange={(e) => setForm({ ...form, estimatedDeliveryDate: e.target.value })} />
          </Field>
        </div>
        <Field label={rejecting ? 'Reason for rejecting' : 'Comments'} htmlFor="comments" hint={rejecting ? 'Required. The customer will see this.' : 'Optional'}>
          <textarea id="comments" maxLength={1000} value={form.comments} onChange={(e) => setForm({ ...form, comments: e.target.value })} />
        </Field>
        <div className="actions">
          {!rejecting ? (
            <>
              <button type="button" className="btn primary" disabled={respond.isPending} onClick={() => respond.mutate(true)}>Accept order</button>
              <button type="button" className="btn danger" onClick={() => setRejecting(true)}>Reject order</button>
            </>
          ) : (
            <>
              <button type="button" className="btn danger" disabled={!form.comments.trim() || respond.isPending} onClick={() => respond.mutate(false)}>Reject order</button>
              <button type="button" className="btn quiet" onClick={() => setRejecting(false)}>Back</button>
            </>
          )}
        </div>
      </div>
    </Panel>
  );
}

export function PurchaseOrderDetailPage() {
  const { id } = useParams<{ id: string }>();
  const p = usePermissions();
  const orgName = useOrgNames();
  const queryClient = useQueryClient();
  const [pendingAction, setPendingAction] = useState<'cancel' | 'close' | null>(null);

  const po = useQuery({ queryKey: ['purchase-order', id], queryFn: () => api<PurchaseOrder>(`/purchase-orders/${id}`) });
  const deliveries = useQuery({ queryKey: ['deliveries', 'po', id], queryFn: () => api<Page<Delivery>>(`/deliveries?purchaseOrderId=${id}&size=100`), enabled: !!po.data });
  const receipts = useQuery({ queryKey: ['goods-received', 'po', id], queryFn: () => api<Page<GoodsReceived>>(`/goods-received?purchaseOrderId=${id}&size=100`), enabled: !!po.data });
  const invoices = useQuery({ queryKey: ['invoices', 'po', id], queryFn: () => api<Page<Invoice>>(`/invoices?purchaseOrderId=${id}&size=100`), enabled: !!po.data });

  const refresh = () => {
    void queryClient.invalidateQueries({ queryKey: ['purchase-order', id] });
    void queryClient.invalidateQueries({ queryKey: ['purchase-orders'] });
    void queryClient.invalidateQueries({ queryKey: ['dashboard'] });
  };
  const action = useMutation({
    mutationFn: ({ path, reason }: { path: string; reason?: string }) =>
      api(`/purchase-orders/${id}/${path}`, reason !== undefined ? { body: { reason } } : { method: 'POST' }),
    onSuccess: () => { setPendingAction(null); refresh(); },
  });

  if (po.isPending) return <Loading />;
  if (po.error) return <ErrorNotice error={po.error} />;
  const order = po.data;
  const viewer = order.tenantId === p.tenantId ? 'buyer' : 'supplier';
  const isBuyer = viewer === 'buyer';
  const open = ['ACKNOWLEDGED', 'PARTIALLY_CONFIRMED', 'PARTIALLY_RECEIVED'].includes(order.status);
  const invoiceable = open || ['FULLY_RECEIVED', 'CLOSED'].includes(order.status);
  const stages = orderStages({
    status: order.status, createdAt: order.createdAt, viewer,
    deliveries: deliveries.data?.content, receipts: receipts.data?.content, invoices: invoices.data?.content,
  });

  const buyerActions = isBuyer && (
    <>
      {order.status === 'DRAFT' && p.canBuy && (
        <button className="btn primary" disabled={action.isPending} onClick={() => action.mutate({ path: 'submit' })}>Send to supplier</button>
      )}
      {open && p.canReceive && <Link className="btn primary" to={`/goods-received/new?po=${order.id}`}>Record goods received</Link>}
      {['PARTIALLY_RECEIVED', 'FULLY_RECEIVED'].includes(order.status) && p.canManageOrders && (
        <button className="btn" onClick={() => setPendingAction('close')}>Close order</button>
      )}
      {['DRAFT', 'SUBMITTED', 'ACKNOWLEDGED'].includes(order.status) && p.canManageOrders && (
        <button className="btn danger" onClick={() => setPendingAction('cancel')}>Cancel order</button>
      )}
    </>
  );
  const supplierActions = !isBuyer && p.canSupply && (
    <>
      {open && <Link className="btn primary" to={`/deliveries/new?po=${order.id}`}>Schedule delivery</Link>}
      {invoiceable && <Link className="btn" to={`/invoices/new?po=${order.id}`}>Submit invoice</Link>}
    </>
  );

  return (
    <div className="stack">
      <PageHeader back={{ to: '/purchase-orders', label: 'Purchase orders' }}
        title={<>{order.orderNumber} <StatusChip status={order.status} /></>}
        subtitle={`${isBuyer ? 'To' : 'From'} ${orgName(isBuyer ? order.supplierTenantId : order.tenantId)}, ${money(order.totalAmount, order.currencyCode)}`}
        actions={<>{buyerActions}{supplierActions}</>} />

      <ErrorNotice error={action.error} />

      <Panel><Lifecycle stages={stages} /></Panel>

      {pendingAction && (
        <Panel title={pendingAction === 'cancel' ? 'Cancel this order' : 'Close this order'}>
          <ReasonForm
            label={pendingAction === 'cancel' ? 'Why is the order being cancelled?' : 'Why is the order being closed? Outstanding quantities will no longer be expected.'}
            confirmLabel={pendingAction === 'cancel' ? 'Cancel order' : 'Close order'} danger={pendingAction === 'cancel'}
            pending={action.isPending}
            onSubmit={(reason) => action.mutate({ path: pendingAction, reason })}
            onCancel={() => setPendingAction(null)} />
        </Panel>
      )}

      {!isBuyer && order.status === 'SUBMITTED' && p.canSupply && <SupplierConfirmation po={order} onDone={refresh} />}
      {isBuyer && order.status === 'DRAFT' && (
        <div className="notice">This order is a draft. Your supplier cannot see it until you send it.</div>
      )}
      {order.statusReason && ['REJECTED', 'CANCELLED', 'CLOSED'].includes(order.status) && (
        <div className={`notice ${order.status === 'CLOSED' ? '' : 'error'}`}>
          {order.status === 'REJECTED' ? 'Rejected by supplier' : order.status === 'CANCELLED' ? 'Cancelled' : 'Closed'}: {order.statusReason}
        </div>
      )}

      <Panel title="Details">
        <Facts items={[
          ['Customer', orgName(order.tenantId)],
          ['Supplier', orgName(order.supplierTenantId)],
          ['Order date', date(order.orderDate)],
          ['ERP reference', order.externalReference],
          ['Supplier reference', order.supplierReference],
          ['Expected delivery', order.estimatedDeliveryDate ? date(order.estimatedDeliveryDate) : undefined],
          ['Source', order.sourceSystem === 'API' ? 'Entered in MineFlow' : 'Imported from integration'],
          ['Last updated', dateTime(order.updatedAt)],
        ]} />
        {order.supplierComments && order.status !== 'REJECTED' && <p className="small" style={{ marginTop: '1rem' }}>Supplier comments: {order.supplierComments}</p>}
      </Panel>

      <Panel title="Lines" flush>
        <div className="table-wrap">
          <table className="grid">
            <thead>
              <tr><th>#</th><th>Item</th><th className="num">Ordered</th><th className="num">Received</th><th className="num">Rejected</th>
                <th className="num">Outstanding</th><th className="num">Unit price</th><th className="num">Tax</th><th className="num">Line total</th></tr>
            </thead>
            <tbody>
              {order.items.map((line) => (
                <tr key={line.id}>
                  <td className="muted">{line.lineNumber}</td>
                  <td><strong>{line.itemCode}</strong><div className="small muted">{line.description}</div></td>
                  <td className="num">{qty(line.quantity)} {line.unitOfMeasure}</td>
                  <td className="num">{qty(line.quantityReceived)}</td>
                  <td className="num">{line.quantityRejected > 0 ? <span style={{ color: 'var(--signal)' }}>{qty(line.quantityRejected)}</span> : '0'}</td>
                  <td className="num">{qty(line.quantityOutstanding)}</td>
                  <td className="num">{money(line.unitPrice, order.currencyCode)}</td>
                  <td className="num">{qty(line.taxRate)}%</td>
                  <td className="num">{money(line.lineTotal, order.currencyCode)}</td>
                </tr>
              ))}
            </tbody>
            <tfoot>
              <tr><td colSpan={8} className="num muted">Subtotal</td><td className="num">{money(order.subtotal, order.currencyCode)}</td></tr>
              <tr><td colSpan={8} className="num muted">Tax</td><td className="num">{money(order.taxAmount, order.currencyCode)}</td></tr>
              <tr><td colSpan={8} className="num">Total</td><td className="num">{money(order.totalAmount, order.currencyCode)}</td></tr>
            </tfoot>
          </table>
        </div>
      </Panel>

      <div className="columns" style={{ gridTemplateColumns: 'repeat(auto-fit, minmax(320px, 1fr))' }}>
        <Panel title="Deliveries" flush>
          {deliveries.data?.content.length ? (
            <table className="grid">
              <thead><tr><th>Reference</th><th>Expected</th><th>Status</th></tr></thead>
              <tbody>{deliveries.data.content.map((d) => (
                <tr key={d.id}><td><Link to={`/deliveries/${d.id}`}>{d.deliveryReference}</Link></td><td>{date(d.expectedDate)}</td><td><StatusChip status={d.status} /></td></tr>
              ))}</tbody>
            </table>
          ) : <div className="empty small">No deliveries scheduled.</div>}
        </Panel>
        <Panel title="Goods received" flush>
          {receipts.data?.content.length ? (
            <table className="grid">
              <thead><tr><th>Receipt</th><th>Received</th><th className="num">Accepted</th><th className="num">Rejected</th></tr></thead>
              <tbody>{receipts.data.content.map((r) => (
                <tr key={r.id}>
                  <td>{r.receiptReference}</td><td>{dateTime(r.receivedAt)}</td>
                  <td className="num">{qty(r.items.reduce((s, i) => s + i.quantityReceived, 0))}</td>
                  <td className="num">{qty(r.items.reduce((s, i) => s + i.quantityRejected, 0))}</td>
                </tr>
              ))}</tbody>
            </table>
          ) : <div className="empty small">Nothing received yet.</div>}
        </Panel>
        <Panel title="Invoices" flush>
          {invoices.data?.content.length ? (
            <table className="grid">
              <thead><tr><th>Invoice</th><th>Status</th><th className="num">Total</th></tr></thead>
              <tbody>{invoices.data.content.map((i) => (
                <tr key={i.id}><td><Link to={`/invoices/${i.id}`}>{i.invoiceNumber}</Link></td><td><StatusChip status={i.status} /></td><td className="num">{money(i.totalAmount, i.currencyCode)}</td></tr>
              ))}</tbody>
            </table>
          ) : <div className="empty small">No invoices yet.</div>}
        </Panel>
      </div>
    </div>
  );
}
