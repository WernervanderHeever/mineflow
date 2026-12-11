import { render, screen } from '@testing-library/react';
import { Lifecycle, orderStages } from './Lifecycle';
import type { Delivery, Invoice } from '../api/types';

const stateOf = (stages: ReturnType<typeof orderStages>, key: string) => stages.find((s) => s.key === key)?.state;

describe('orderStages', () => {
  it('marks a submitted order as waiting on the supplier, not the buyer', () => {
    expect(stateOf(orderStages({ status: 'SUBMITTED', viewer: 'supplier' }), 'confirmed')).toBe('waiting');
    expect(stateOf(orderStages({ status: 'SUBMITTED', viewer: 'buyer' }), 'confirmed')).toBe('current');
  });

  it('asks the buyer to receive goods once a delivery is dispatched', () => {
    const deliveries = [{ status: 'DISPATCHED', dispatchedAt: '2026-12-10T08:00:00Z' } as Delivery];
    const stages = orderStages({ status: 'ACKNOWLEDGED', viewer: 'buyer', deliveries });
    expect(stateOf(stages, 'shipped')).toBe('done');
    expect(stateOf(stages, 'received')).toBe('waiting');
  });

  it('shows a discrepancy as a stopped matching stage', () => {
    const invoices = [{ status: 'DISCREPANCY', invoiceDate: '2026-12-16' } as Invoice];
    const stages = orderStages({ status: 'PARTIALLY_RECEIVED', viewer: 'buyer', invoices });
    expect(stateOf(stages, 'invoiced')).toBe('done');
    expect(stateOf(stages, 'matched')).toBe('blocked');
  });

  it('ignores rejected invoices and asks the supplier to invoice again', () => {
    const invoices = [{ status: 'REJECTED' } as Invoice];
    expect(stateOf(orderStages({ status: 'FULLY_RECEIVED', viewer: 'supplier', invoices }), 'invoiced')).toBe('waiting');
  });

  it('stops the track for cancelled orders', () => {
    const stages = orderStages({ status: 'CANCELLED', viewer: 'buyer' });
    expect(stages.at(-1)).toMatchObject({ key: 'cancelled', state: 'blocked' });
    expect(stages.some((s) => s.state === 'waiting')).toBe(false);
  });
});

describe('Lifecycle', () => {
  it('announces the stage waiting on the viewer', () => {
    render(<Lifecycle stages={orderStages({ status: 'SUBMITTED', viewer: 'supplier' })} />);
    expect(screen.getByText('Waiting on you')).toBeInTheDocument();
    expect(screen.getByRole('list', { name: 'Order progress' }).children).toHaveLength(6);
  });
});
