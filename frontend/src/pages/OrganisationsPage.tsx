import { useSearchParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api, query } from '../api/client';
import type { Page, Tenant } from '../api/types';
import { Empty, ErrorNotice, Loading, PageHeader, Pager, Panel, StatusChip } from '../components/ui';
import { dateTime, humanise } from '../lib/format';

export function OrganisationsPage() {
  const queryClient = useQueryClient();
  const [params, setParams] = useSearchParams();
  const status = params.get('status') ?? 'PENDING';
  const page = Number(params.get('page') ?? 0);
  const tenants = useQuery({
    queryKey: ['platform-tenants', status, page],
    queryFn: () => api<Page<Tenant>>(`/platform/tenants${query({ status: status === 'ALL' ? undefined : status, page, size: 50 })}`),
  });
  const change = useMutation({
    mutationFn: ({ id, action }: { id: string; action: 'activate' | 'suspend' }) => api(`/platform/tenants/${id}/${action}`, { method: 'POST' }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['platform-tenants'] });
      void queryClient.invalidateQueries({ queryKey: ['dashboard'] });
    },
  });

  return (
    <>
      <PageHeader title="Organisations" subtitle="Check new registrations before they can trade. Suspending an organisation blocks sign-in for all its people." />
      <div className="tabs" role="tablist">
        {['PENDING', 'ACTIVE', 'SUSPENDED', 'ALL'].map((s) => (
          <button key={s} role="tab" aria-selected={status === s} onClick={() => setParams({ status: s })}>
            {s === 'PENDING' ? 'Waiting for approval' : humanise(s)}
          </button>
        ))}
      </div>
      <ErrorNotice error={change.error} />
      <Panel flush>
        {tenants.error && <div className="body"><ErrorNotice error={tenants.error} /></div>}
        {tenants.isPending ? <Loading /> : tenants.data && tenants.data.content.length === 0 ? (
          <Empty title={status === 'PENDING' ? 'No registrations waiting' : 'No organisations'} />
        ) : tenants.data && (
          <>
            <div className="table-wrap">
              <table className="grid">
                <thead><tr><th>Organisation</th><th>Type</th><th>Registration number</th><th>Registered</th><th>Status</th><th /></tr></thead>
                <tbody>
                  {tenants.data.content.map((t) => (
                    <tr key={t.id}>
                      <td>{t.name}</td>
                      <td>{humanise(t.organisationType)}</td>
                      <td>{t.registrationNumber ?? '—'}</td>
                      <td className="nowrap">{dateTime(t.createdAt)}</td>
                      <td><StatusChip status={t.status} /></td>
                      <td className="num">
                        <div className="actions" style={{ justifyContent: 'flex-end' }}>
                          {(t.status === 'PENDING' || t.status === 'SUSPENDED') && (
                            <button className="btn small primary" aria-label={`Approve ${t.name}`} disabled={change.isPending}
                              onClick={() => change.mutate({ id: t.id, action: 'activate' })}>{t.status === 'PENDING' ? 'Approve' : 'Reactivate'}</button>
                          )}
                          {(t.status === 'ACTIVE' || t.status === 'PENDING') && t.organisationType !== 'PLATFORM' && (
                            <button className="btn small danger" disabled={change.isPending}
                              onClick={() => change.mutate({ id: t.id, action: 'suspend' })}>Suspend</button>
                          )}
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <Pager page={tenants.data.page} totalPages={tenants.data.totalPages} totalElements={tenants.data.totalElements}
              onChange={(next) => setParams({ status, page: String(next) })} />
          </>
        )}
      </Panel>
    </>
  );
}
