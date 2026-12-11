import { Link, useSearchParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api, query } from '../api/client';
import type { Notification, Page } from '../api/types';
import { Empty, ErrorNotice, Loading, PageHeader, Pager, Panel } from '../components/ui';
import { dateTime } from '../lib/format';

const ROUTES: Record<string, string> = {
  PurchaseOrder: '/purchase-orders/',
  Delivery: '/deliveries/',
  Invoice: '/invoices/',
  Reconciliation: '/reconciliations/',
  Integration: '/integrations/',
};

export function NotificationsPage() {
  const queryClient = useQueryClient();
  const [params, setParams] = useSearchParams();
  const unreadOnly = params.get('unread') === 'true';
  const page = Number(params.get('page') ?? 0);
  const notifications = useQuery({
    queryKey: ['notifications', unreadOnly, page],
    queryFn: () => api<Page<Notification>>(`/notifications${query({ unreadOnly, page, size: 30 })}`),
  });
  const markRead = useMutation({
    mutationFn: (id: string) => api(`/notifications/${id}/read`, { method: 'POST' }),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['notifications'] }),
  });

  return (
    <>
      <PageHeader title="Notifications" />
      <div className="tabs" role="tablist">
        <button role="tab" aria-selected={!unreadOnly} onClick={() => setParams({})}>All</button>
        <button role="tab" aria-selected={unreadOnly} onClick={() => setParams({ unread: 'true' })}>Unread</button>
      </div>
      <Panel flush>
        {notifications.error && <div className="body"><ErrorNotice error={notifications.error} /></div>}
        {notifications.isPending ? <Loading /> : notifications.data && notifications.data.content.length === 0 ? (
          <Empty title={unreadOnly ? 'You are all caught up' : 'No notifications yet'} />
        ) : notifications.data && (
          <>
            <ul className="queue">
              {notifications.data.content.map((n) => {
                const route = n.entityType && n.entityId && ROUTES[n.entityType] ? ROUTES[n.entityType] + n.entityId : null;
                return (
                  <li key={n.id} style={{ gridTemplateColumns: '1fr auto', opacity: n.readAt ? 0.7 : 1 }}>
                    <div>
                      <strong>{n.title}</strong>
                      <div className="small">{n.message}</div>
                      <div className="mono-id">{dateTime(n.createdAt)}</div>
                    </div>
                    <div className="actions">
                      {route && <Link className="btn small" to={route} onClick={() => !n.readAt && markRead.mutate(n.id)}>Open</Link>}
                      {!n.readAt && <button className="btn small quiet" onClick={() => markRead.mutate(n.id)}>Mark read</button>}
                    </div>
                  </li>
                );
              })}
            </ul>
            <Pager page={notifications.data.page} totalPages={notifications.data.totalPages} totalElements={notifications.data.totalElements}
              onChange={(next) => setParams({ ...(unreadOnly ? { unread: 'true' } : {}), page: String(next) })} />
          </>
        )}
      </Panel>
    </>
  );
}
