import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { api, query } from '../api/client';
import type { Delivery, Page } from '../api/types';
import { usePermissions } from '../auth/AuthContext';
import { Empty, ErrorNotice, Loading, PageHeader, Pager, Panel, StatusChip } from '../components/ui';
import { date, dateTime } from '../lib/format';
import { useOrgNames } from '../lib/useOrgNames';

export function DeliveriesPage() {
  const p = usePermissions();
  const navigate = useNavigate();
  const orgName = useOrgNames();
  const [params, setParams] = useSearchParams();
  const page = Number(params.get('page') ?? 0);
  const deliveries = useQuery({
    queryKey: ['deliveries', page],
    queryFn: () => api<Page<Delivery>>(`/deliveries${query({ page, size: 25 })}`),
  });
  const now = Date.now();

  return (
    <>
      <PageHeader title="Deliveries"
        subtitle={p.isSupplier && !p.isBuyer ? 'Shipments you have scheduled for your customers. Schedule new ones from a confirmed purchase order.' : 'Shipments on their way to your sites.'} />
      <Panel flush>
        {deliveries.error && <div className="body"><ErrorNotice error={deliveries.error} /></div>}
        {deliveries.isPending ? <Loading /> : deliveries.data && deliveries.data.content.length === 0 ? (
          <Empty title="No deliveries yet">Deliveries appear once a supplier schedules them against a confirmed order.</Empty>
        ) : deliveries.data && (
          <>
            <div className="table-wrap">
              <table className="grid">
                <thead><tr><th>Reference</th><th>{p.isBuyer ? 'Supplier' : 'Customer'}</th><th>Expected</th><th>Delivered</th><th>Carrier</th><th>Status</th></tr></thead>
                <tbody>
                  {deliveries.data.content.map((d) => {
                    const late = d.expectedDate && new Date(d.expectedDate).getTime() < now && ['PLANNED', 'DISPATCHED', 'IN_TRANSIT'].includes(d.status);
                    return (
                      <tr key={d.id} className="clickable" onClick={() => navigate(`/deliveries/${d.id}`)}>
                        <td><Link to={`/deliveries/${d.id}`}>{d.deliveryReference}</Link></td>
                        <td>{orgName(d.tenantId === p.tenantId ? d.supplierTenantId : d.tenantId)}</td>
                        <td className="nowrap">{date(d.expectedDate)} {late && <StatusChip status="FAILED" label="Late" />}</td>
                        <td className="nowrap">{dateTime(d.actualDeliveryDate)}</td>
                        <td>{d.carrier ?? '—'}</td>
                        <td><StatusChip status={d.status} /></td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
            <Pager page={deliveries.data.page} totalPages={deliveries.data.totalPages} totalElements={deliveries.data.totalElements}
              onChange={(next) => setParams({ page: String(next) })} />
          </>
        )}
      </Panel>
    </>
  );
}
