import { useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api/client';
import type { OrganisationType } from '../api/types';
import { ErrorNotice, Field } from '../components/ui';
import { AuthLayout } from './AuthLayout';

const TYPES: { value: OrganisationType; label: string; hint: string }[] = [
  { value: 'MINING_OPERATOR', label: 'Mining operator', hint: 'You issue purchase orders and receive goods.' },
  { value: 'SUPPLIER', label: 'Supplier', hint: 'You fulfil purchase orders and invoice mining operators.' },
  { value: 'LOGISTICS_PROVIDER', label: 'Logistics provider', hint: 'You transport and deliver goods.' },
  { value: 'MINING_CONTRACTOR', label: 'Mining contractor', hint: 'You both buy from suppliers and supply operators.' },
];

export function RegisterPage() {
  const [form, setForm] = useState({
    name: '', organisationType: 'MINING_OPERATOR' as OrganisationType, registrationNumber: '',
    firstName: '', lastName: '', email: '', password: '',
  });
  const [error, setError] = useState<unknown>(null);
  const [busy, setBusy] = useState(false);
  const [done, setDone] = useState(false);
  const set = (key: keyof typeof form) => (e: { target: { value: string } }) =>
    setForm((current) => ({ ...current, [key]: e.target.value }));

  async function submit(event: FormEvent) {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      await api('/tenants', {
        anonymous: true,
        body: {
          name: form.name,
          organisationType: form.organisationType,
          registrationNumber: form.registrationNumber || undefined,
          admin: { email: form.email, password: form.password, firstName: form.firstName, lastName: form.lastName },
        },
      });
      setDone(true);
    } catch (e) {
      setError(e);
    } finally {
      setBusy(false);
    }
  }

  if (done) {
    return (
      <AuthLayout>
        <h1>Registration received</h1>
        <div className="notice success">
          {form.name} is registered and waiting for approval. A MineFlow administrator checks every new
          organisation before it can trade. You can sign in with {form.email} once it has been approved.
        </div>
        <Link className="btn" to="/login">Go to sign in</Link>
      </AuthLayout>
    );
  }

  const selectedType = TYPES.find((type) => type.value === form.organisationType);
  return (
    <AuthLayout>
      <div>
        <h1>Register your organisation</h1>
        <p className="muted" style={{ marginTop: '0.4rem' }}>You will be the first administrator and can invite colleagues afterwards.</p>
      </div>
      <form className="form" onSubmit={submit}>
        <ErrorNotice error={error} />
        <Field label="Organisation name" htmlFor="name">
          <input id="name" type="text" required maxLength={255} value={form.name} onChange={set('name')} />
        </Field>
        <div className="form-row">
          <Field label="Organisation type" htmlFor="type" hint={selectedType?.hint}>
            <select id="type" value={form.organisationType} onChange={set('organisationType')}>
              {TYPES.map((type) => <option key={type.value} value={type.value}>{type.label}</option>)}
            </select>
          </Field>
          <Field label="Company registration number" htmlFor="reg" hint="Optional, e.g. 2015/123456/07">
            <input id="reg" type="text" maxLength={100} value={form.registrationNumber} onChange={set('registrationNumber')} />
          </Field>
        </div>
        <div className="form-row">
          <Field label="First name" htmlFor="first">
            <input id="first" type="text" required maxLength={100} value={form.firstName} onChange={set('firstName')} />
          </Field>
          <Field label="Last name" htmlFor="last">
            <input id="last" type="text" required maxLength={100} value={form.lastName} onChange={set('lastName')} />
          </Field>
        </div>
        <Field label="Work email" htmlFor="email">
          <input id="email" type="email" required autoComplete="username" value={form.email} onChange={set('email')} />
        </Field>
        <Field label="Password" htmlFor="password" hint="At least 12 characters.">
          <input id="password" type="password" required minLength={12} maxLength={128} autoComplete="new-password"
            value={form.password} onChange={set('password')} />
        </Field>
        <button className="btn primary" type="submit" disabled={busy}>{busy ? 'Registering…' : 'Register organisation'}</button>
      </form>
      <p className="small muted">Already registered? <Link to="/login">Sign in</Link></p>
    </AuthLayout>
  );
}
