import { useRef } from 'react';
import { useParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api, download } from '../api/client';
import type { Integration, IntegrationRun, Page } from '../api/types';
import { ErrorNotice, Facts, Field, Loading, PageHeader, Panel, StatusChip } from '../components/ui';
import { dateTime, humanise } from '../lib/format';

export function IntegrationDetailPage() {
  const { id } = useParams<{ id: string }>();
  const queryClient = useQueryClient();
  const fileInput = useRef<HTMLInputElement>(null);
  const integration = useQuery({ queryKey: ['integration', id], queryFn: () => api<Integration>(`/integrations/${id}`) });
  const runs = useQuery({ queryKey: ['integration-runs', id], queryFn: () => api<Page<IntegrationRun>>(`/integrations/${id}/logs?size=25`) });

  const refresh = () => {
    void queryClient.invalidateQueries({ queryKey: ['integration', id] });
    void queryClient.invalidateQueries({ queryKey: ['integration-runs', id] });
    void queryClient.invalidateQueries({ queryKey: ['integrations'] });
  };
  const run = useMutation({
    mutationFn: async (kind: 'test' | 'sync' | 'export' | 'enable' | 'disable') => {
      if (kind === 'export') {
        await download(`/integrations/${id}/export-invoices`, 'POST');
        return;
      }
      await api(`/integrations/${id}/${kind}`, { method: 'POST' });
    },
    onSuccess: refresh,
    onError: refresh,
  });
  const upload = useMutation({
    mutationFn: (file: File) => {
      const form = new FormData();
      form.append('file', file);
      return api<IntegrationRun>(`/integrations/${id}/files`, { form });
    },
    onSuccess: () => { if (fileInput.current) fileInput.current.value = ''; refresh(); },
  });

  if (integration.isPending) return <Loading />;
  if (integration.error) return <ErrorNotice error={integration.error} />;
  const i = integration.data;
  const can = (capability: Integration['capabilities'][number]) => i.capabilities.includes(capability);
  const isFile = i.systemType === 'CSV_FILE';
  const disabled = i.status === 'DISABLED';
  const latest = upload.data ?? runs.data?.content[0];

  return (
    <div className="stack">
      <PageHeader back={{ to: '/integrations', label: 'Integrations' }}
        title={<>{i.integrationName} <StatusChip status={i.status} /></>}
        subtitle={isFile ? 'CSV file exchange' : 'REST endpoint'}
        actions={<>
          {can('TEST_CONNECTION') && !isFile && <button className="btn" disabled={run.isPending} onClick={() => run.mutate('test')}>Test connection</button>}
          {can('IMPORT_PURCHASE_ORDERS') && !isFile && <button className="btn primary" disabled={run.isPending || disabled} onClick={() => run.mutate('sync')}>Import orders now</button>}
          {can('EXPORT_INVOICES') && <button className="btn" disabled={run.isPending || disabled} onClick={() => run.mutate('export')}>Download approved invoices</button>}
          <button className="btn quiet" onClick={() => run.mutate(disabled ? 'enable' : 'disable')}>{disabled ? 'Enable' : 'Disable'}</button>
        </>} />
      <ErrorNotice error={run.error} />
      {latest && latest.status !== 'SUCCEEDED' && latest.message && (
        <div className={`notice ${latest.status === 'FAILED' ? 'error' : 'waiting'}`} style={{ whiteSpace: 'pre-line' }}>{latest.message}</div>
      )}

      {can('IMPORT_PURCHASE_ORDERS') && isFile && (
        <Panel title="Import purchase orders">
          <ErrorNotice error={upload.error} />
          <Field label="CSV file" htmlFor="csv" hint="One row per order line. Required columns: external_reference, order_number, order_date, supplier_code, currency_code, line_number, item_code, description, quantity, unit_of_measure, unit_price, tax_rate. Orders already imported are skipped.">
            <input id="csv" ref={fileInput} type="file" accept=".csv,text/csv" disabled={upload.isPending || disabled}
              onChange={(e) => { const file = e.target.files?.[0]; if (file) upload.mutate(file); }} />
          </Field>
          {upload.data && upload.data.status === 'SUCCEEDED' && (
            <div className="notice success" style={{ marginTop: '0.75rem' }}>
              Imported {upload.data.recordsSucceeded}, skipped {upload.data.recordsSkipped} already imported.
            </div>
          )}
        </Panel>
      )}

      <Panel title="Settings">
        <Facts items={[
          ['Environment', humanise(i.environment)],
          ...Object.entries(i.configuration).map(([key, value]) => [humanise(key.replace(/([A-Z])/g, '_$1')), value] as [string, string]),
          ['Credentials', i.hasCredentials ? 'Stored encrypted' : 'None'],
          ['Scheduled sync', i.syncFrequencyMinutes ? `Every ${i.syncFrequencyMinutes} minutes` : 'Manual'],
          ['Last successful run', dateTime(i.lastSuccessAt)],
        ]} />
      </Panel>

      <Panel title="Run history" flush>
        {runs.data?.content.length ? (
          <div className="table-wrap">
            <table className="grid">
              <thead><tr><th>Started</th><th>Operation</th><th>Trigger</th><th className="num">Succeeded</th><th className="num">Skipped</th><th className="num">Failed</th><th>Result</th></tr></thead>
              <tbody>
                {runs.data.content.map((r) => (
                  <tr key={r.id} title={r.message}>
                    <td className="nowrap">{dateTime(r.startedAt)}</td>
                    <td>{humanise(r.operation)}</td>
                    <td>{humanise(r.trigger)}</td>
                    <td className="num">{r.recordsSucceeded}</td>
                    <td className="num">{r.recordsSkipped}</td>
                    <td className="num">{r.recordsFailed}</td>
                    <td><StatusChip status={r.status} /></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        ) : <div className="empty small">No runs yet.</div>}
      </Panel>
    </div>
  );
}
