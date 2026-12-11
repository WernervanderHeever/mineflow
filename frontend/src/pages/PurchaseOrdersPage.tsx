import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { api, query } from '../api/client';
import type { Page, PurchaseOrderStatus, PurchaseOrderSummary } from '../api/types';
import { usePermissions } from '../auth/AuthContext';
import { Lifecycle, orderStages } from '../components/Lifecycle';
import { Empty, ErrorNotice, Loading, PageHeader, Pager, Panel, StatusChip } from '../components/ui';
import { date, humanise, money } from '../lib/format';
import { useOrgNames } from '../lib/useOrgNames';

const STATUSES: PurchaseOrderStatus[] = ['DRAFT', 'SUBMITTED', 'ACKNOWLEDGED', 'PARTIALLY_RECEIVED', 'FULLY_RECEIVED',
  'CLOSED', 'REJECTED', 'CANCELLED'];

export function PurchaseOrdersPage() {
  const p = usePermissions();
  const navigate = useNavigate();
  const orgName = useOrgNames();
  const [params, setParams] = useSearchParams();
  const status = params.get('status') ?? '';
  const page = Number(params.get('page') ?? 0);
  const orders = useQuery({
    queryKey: ['purchase-orders', status, page],
    queryFn: () => api<Page<PurchaseOrderSummary>>(`/purchase-orders${query({ status, page, size: 25 })}`),
  });

  const update = (next: Record<string, string>) => setParams({ ...Object.fromEntries(params), ...next });

  return (
    <>
      <PageHeader title="Purchase orders"
        subtitle={p.isBuyer ? 'Orders your organisation has issued to suppliers.' : 'Orders your customers have sent you.'}
        actions={p.isBuyer && p.canBuy ? <Link className="btn primary" to="/purchase-orders/new">New purchase order</Link> : undefined} />
      <Panel flush title={
        <label className="small" style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', fontWeight: 400 }}>
          Status
          <select value={status} onChange={(e) => update({ status: e.target.value, page: '0' })} style={{ width: 'auto' }}>
            <option value="">All</option>
            {STATUSES.map((s) => <option key={s} value={s}>{s === 'ACKNOWLEDGED' ? 'Confirmed' : s === 'SUBMITTED' ? 'Awaiting confirmation' : humanise(s)}</option>)}
          </select>
        </label>
      }>
        {orders.error && <div className="body"><ErrorNotice error={orders.error} /></div>}
        {orders.isPending ? <Loading /> : orders.data && orders.data.content.length === 0 ? (
          <Empty title={status ? 'No orders with this status' : 'No purchase orders yet'}
            action={p.isBuyer && p.canBuy && !status ? <Link className="btn" to="/purchase-orders/new">Create a purchase order</Link> : undefined} />
        ) : orders.data && (
          <>
            <div className="table-wrap">
              <table className="grid">
                <thead>
                  <tr>
                    <th>Order</th><th>{p.isBuyer && !p.isSupplier ? 'Supplier' : 'Organisation'}</th><th>Order date</th>
                    <th>Progress</th><th>Status</th><th className="num">Total</th>
                  </tr>
                </thead>
                <tbody>
                  {orders.data.content.map((po) => {
                    const mine = po.tenantId === p.tenantId;
                    return (
                      <tr key={po.id} className="clickable" onClick={() => navigate(`/purchase-orders/${po.id}`)}>
                        <td>
                          <Link to={`/purchase-orders/${po.id}`}>{po.orderNumber}</Link>
                          {po.externalReference && <div className="mono-id">{po.externalReference}</div>}
                        </td>
                        <td>{orgName(mine ? po.supplierTenantId : po.tenantId)}</td>
                        <td className="nowrap">{date(po.orderDate)}</td>
                        <td style={{ minWidth: 150 }}><Lifecycle compact stages={orderStages({ status: po.status, viewer: mine ? 'buyer' : 'supplier' })} /></td>
                        <td><StatusChip status={po.status} /></td>
                        <td className="num">{money(po.totalAmount, po.currencyCode)}</td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
            <Pager page={orders.data.page} totalPages={orders.data.totalPages} totalElements={orders.data.totalElements}
              onChange={(next) => update({ page: String(next) })} />
          </>
        )}
      </Panel>
    </>
  );
}
