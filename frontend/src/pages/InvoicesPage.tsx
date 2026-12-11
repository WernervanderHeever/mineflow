import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { api, query } from '../api/client';
import type { Invoice, InvoiceStatus, Page } from '../api/types';
import { usePermissions } from '../auth/AuthContext';
import { Empty, ErrorNotice, Loading, PageHeader, Pager, Panel, StatusChip } from '../components/ui';
import { date, humanise, money } from '../lib/format';
import { useOrgNames } from '../lib/useOrgNames';

const STATUSES: InvoiceStatus[] = ['RECEIVED', 'MATCHED', 'DISCREPANCY', 'APPROVED', 'REJECTED', 'EXPORTED'];

export function InvoicesPage() {
  const p = usePermissions();
  const navigate = useNavigate();
  const orgName = useOrgNames();
  const [params, setParams] = useSearchParams();
  const status = params.get('status') ?? '';
  const page = Number(params.get('page') ?? 0);
  const invoices = useQuery({
    queryKey: ['invoices', status, page],
    queryFn: () => api<Page<Invoice>>(`/invoices${query({ status, page, size: 25 })}`),
  });

  return (
    <>
      <PageHeader title="Invoices"
        subtitle={p.isBuyer ? 'Supplier invoices, checked automatically against orders and goods received.' : 'Invoices you have submitted to customers. Submit new ones from a purchase order.'} />
      <Panel flush title={
        <label className="small" style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', fontWeight: 400 }}>
          Status
          <select value={status} style={{ width: 'auto' }}
            onChange={(e) => setParams({ status: e.target.value, page: '0' })}>
            <option value="">All</option>
            {STATUSES.map((s) => <option key={s} value={s}>{humanise(s)}</option>)}
          </select>
        </label>
      }>
        {invoices.error && <div className="body"><ErrorNotice error={invoices.error} /></div>}
        {invoices.isPending ? <Loading /> : invoices.data && invoices.data.content.length === 0 ? (
          <Empty title={status ? 'No invoices with this status' : 'No invoices yet'} />
        ) : invoices.data && (
          <>
            <div className="table-wrap">
              <table className="grid">
                <thead><tr><th>Invoice</th><th>{p.isBuyer ? 'Supplier' : 'Customer'}</th><th>Invoice date</th><th>Status</th><th className="num">Total</th></tr></thead>
                <tbody>
                  {invoices.data.content.map((invoice) => (
                    <tr key={invoice.id} className="clickable" onClick={() => navigate(`/invoices/${invoice.id}`)}>
                      <td><Link to={`/invoices/${invoice.id}`}>{invoice.invoiceNumber}</Link></td>
                      <td>{orgName(invoice.tenantId === p.tenantId ? invoice.supplierTenantId : invoice.tenantId)}</td>
                      <td className="nowrap">{date(invoice.invoiceDate)}</td>
                      <td><StatusChip status={invoice.status} /></td>
                      <td className="num">{money(invoice.totalAmount, invoice.currencyCode)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <Pager page={invoices.data.page} totalPages={invoices.data.totalPages} totalElements={invoices.data.totalElements}
              onChange={(next) => setParams({ status, page: String(next) })} />
          </>
        )}
      </Panel>
    </>
  );
}
