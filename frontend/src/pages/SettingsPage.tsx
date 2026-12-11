import { useEffect, useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api } from '../api/client';
import type { ToleranceSettings } from '../api/types';
import { ErrorNotice, Field, Loading, PageHeader, Panel } from '../components/ui';

export function SettingsPage() {
  const queryClient = useQueryClient();
  const settings = useQuery({ queryKey: ['reconciliation-settings'], queryFn: () => api<ToleranceSettings>('/reconciliation/settings') });
  const [form, setForm] = useState({ price: '0', quantity: '0', amount: '0', autoApprove: false });
  const [saved, setSaved] = useState(false);

  useEffect(() => {
    if (settings.data) {
      setForm({
        price: String(settings.data.priceTolerancePercent), quantity: String(settings.data.quantityTolerancePercent),
        amount: String(settings.data.amountTolerance), autoApprove: settings.data.autoApproveMatched,
      });
    }
  }, [settings.data]);

  const save = useMutation({
    mutationFn: () => api<ToleranceSettings>('/reconciliation/settings', {
      method: 'PUT',
      body: {
        priceTolerancePercent: Number(form.price), quantityTolerancePercent: Number(form.quantity),
        amountTolerance: Number(form.amount), autoApproveMatched: form.autoApprove,
      },
    }),
    onSuccess: (data) => { queryClient.setQueryData(['reconciliation-settings'], data); setSaved(true); },
  });

  function submit(event: FormEvent) {
    event.preventDefault();
    setSaved(false);
    save.mutate();
  }

  if (settings.isPending) return <Loading />;
  if (settings.error) return <ErrorNotice error={settings.error} />;

  return (
    <>
      <PageHeader title="Matching rules"
        subtitle="How strictly supplier invoices are matched against purchase orders and goods received. The default is exact matching." />
      <Panel>
        <form className="form" onSubmit={submit} style={{ maxWidth: 720 }}>
          <ErrorNotice error={save.error} />
          {saved && <div className="notice success" role="status">Matching rules saved. They apply to invoices matched from now on.</div>}
          <div className="form-row">
            <Field label="Price tolerance (%)" htmlFor="price" hint="How far a unit price may differ from the order.">
              <input id="price" type="number" min={0} max={100} step="0.01" value={form.price} onChange={(e) => setForm({ ...form, price: e.target.value })} />
            </Field>
            <Field label="Quantity tolerance (%)" htmlFor="quantity" hint="How far invoiced quantities may exceed what was received.">
              <input id="quantity" type="number" min={0} max={100} step="0.01" value={form.quantity} onChange={(e) => setForm({ ...form, quantity: e.target.value })} />
            </Field>
            <Field label="Rounding tolerance (amount)" htmlFor="amount" hint="Allowed difference in stated totals, e.g. 0.05 for rounding.">
              <input id="amount" type="number" min={0} step="0.01" value={form.amount} onChange={(e) => setForm({ ...form, amount: e.target.value })} />
            </Field>
          </div>
          <label className="check">
            <input type="checkbox" checked={form.autoApprove} onChange={(e) => setForm({ ...form, autoApprove: e.target.checked })} />
            <span>Approve invoices automatically when every check passes<br />
              <span className="muted">Invoices with any discrepancy always wait for a person. Automatic approvals are recorded in the audit history.</span></span>
          </label>
          <div><button className="btn primary" type="submit" disabled={save.isPending}>Save matching rules</button></div>
        </form>
      </Panel>
    </>
  );
}
