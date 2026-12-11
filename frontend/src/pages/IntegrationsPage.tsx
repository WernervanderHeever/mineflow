import { useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api } from '../api/client';
import type { Integration, SystemType } from '../api/types';
import { Empty, ErrorNotice, Field, Loading, PageHeader, Panel, StatusChip } from '../components/ui';
import { dateTime, humanise } from '../lib/format';

const TYPES: { value: SystemType; label: string; hint: string; available: boolean }[] = [
  { value: 'CSV_FILE', label: 'CSV file exchange', hint: 'Upload purchase orders from any ERP as a CSV file, and download approved invoices for your finance system.', available: true },
  { value: 'GENERIC_REST', label: 'REST endpoint', hint: 'MineFlow pulls purchase orders from an HTTPS endpoint that returns them in MineFlow format.', available: true },
  { value: 'SAP', label: 'SAP', hint: 'Being built against SAP API documentation and permissions.', available: false },
  { value: 'SAGE', label: 'Sage', hint: 'Being built against Sage API documentation and permissions.', available: false },
];

export function IntegrationsPage() {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const integrations = useQuery({ queryKey: ['integrations'], queryFn: () => api<Integration[]>('/integrations') });
  const [type, setType] = useState<SystemType>('CSV_FILE');
  const [form, setForm] = useState({
    name: '', environment: 'PRODUCTION', autoSubmit: false, delimiter: ',',
    baseUrl: '', purchaseOrdersPath: '/purchase-orders', healthPath: '/health', apiKeyHeader: 'X-API-Key', apiKey: '', syncFrequency: '',
  });

  const create = useMutation({
    mutationFn: () => {
      const configuration: Record<string, string> = { autoSubmit: String(form.autoSubmit) };
      let credentials: Record<string, string> | undefined;
      if (type === 'CSV_FILE') configuration.delimiter = form.delimiter;
      if (type === 'GENERIC_REST') {
        Object.assign(configuration, { baseUrl: form.baseUrl, purchaseOrdersPath: form.purchaseOrdersPath, healthPath: form.healthPath, apiKeyHeader: form.apiKeyHeader });
        if (form.apiKey) credentials = { apiKey: form.apiKey };
      }
      return api<Integration>('/integrations', {
        body: {
          systemType: type, integrationName: form.name, environment: form.environment, configuration, credentials,
          syncFrequencyMinutes: type === 'GENERIC_REST' && form.syncFrequency ? Number(form.syncFrequency) : undefined,
        },
      });
    },
    onSuccess: (integration) => {
      void queryClient.invalidateQueries({ queryKey: ['integrations'] });
      navigate(`/integrations/${integration.id}`);
    },
  });

  function submit(event: FormEvent) {
    event.preventDefault();
    create.mutate();
  }

  const selected = TYPES.find((t) => t.value === type)!;
  return (
    <div className="stack">
      <PageHeader title="Integrations" subtitle="Connect your ERP, accounting or warehouse systems so orders and invoices move without re-capturing." />
      <Panel flush>
        {integrations.isPending ? <Loading /> : integrations.error ? <div className="body"><ErrorNotice error={integrations.error} /></div>
          : integrations.data!.length === 0 ? <Empty title="No integrations yet">Add one below to import orders or export invoices.</Empty> : (
            <table className="grid">
              <thead><tr><th>Name</th><th>Type</th><th>Environment</th><th>Last run</th><th>Status</th></tr></thead>
              <tbody>
                {integrations.data!.map((i) => (
                  <tr key={i.id} className="clickable" onClick={() => navigate(`/integrations/${i.id}`)}>
                    <td><Link to={`/integrations/${i.id}`}>{i.integrationName}</Link></td>
                    <td>{TYPES.find((t) => t.value === i.systemType)?.label ?? i.systemType}</td>
                    <td>{humanise(i.environment)}</td>
                    <td>{i.lastRunAt ? <>{dateTime(i.lastRunAt)} <span className="muted small">{humanise(i.lastRunStatus)}</span></> : 'Never'}</td>
                    <td><StatusChip status={i.status} /></td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
      </Panel>

      <Panel title="Add an integration">
        <form className="form" onSubmit={submit}>
          <ErrorNotice error={create.error} />
          <div className="form-row">
            <Field label="Connection type" htmlFor="type" hint={selected.hint}>
              <select id="type" value={type} onChange={(e) => setType(e.target.value as SystemType)}>
                {TYPES.map((t) => <option key={t.value} value={t.value} disabled={!t.available}>{t.label}{t.available ? '' : ' (coming soon)'}</option>)}
              </select>
            </Field>
            <Field label="Name" htmlFor="name" hint="e.g. Sage payables export">
              <input id="name" type="text" required maxLength={255} value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} />
            </Field>
            <Field label="Environment" htmlFor="env">
              <select id="env" value={form.environment} onChange={(e) => setForm({ ...form, environment: e.target.value })}>
                <option value="PRODUCTION">Production</option><option value="SANDBOX">Sandbox</option><option value="TEST">Test</option>
              </select>
            </Field>
          </div>
          {type === 'CSV_FILE' && (
            <div className="form-row">
              <Field label="Column separator" htmlFor="delimiter">
                <select id="delimiter" value={form.delimiter} onChange={(e) => setForm({ ...form, delimiter: e.target.value })}>
                  <option value=",">Comma (,)</option><option value=";">Semicolon (;)</option><option value="|">Pipe (|)</option>
                </select>
              </Field>
            </div>
          )}
          {type === 'GENERIC_REST' && (
            <>
              <div className="form-row">
                <Field label="Base URL" htmlFor="baseUrl" hint="Must use https">
                  <input id="baseUrl" type="url" required placeholder="https://erp.example.co.za/api" value={form.baseUrl} onChange={(e) => setForm({ ...form, baseUrl: e.target.value })} />
                </Field>
                <Field label="Purchase orders path" htmlFor="poPath"><input id="poPath" type="text" value={form.purchaseOrdersPath} onChange={(e) => setForm({ ...form, purchaseOrdersPath: e.target.value })} /></Field>
                <Field label="Health check path" htmlFor="healthPath"><input id="healthPath" type="text" value={form.healthPath} onChange={(e) => setForm({ ...form, healthPath: e.target.value })} /></Field>
              </div>
              <div className="form-row">
                <Field label="API key header" htmlFor="keyHeader"><input id="keyHeader" type="text" value={form.apiKeyHeader} onChange={(e) => setForm({ ...form, apiKeyHeader: e.target.value })} /></Field>
                <Field label="API key" htmlFor="apiKey" hint="Stored encrypted. It is never shown again.">
                  <input id="apiKey" type="password" autoComplete="off" value={form.apiKey} onChange={(e) => setForm({ ...form, apiKey: e.target.value })} />
                </Field>
                <Field label="Sync every (minutes)" htmlFor="freq" hint="Optional. Leave empty to sync manually; minimum 5.">
                  <input id="freq" type="number" min={5} max={10080} value={form.syncFrequency} onChange={(e) => setForm({ ...form, syncFrequency: e.target.value })} />
                </Field>
              </div>
            </>
          )}
          <label className="check">
            <input type="checkbox" checked={form.autoSubmit} onChange={(e) => setForm({ ...form, autoSubmit: e.target.checked })} />
            <span>Send imported purchase orders to the supplier straight away<br /><span className="muted">Otherwise they arrive as drafts for you to review.</span></span>
          </label>
          <div><button className="btn primary" type="submit" disabled={!form.name.trim() || create.isPending}>Add integration</button></div>
        </form>
      </Panel>
    </div>
  );
}
