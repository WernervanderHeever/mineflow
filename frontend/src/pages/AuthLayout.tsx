import type { ReactNode } from 'react';
import { Lifecycle } from '../components/Lifecycle';
import { Logo } from '../components/Layout';

const DEMO_STAGES = [
  { key: 'ordered', label: 'Ordered', state: 'done' as const },
  { key: 'confirmed', label: 'Confirmed', state: 'done' as const },
  { key: 'shipped', label: 'Shipped', state: 'done' as const },
  { key: 'received', label: 'Received', state: 'done' as const },
  { key: 'invoiced', label: 'Invoiced', state: 'todo' as const },
  { key: 'matched', label: 'Matched', state: 'todo' as const },
];

export function AuthLayout({ children }: { children: ReactNode }) {
  return (
    <div className="auth">
      <aside className="auth-aside">
        <div className="brand"><Logo size={30} /> MineFlow</div>
        <div className="stack">
          <p className="tagline">Every order, from purchase to payment, in one place.</p>
          <p style={{ maxWidth: '46ch' }}>
            Mining operators and their suppliers exchange orders, deliveries, receipts and invoices through MineFlow,
            alongside the ERP and accounting systems they already use.
          </p>
        </div>
        <Lifecycle stages={DEMO_STAGES} />
      </aside>
      <main className="auth-main">{children}</main>
    </div>
  );
}
