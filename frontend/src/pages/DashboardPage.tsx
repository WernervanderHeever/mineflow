import { Link, useNavigate } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { api } from '../api/client';
import type { Dashboard, Page, PurchaseOrderSummary } from '../api/types';
import { useAuth, usePermissions } from '../auth/AuthContext';
import { Lifecycle, orderStages } from '../components/Lifecycle';
import { Empty, ErrorNotice, Loading, PageHeader, Panel, StatusChip } from '../components/ui';
import { date, humanise, money } from '../lib/format';
import { useOrgNames } from '../lib/useOrgNames';

interface QueueItem { count: number; label: string; to: string; show: boolean }

const STATUS_COLOURS: Record<string, string> = {
  DRAFT: '#b7c1c9', SUBMITTED: '#e8a317', ACKNOWLEDGED: '#5fa59e', PARTIALLY_CONFIRMED: '#e8c36a',
  PARTIALLY_RECEIVED: '#3f8f88', FULLY_RECEIVED: '#23726c', CLOSED: '#5d6f80', REJECTED: '#b4372f', CANCELLED: '#d9928c',
};

function StatusSplit({ counts }: { counts: Record<string, number> }) {
  const entries = Object.entries(counts).filter(([, n]) => n > 0);
  const total = entries.reduce((sum, [, n]) => sum + n, 0);
  if (total === 0) return <p className="muted small">No purchase orders yet.</p>;
  return (
    <>
      <div className="split-bar" role="img" aria-label={entries.map(([s, n]) => `${humanise(s)} ${n}`).join(', ')}>
        {entries.map(([status, n]) => (
          <span key={status} style={{ width: `${(n / total) * 100}%`, background: STATUS_COLOURS[status] ?? '#b7c1c9' }} />
        ))}
      </div>
      <ul className="legend">
        {entries.map(([status, n]) => (
          <li key={status}><i style={{ background: STATUS_COLOURS[status] ?? '#b7c1c9' }} />{humanise(status)} {n}</li>
        ))}
      </ul>
    </>
  );
}

