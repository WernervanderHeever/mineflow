const moneyFormatters = new Map<string, Intl.NumberFormat>();

export function money(amount: number | undefined | null, currency = 'ZAR'): string {
  if (amount === undefined || amount === null) return '—';
  let formatter = moneyFormatters.get(currency);
  if (!formatter) {
    formatter = new Intl.NumberFormat('en-ZA', { style: 'currency', currency, minimumFractionDigits: 2 });
    moneyFormatters.set(currency, formatter);
  }
  return formatter.format(amount);
}

const quantityFormatter = new Intl.NumberFormat('en-ZA', { maximumFractionDigits: 4 });

export function qty(value: number | undefined | null): string {
  return value === undefined || value === null ? '—' : quantityFormatter.format(value);
}

const dateFormatter = new Intl.DateTimeFormat('en-ZA', { day: 'numeric', month: 'short', year: 'numeric' });
const dateTimeFormatter = new Intl.DateTimeFormat('en-ZA', {
  day: 'numeric', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit',
});

export function date(value: string | undefined | null): string {
  if (!value) return '—';
  // LocalDate values ("2026-12-08") are calendar dates, not instants: format without timezone shifts.
  if (/^\d{4}-\d{2}-\d{2}$/.test(value)) {
    const [y, m, d] = value.split('-').map(Number);
    return dateFormatter.format(new Date(y, m - 1, d));
  }
  return dateFormatter.format(new Date(value));
}

export function dateTime(value: string | undefined | null): string {
  return value ? dateTimeFormatter.format(new Date(value)) : '—';
}

/** "PARTIALLY_RECEIVED" -> "Partially received" */
export function humanise(value: string | undefined | null): string {
  if (!value) return '';
  const text = value.replace(/_/g, ' ').toLowerCase();
  return text.charAt(0).toUpperCase() + text.slice(1);
}

export function today(): string {
  const now = new Date();
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`;
}

/** Line arithmetic mirroring the backend (scale 4, half-up) so previews match what will be stored. */
export function lineAmounts(quantity: number, unitPrice: number, taxRate: number) {
  const round4 = (n: number) => Math.round((n + Number.EPSILON) * 10000) / 10000;
  const net = round4(quantity * unitPrice);
  const tax = round4((net * taxRate) / 100);
  return { net, tax, gross: round4(net + tax) };
}
