import { useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api } from '../api/client';
import type { Page, Supplier } from '../api/types';
import { usePermissions } from '../auth/AuthContext';
import { Empty, ErrorNotice, Field, Loading, PageHeader, Panel, StatusChip } from '../components/ui';
import { date, humanise } from '../lib/format';
import { useRelationships } from '../lib/useOrgNames';

export function RelationshipsPage() {
  const p = usePermissions();
  const queryClient = useQueryClient();
  const relationships = useRelationships();
  const canInvite = p.isBuyer && p.can('ORG_ADMIN', 'PROCUREMENT_MANAGER');
  const directory = useQuery({
    queryKey: ['suppliers'],
    queryFn: () => api<Page<Supplier>>('/suppliers?size=200'),
    enabled: canInvite,
  });
  const [invite, setInvite] = useState({ supplierTenantId: '', supplierCode: '' });

  const refresh = () => void queryClient.invalidateQueries({ queryKey: ['relationships'] });
  const create = useMutation({
    mutationFn: () => api('/supplier-relationships', {
      body: { supplierTenantId: invite.supplierTenantId, supplierCode: invite.supplierCode.trim() || undefined },
    }),
    onSuccess: () => { setInvite({ supplierTenantId: '', supplierCode: '' }); refresh(); },
  });
  const change = useMutation({
    mutationFn: ({ id, action }: { id: string; action: 'accept' | 'suspend' }) =>
      api(`/supplier-relationships/${id}/${action}`, { method: 'POST' }),
    onSuccess: refresh,
  });

  const all = relationships.data?.content ?? [];
  const asCustomer = all.filter((r) => r.customerTenantId === p.tenantId);
  const asSupplier = all.filter((r) => r.supplierTenantId === p.tenantId);
  const related = new Set(asCustomer.map((r) => r.supplierTenantId));
  const available = (directory.data?.content ?? []).filter((s) => s.id !== p.tenantId && !related.has(s.id));

  function submit(event: FormEvent) {
    event.preventDefault();
    create.mutate();
  }

  return (
    <div className="stack">
      <PageHeader title={p.isBuyer ? 'Suppliers' : 'Customers'}
        subtitle={p.isBuyer
          ? 'Purchase orders can only be sent to suppliers who have accepted your invitation.'
          : 'Mining operators who trade with you on MineFlow. Accept an invitation to start receiving their orders.'} />
      <ErrorNotice error={change.error} />

      {canInvite && (
        <Panel title="Invite a supplier">
          <form className="form" onSubmit={submit}>
            <ErrorNotice error={create.error} />
            <div className="form-row" style={{ alignItems: 'end' }}>
              <Field label="Supplier" htmlFor="supplier" hint={available.length === 0 && directory.isSuccess ? 'Every registered supplier is already in your list.' : 'Suppliers register their own organisation on MineFlow.'}>
                <select id="supplier" required value={invite.supplierTenantId} onChange={(e) => setInvite({ ...invite, supplierTenantId: e.target.value })}>
                  <option value="">Choose a supplier</option>
                  {available.map((s) => <option key={s.id} value={s.id}>{s.name} ({humanise(s.organisationType)})</option>)}
                </select>
              </Field>
              <Field label="Your vendor code" htmlFor="code" hint="Optional. The code your ERP uses for them; needed for file imports.">
                <input id="code" type="text" maxLength={100} value={invite.supplierCode} onChange={(e) => setInvite({ ...invite, supplierCode: e.target.value })} />
              </Field>
              <div><button className="btn primary" type="submit" disabled={!invite.supplierTenantId || create.isPending}>Send invitation</button></div>
            </div>
          </form>
        </Panel>
      )}

      {relationships.isPending ? <Loading /> : (
        <>
          {(p.isBuyer || asCustomer.length > 0) && (
            <Panel title="Your suppliers" flush>
              {asCustomer.length === 0 ? <Empty title="No suppliers yet">Invite a supplier above to start sending purchase orders.</Empty> : (
                <table className="grid">
                  <thead><tr><th>Supplier</th><th>Vendor code</th><th>Since</th><th>Status</th><th /></tr></thead>
                  <tbody>
                    {asCustomer.map((r) => (
                      <tr key={r.id}>
                        <td>{r.supplierName}</td>
                        <td>{r.supplierCode ?? '—'}</td>
                        <td>{date(r.createdAt)}</td>
                        <td><StatusChip status={r.status} label={r.status === 'PENDING' ? 'Invitation sent' : undefined} /></td>
                        <td className="num">
                          {(r.status === 'ACTIVE' || r.status === 'PENDING') && p.can('ORG_ADMIN', 'PROCUREMENT_MANAGER') && (
                            <button className="btn small danger" onClick={() => change.mutate({ id: r.id, action: 'suspend' })}>Suspend</button>
                          )}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              )}
            </Panel>
          )}
          {(p.isSupplier || asSupplier.length > 0) && (
            <Panel title="Your customers" flush attention={asSupplier.some((r) => r.status === 'PENDING')}>
              {asSupplier.length === 0 ? <Empty title="No customers yet">When a mining operator invites you, the invitation appears here.</Empty> : (
                <table className="grid">
                  <thead><tr><th>Customer</th><th>Since</th><th>Status</th><th /></tr></thead>
                  <tbody>
                    {asSupplier.map((r) => (
                      <tr key={r.id}>
                        <td>{r.customerName}</td>
                        <td>{date(r.createdAt)}</td>
                        <td><StatusChip status={r.status} label={r.status === 'PENDING' ? 'Waiting for you' : undefined} /></td>
                        <td className="num">
                          {(r.status === 'PENDING' || r.status === 'SUSPENDED') && p.can('SUPPLIER_ADMIN', 'ORG_ADMIN') && (
                            <button className="btn small primary" onClick={() => change.mutate({ id: r.id, action: 'accept' })}>Accept</button>
                          )}
                          {r.status === 'ACTIVE' && p.can('SUPPLIER_ADMIN', 'ORG_ADMIN') && (
                            <button className="btn small danger" onClick={() => change.mutate({ id: r.id, action: 'suspend' })}>Suspend</button>
                          )}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              )}
            </Panel>
          )}
        </>
      )}
    </div>
  );
}