export function DashboardPage() {
  const { me } = useAuth();
  const p = usePermissions();
  const navigate = useNavigate();
  const orgName = useOrgNames();
  const dashboard = useQuery({ queryKey: ['dashboard'], queryFn: () => api<Dashboard>('/reports/dashboard') });
  const recent = useQuery({
    queryKey: ['purchase-orders', 'recent'],
    queryFn: () => api<Page<PurchaseOrderSummary>>('/purchase-orders?size=8'),
    enabled: p.isBuyer || p.isSupplier,
  });

  if (dashboard.isPending) return <Loading />;
  if (dashboard.error) return <ErrorNotice error={dashboard.error} />;
  const d = dashboard.data;

  const queue: QueueItem[] = [
    { count: d.supplier?.newPurchaseOrders ?? 0, label: 'New purchase orders to confirm', to: '/purchase-orders?status=SUBMITTED', show: p.isSupplier && p.canSupply },
    { count: d.supplier?.invoicesByStatus?.DISCREPANCY ?? 0, label: 'Your invoices with discrepancies', to: '/invoices?status=DISCREPANCY', show: p.isSupplier },
    { count: d.warehouse?.outstandingGoodsReceipts ?? 0, label: 'Orders waiting for goods to be received', to: '/purchase-orders?status=ACKNOWLEDGED', show: p.isBuyer && p.canReceive },
    { count: d.finance?.awaitingApproval ?? 0, label: 'Invoices waiting for approval', to: '/invoices?status=MATCHED', show: p.isBuyer && p.canFinance },
    { count: d.buyer?.delayedDeliveries ?? 0, label: 'Deliveries past their expected date', to: '/deliveries', show: p.isBuyer },
    { count: d.platform?.organisationsByStatus?.PENDING ?? 0, label: 'Organisations waiting for approval', to: '/platform/organisations', show: p.isPlatform },
  ].filter((item) => item.show);
  const waiting = queue.some((item) => item.count > 0);

  return (
    <div className="stack">
      <PageHeader title={`Good day, ${me?.firstName ?? ''}`.trim()} subtitle={me?.organisation.name}
        actions={p.isBuyer && p.canBuy ? <Link className="btn primary" to="/purchase-orders/new">New purchase order</Link> : undefined} />

      {queue.length > 0 && (
        <Panel title={waiting ? 'Needs your action' : 'Nothing waiting on you'} attention={waiting} flush>
          <ul className="queue">
            {queue.map((item) => (
              <li key={item.label} className={item.count === 0 ? 'zero' : ''}>
                <span className="count">{item.count}</span>
                <span>{item.label}</span>
                {item.count > 0 ? <Link className="btn small" to={item.to}>Open</Link> : <span />}
              </li>
            ))}
          </ul>
        </Panel>
      )}

      <div className="columns">
        <div className="stack">
          {(p.isBuyer || p.isSupplier) && (
            <Panel title="Recent purchase orders" actions={<Link to="/purchase-orders" className="small">All orders</Link>} flush>
              {recent.isPending ? <Loading /> : recent.data && recent.data.content.length > 0 ? (
                <div className="table-wrap">
                  <table className="grid">
                    <thead>
                      <tr><th>Order</th><th>{p.isBuyer ? 'Supplier' : 'Customer'}</th><th>Progress</th><th>Status</th><th className="num">Total</th></tr>
                    </thead>
                    <tbody>
                      {recent.data.content.map((po) => (
                        <tr key={po.id} className="clickable" onClick={() => navigate(`/purchase-orders/${po.id}`)}>
                          <td><Link to={`/purchase-orders/${po.id}`}>{po.orderNumber}</Link><div className="mono-id">{date(po.orderDate)}</div></td>
                          <td>{orgName(p.isBuyer && po.tenantId === p.tenantId ? po.supplierTenantId : po.tenantId)}</td>
                          <td style={{ minWidth: 140 }}>
                            <Lifecycle compact stages={orderStages({ status: po.status, viewer: po.tenantId === p.tenantId ? 'buyer' : 'supplier' })} />
                          </td>
                          <td><StatusChip status={po.status} /></td>
                          <td className="num">{money(po.totalAmount, po.currencyCode)}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              ) : (
                <Empty title="No purchase orders yet"
                  action={p.isBuyer && p.canBuy ? <Link className="btn" to="/purchase-orders/new">Create the first order</Link> : undefined}>
                  {p.isSupplier ? 'Orders from your customers appear here once they are submitted.' : null}
                </Empty>
              )}
            </Panel>
          )}

          {d.buyer && d.buyer.supplierPerformance.length > 0 && (
            <Panel title="Supplier delivery performance" flush>
              <div className="table-wrap">
                <table className="grid">
                  <thead><tr><th>Supplier</th><th className="num">Deliveries</th><th className="num">Late</th><th className="num">Failed</th><th className="num">On time</th></tr></thead>
                  <tbody>
                    {d.buyer.supplierPerformance.map((row) => (
                      <tr key={row.supplierTenantId}>
                        <td>{row.supplierName}</td>
                        <td className="num">{row.deliveries}</td>
                        <td className="num">{row.lateDeliveries}</td>
                        <td className="num">{row.failedDeliveries}</td>
                        <td className="num">{Math.round(((row.deliveries - row.lateDeliveries - row.failedDeliveries) / row.deliveries) * 100)}%</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </Panel>
          )}
        </div>

        <div className="stack">
          {d.buyer && (
            <Panel title="Orders by status">
              <StatusSplit counts={d.buyer.purchaseOrdersByStatus} />
              <dl className="metric-list" style={{ marginTop: '0.4rem' }}>
                <dt>Awaiting supplier confirmation</dt><dd>{d.buyer.awaitingSupplierConfirmation}</dd>
                <dt>Deliveries in transit</dt><dd>{d.buyer.deliveriesInTransit}</dd>
              </dl>
            </Panel>
          )}
          {d.warehouse && p.canReceive && (
            <Panel title="Warehouse">
              <dl className="metric-list">
                <dt>Expected deliveries</dt><dd>{d.warehouse.expectedDeliveries}</dd>
                <dt>Partial deliveries</dt><dd>{d.warehouse.partialDeliveries}</dd>
                <dt>Units rejected or damaged</dt><dd>{d.warehouse.rejectedOrDamagedUnits}</dd>
                <dt>Receipts in the last 30 days</dt><dd>{d.warehouse.receiptsLast30Days}</dd>
              </dl>
            </Panel>
          )}
          {d.finance && p.canFinance && (
            <Panel title="Open invoice discrepancies" actions={<Link to="/exceptions" className="small">Review</Link>}>
              {Object.keys(d.finance.openDiscrepanciesByType).length === 0 ? <p className="muted small">None open.</p> : (
                <dl className="metric-list">
                  {Object.entries(d.finance.openDiscrepanciesByType).map(([type, n]) => (
                    <div key={type} style={{ display: 'contents' }}><dt>{humanise(type)}</dt><dd>{n}</dd></div>
                  ))}
                </dl>
              )}
            </Panel>
          )}
          {d.supplier && (
            <Panel title="Fulfilment">
              <dl className="metric-list">
                <dt>Confirmed orders in progress</dt><dd>{d.supplier.confirmedOrders}</dd>
                <dt>Deliveries scheduled or on the road</dt><dd>{d.supplier.expectedDeliveries}</dd>
                <dt>Completed deliveries</dt><dd>{d.supplier.completedDeliveries}</dd>
              </dl>
            </Panel>
          )}
          {d.platform && (
            <Panel title="Platform health">
              <dl className="metric-list">
                {Object.entries(d.platform.organisationsByStatus).map(([s, n]) => (
                  <div key={s} style={{ display: 'contents' }}><dt>{humanise(s)} organisations</dt><dd>{n}</dd></div>
                ))}
                <dt>Events waiting to publish</dt><dd>{d.platform.outboxByStatus.PENDING ?? 0}</dd>
                <dt>Events failed to publish</dt><dd>{d.platform.outboxByStatus.FAILED ?? 0}</dd>
                <dt>Failed integration runs (24h)</dt><dd>{d.platform.failedIntegrationRunsLast24h}</dd>
              </dl>
            </Panel>
          )}
          {Object.keys(d.integrationHealth).length > 0 && (
            <Panel title="Integrations" actions={<Link to="/integrations" className="small">Manage</Link>}>
              <dl className="metric-list">
                {Object.entries(d.integrationHealth).map(([s, n]) => (
                  <div key={s} style={{ display: 'contents' }}><dt>{humanise(s)}</dt><dd>{n}</dd></div>
                ))}
              </dl>
            </Panel>
          )}
        </div>
      </div>
    </div>
  );
}
