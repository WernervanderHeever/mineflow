import { useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api } from '../api/client';
import type { OrganisationType, Role, TenantUser } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { ErrorNotice, Field, Loading, PageHeader, Panel, StatusChip } from '../components/ui';
import { humanise } from '../lib/format';

// Mirrors Role.assignableFor on the backend, which remains the authority.
const ASSIGNABLE: Record<OrganisationType, Role[]> = {
  MINING_OPERATOR: ['ORG_ADMIN', 'PROCUREMENT_MANAGER', 'PROCUREMENT_OFFICER', 'WAREHOUSE_MANAGER', 'FINANCE_MANAGER', 'FINANCE_OFFICER', 'AUDITOR'],
  SUPPLIER: ['SUPPLIER_ADMIN', 'SUPPLIER_OPERATOR', 'FINANCE_MANAGER', 'FINANCE_OFFICER', 'AUDITOR'],
  LOGISTICS_PROVIDER: ['SUPPLIER_ADMIN', 'SUPPLIER_OPERATOR', 'FINANCE_MANAGER', 'FINANCE_OFFICER', 'AUDITOR'],
  MINING_CONTRACTOR: ['ORG_ADMIN', 'PROCUREMENT_MANAGER', 'PROCUREMENT_OFFICER', 'SUPPLIER_ADMIN', 'SUPPLIER_OPERATOR', 'WAREHOUSE_MANAGER', 'FINANCE_MANAGER', 'FINANCE_OFFICER', 'AUDITOR'],
  PLATFORM: ['PLATFORM_ADMIN', 'AUDITOR'],
};

const ROLE_HINTS: Partial<Record<Role, string>> = {
  ORG_ADMIN: 'Manages the organisation, people and integrations',
  PROCUREMENT_MANAGER: 'Creates, cancels and closes purchase orders',
  PROCUREMENT_OFFICER: 'Creates and submits purchase orders',
  WAREHOUSE_MANAGER: 'Records goods received',
  FINANCE_MANAGER: 'Approves invoices and sets matching rules',
  FINANCE_OFFICER: 'Reviews and resolves invoice discrepancies',
  AUDITOR: 'Read-only access to records and audit history',
  SUPPLIER_ADMIN: 'Manages the supplier account, people and customers',
  SUPPLIER_OPERATOR: 'Confirms orders, schedules deliveries and invoices',
};

export function UsersPage() {
  const { me } = useAuth();
  const tenantId = me!.organisation.id;
  const queryClient = useQueryClient();
  const users = useQuery({ queryKey: ['users', tenantId], queryFn: () => api<TenantUser[]>(`/tenants/${tenantId}/users`) });
  const [form, setForm] = useState({ email: '', firstName: '', lastName: '', password: '', roles: [] as Role[] });

  const refresh = () => void queryClient.invalidateQueries({ queryKey: ['users', tenantId] });
  const add = useMutation({
    mutationFn: () => api(`/tenants/${tenantId}/users`, {
      body: { ...form, password: form.password || undefined },
    }),
    onSuccess: () => { setForm({ email: '', firstName: '', lastName: '', password: '', roles: [] }); refresh(); },
  });
  const suspend = useMutation({
    mutationFn: (userId: string) => api(`/tenants/${tenantId}/users/${userId}/suspend`, { method: 'POST' }),
    onSuccess: refresh,
  });

  const toggleRole = (role: Role) => setForm((f) => ({
    ...f, roles: f.roles.includes(role) ? f.roles.filter((r) => r !== role) : [...f.roles, role],
  }));

  function submit(event: FormEvent) {
    event.preventDefault();
    add.mutate();
  }

  return (
    <div className="stack">
      <PageHeader title="People" subtitle={`Who can sign in to ${me!.organisation.name}, and what they can do.`} />
      <ErrorNotice error={suspend.error} />
      <Panel flush>
        {users.isPending ? <Loading /> : users.error ? <div className="body"><ErrorNotice error={users.error} /></div> : (
          <table className="grid">
            <thead><tr><th>Name</th><th>Email</th><th>Roles</th><th>Status</th><th /></tr></thead>
            <tbody>
              {users.data!.map((u) => {
                const suspended = u.roles.length === 0 && u.suspendedRoles.length > 0;
                return (
                  <tr key={u.userId}>
                    <td>{u.firstName} {u.lastName}{u.userId === me!.userId && <span className="muted small"> (you)</span>}</td>
                    <td>{u.email}</td>
                    <td>{(suspended ? u.suspendedRoles : u.roles).map(humanise).join(', ')}</td>
                    <td><StatusChip status={suspended ? 'SUSPENDED' : 'ACTIVE'} /></td>
                    <td className="num">
                      {!suspended && u.userId !== me!.userId && (
                        <button className="btn small danger" onClick={() => suspend.mutate(u.userId)}>Suspend</button>
                      )}
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        )}
      </Panel>

      <Panel title="Add a person">
        <form className="form" onSubmit={submit}>
          <ErrorNotice error={add.error} />
          <div className="form-row">
            <Field label="Work email" htmlFor="email" hint="If they already use MineFlow elsewhere, they keep their existing password.">
              <input id="email" type="email" required value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} />
            </Field>
            <Field label="First name" htmlFor="first"><input id="first" type="text" maxLength={100} value={form.firstName} onChange={(e) => setForm({ ...form, firstName: e.target.value })} /></Field>
            <Field label="Last name" htmlFor="last"><input id="last" type="text" maxLength={100} value={form.lastName} onChange={(e) => setForm({ ...form, lastName: e.target.value })} /></Field>
            <Field label="Initial password" htmlFor="pw" hint="At least 12 characters. Share it securely.">
              <input id="pw" type="password" autoComplete="new-password" minLength={12} maxLength={128} value={form.password} onChange={(e) => setForm({ ...form, password: e.target.value })} />
            </Field>
          </div>
          <fieldset style={{ border: 0, padding: 0, margin: 0 }}>
            <legend className="label" style={{ fontWeight: 600, fontSize: 'var(--t-sm)', marginBottom: '0.5rem' }}>Roles</legend>
            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(260px, 1fr))', gap: '0.6rem' }}>
              {ASSIGNABLE[me!.organisation.organisationType].map((role) => (
                <label key={role} className="check">
                  <input type="checkbox" checked={form.roles.includes(role)} onChange={() => toggleRole(role)} />
                  <span><strong>{humanise(role)}</strong><br /><span className="muted">{ROLE_HINTS[role]}</span></span>
                </label>
              ))}
            </div>
          </fieldset>
          <div><button className="btn primary" type="submit" disabled={!form.email || form.roles.length === 0 || add.isPending}>Add person</button></div>
        </form>
      </Panel>
    </div>
  );
}
