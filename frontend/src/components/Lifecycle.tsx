import type { Delivery, GoodsReceived, Invoice, PurchaseOrderStatus } from '../api/types';
import { date } from '../lib/format';

export type StageState = 'done' | 'current' | 'waiting' | 'blocked' | 'todo';

export interface Stage {
  key: string;
  label: string;
  state: StageState;
  when?: string;
}

const RECEIVED: PurchaseOrderStatus[] = ['PARTIALLY_RECEIVED', 'FULLY_RECEIVED', 'CLOSED'];
const CONFIRMED: PurchaseOrderStatus[] = ['ACKNOWLEDGED', 'PARTIALLY_CONFIRMED', ...RECEIVED];

/**
 * Works out where a purchase order is in the procure-to-pay flow. "waiting" marks the stage that
 * is waiting on the viewer's organisation, so it can be highlighted in amber.
 */
export function orderStages(input: {
  status: PurchaseOrderStatus;
  createdAt?: string;
  viewer: 'buyer' | 'supplier';
  deliveries?: Delivery[];
  receipts?: GoodsReceived[];
  invoices?: Invoice[];
}): Stage[] {
  const { status, viewer } = input;
  const deliveries = (input.deliveries ?? []).filter((d) => d.status !== 'CANCELLED' && d.status !== 'FAILED');
  const invoices = (input.invoices ?? []).filter((i) => i.status !== 'REJECTED');
  const ended = status === 'REJECTED' || status === 'CANCELLED';
  const shipped = deliveries.some((d) => d.status !== 'PLANNED') || RECEIVED.includes(status);
  const received = RECEIVED.includes(status);
  const matched = invoices.some((i) => ['MATCHED', 'APPROVED', 'EXPORTED'].includes(i.status));
  const approved = invoices.some((i) => i.status === 'APPROVED' || i.status === 'EXPORTED');

  const stages: Stage[] = [
    { key: 'ordered', label: 'Ordered', state: status === 'DRAFT' ? 'current' : 'done', when: input.createdAt },
    {
      key: 'confirmed', label: status === 'REJECTED' ? 'Rejected' : 'Confirmed',
      state: CONFIRMED.includes(status) ? 'done' : status === 'REJECTED' ? 'blocked' : status === 'SUBMITTED' ? (viewer === 'supplier' ? 'waiting' : 'current') : 'todo',
    },
    {
      key: 'shipped', label: 'Shipped',
      state: shipped ? 'done' : CONFIRMED.includes(status) ? (viewer === 'supplier' ? 'waiting' : 'current') : 'todo',
      when: deliveries.find((d) => d.dispatchedAt)?.dispatchedAt,
    },
    {
      key: 'received', label: status === 'PARTIALLY_RECEIVED' ? 'Part received' : 'Received',
      state: status === 'FULLY_RECEIVED' || status === 'CLOSED' ? 'done'
        : status === 'PARTIALLY_RECEIVED' ? (viewer === 'buyer' ? 'waiting' : 'current')
          : shipped ? (viewer === 'buyer' ? 'waiting' : 'current') : 'todo',
      when: input.receipts?.[0]?.receivedAt,
    },
    {
      key: 'invoiced', label: 'Invoiced',
      state: invoices.length > 0 ? 'done' : received ? (viewer === 'supplier' ? 'waiting' : 'current') : 'todo',
      when: invoices[0]?.invoiceDate,
    },
    {
      key: 'matched', label: approved ? 'Approved' : 'Matched',
      state: approved ? 'done'
        : invoices.some((i) => i.status === 'DISCREPANCY') ? 'blocked'
          : matched ? (viewer === 'buyer' ? 'waiting' : 'current') : 'todo',
    },
  ];

  if (status === 'CANCELLED') {
    return stages.map((stage, index) => (index === 0 ? stage : { ...stage, state: 'todo' as const }))
      .concat({ key: 'cancelled', label: 'Cancelled', state: 'blocked' });
  }
  return ended ? stages.map((s) => (s.state === 'waiting' || s.state === 'current' ? { ...s, state: 'todo' as const } : s)) : stages;
}

const STATE_TEXT: Record<StageState, string> = {
  done: 'complete', current: 'in progress', waiting: 'waiting on you', blocked: 'stopped', todo: 'not started',
};

export function Lifecycle({ stages, compact }: { stages: Stage[]; compact?: boolean }) {
  return (
    <ol className={`lifecycle${compact ? ' compact' : ''}`} aria-label="Order progress">
      {stages.map((stage) => (
        <li key={stage.key} className={stage.state === 'todo' ? '' : stage.state} title={`${stage.label}: ${STATE_TEXT[stage.state]}`}>
          {compact ? <span className="visually-hidden">{stage.label}: {STATE_TEXT[stage.state]}</span> : (
            <>
              {stage.label}
              <span className="when">{stage.state === 'waiting' ? 'Waiting on you' : stage.when ? date(stage.when) : ' '}</span>
            </>
          )}
        </li>
      ))}
    </ol>
  );
}
