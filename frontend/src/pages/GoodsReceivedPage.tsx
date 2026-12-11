import { Link, useSearchParams } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { api, query } from '../api/client';
import type { GoodsReceived, Page } from '../api/types';
import { usePermissions } from '../auth/AuthContext';
import { Empty, ErrorNotice, Loading, PageHeader, Pager, Panel } from '../components/ui';
import { dateTime, qty } from '../lib/format';
import { useOrgNames } from '../lib/useOrgNames';

export function GoodsReceivedPage() {
  const p = usePermissions();
  const orgName = useOrgNames();
  const [params, setParams] = useSearchParams();
  const page = Number(params.get('page') ?? 0);
  const receipts = useQuery({
    queryKey: ['goods-received', page],
    queryFn: () => api<Page<GoodsReceived>>(`/goods-received${query({ page, size: 25 })}`),
  });

  return (
    <>
      <PageHeader title="Goods received"
        subtitle="Confirmed receipts. They cannot be edited once recorded; a correction is recorded as a new receipt." />
      <Panel flush>
        {receipts.error && <div className="body"><ErrorNotice error={receipts.error} /></div>}
        {receipts.isPending ? <Loading /> : receipts.data && receipts.data.content.length === 0 ? (
          <Empty title="No goods received yet"
            action={p.canReceive ? <Link className="btn" to="/purchase-orders?status=ACKNOWLEDGED">Find an order to receive</Link> : undefined}>
            Receipts are recorded against confirmed purchase orders.
          </Empty>
        ) : receipts.data && (
          <>
            <div className="table-wrap">
              <table className="grid">
                <thead><tr><th>Receipt</th><th>Order</th><th>{p.isBuyer ? 'Supplier' : 'Customer'}</th><th>Received</th><th className="num">Accepted</th><th className="num">Rejected</th></tr></thead>
                <tbody>
                  {receipts.data.content.map((r) => {
                    const rejected = r.items.reduce((sum, item) => sum + item.quantityRejected, 0);
                    return (
                      <tr key={r.id}>
                        <td>{r.receiptReference}</td>
                        <td><Link to={`/purchase-orders/${r.purchaseOrderId}`}>View order</Link></td>
                        <td>{orgName(r.tenantId === p.tenantId ? r.supplierTenantId : r.tenantId)}</td>
                        <td className="nowrap">{dateTime(r.receivedAt)}</td>
                        <td className="num">{qty(r.items.reduce((sum, item) => sum + item.quantityReceived, 0))}</td>
                        <td className="num" style={rejected > 0 ? { color: 'var(--signal)' } : undefined}>{qty(rejected)}</td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
            <Pager page={receipts.data.page} totalPages={receipts.data.totalPages} totalElements={receipts.data.totalElements}
              onChange={(next) => setParams({ page: String(next) })} />
          </>
        )}
      </Panel>
    </>
  );
}
