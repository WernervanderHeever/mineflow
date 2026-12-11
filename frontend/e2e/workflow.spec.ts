import { expect, test, type Browser, type Page } from '@playwright/test';

/**
 * The specification's MVP workflow (section 17.4) performed through the web app by three people in
 * separate browser sessions: a platform administrator, a mining operator and a supplier.
 */
const ADMIN_EMAIL = process.env.E2E_ADMIN_EMAIL ?? 'admin@mineflow.local';
const ADMIN_PASSWORD = process.env.E2E_ADMIN_PASSWORD ?? 'ChangeMe-Admin-2026!';
const PASSWORD = 'E2e-Password-2026!';
const run = Date.now().toString(36);

const operator = { name: `Rand Platinum ${run}`, email: `buyer-${run}@example.test` };
const supplier = { name: `Highveld Bearings ${run}`, email: `sales-${run}@example.test` };
const supplierCode = `VEND-${run}`.toUpperCase();
const orderNumber = `PO-${run}`.toUpperCase();
const invoiceNumber = `INV-${run}`.toUpperCase();

async function session(browser: Browser, email: string, password: string): Promise<Page> {
  const page = await (await browser.newContext()).newPage();
  await page.goto('/login');
  await page.getByLabel('Email').fill(email);
  await page.getByLabel('Password').fill(password);
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page.getByRole('heading', { level: 1 })).toContainText('Good day');
  return page;
}

async function register(page: Page, org: { name: string; email: string }, type: string) {
  await page.goto('/register');
  await page.getByLabel('Organisation name').fill(org.name);
  await page.getByLabel('Organisation type').selectOption(type);
  await page.getByLabel('First name').fill('Test');
  await page.getByLabel('Last name').fill('Person');
  await page.getByLabel('Work email').fill(org.email);
  await page.getByLabel('Password').fill(PASSWORD);
  await page.getByRole('button', { name: 'Register organisation' }).click();
  await expect(page.getByRole('heading', { name: 'Registration received' })).toBeVisible();
}

const headerChip = (page: Page) => page.locator('h1 .chip');

test('purchase order to approved invoice across two organisations', async ({ browser, page }) => {
  // 1-2. Both organisations register themselves and wait for approval.
  await register(page, operator, 'MINING_OPERATOR');
  await register(page, supplier, 'SUPPLIER');

  // A platform administrator approves them.
  const admin = await session(browser, ADMIN_EMAIL, ADMIN_PASSWORD);
  await admin.goto('/platform/organisations');
  await admin.getByRole('button', { name: `Approve ${operator.name}` }).click();
  await admin.getByRole('button', { name: `Approve ${supplier.name}` }).click();
  await expect(admin.getByRole('button', { name: `Approve ${supplier.name}` })).toHaveCount(0);

  // 3. The operator invites the supplier; the supplier accepts.
  const buyer = await session(browser, operator.email, PASSWORD);
  await buyer.goto('/relationships');
  await buyer.getByLabel('Supplier', { exact: true }).selectOption({ label: `${supplier.name} (Supplier)` });
  await buyer.getByLabel('Your vendor code').fill(supplierCode);
  await buyer.getByRole('button', { name: 'Send invitation' }).click();
  await expect(buyer.getByText('Invitation sent')).toBeVisible();

  const seller = await session(browser, supplier.email, PASSWORD);
  await seller.goto('/relationships');
  await seller.getByRole('button', { name: 'Accept' }).click();
  await expect(seller.getByRole('row', { name: new RegExp(operator.name) }).locator('.chip')).toHaveText('Active');

  // 4-5. The operator creates and sends a purchase order: 20 bearings at R1 250 + 15% VAT.
  await buyer.goto('/purchase-orders/new');
  await buyer.getByLabel('Supplier', { exact: true }).selectOption({ label: `${supplier.name} (${supplierCode})` });
  await buyer.getByLabel('Order number').fill(orderNumber);
  await buyer.getByLabel('Line 1 item code').fill('BRG-001');
  await buyer.getByLabel('Line 1 description').fill('Industrial bearing');
  await buyer.getByLabel('Line 1 quantity').fill('20');
  await buyer.getByLabel('Line 1 unit price').fill('1250');
  await expect(buyer.locator('tfoot')).toContainText(/28\s750[,.]00/);
  await buyer.getByRole('button', { name: 'Save and send to supplier' }).click();
  await expect(buyer.getByRole('heading', { level: 1 })).toContainText(orderNumber);
  await expect(headerChip(buyer)).toHaveText('Awaiting confirmation');

  // 6. The supplier confirms the order.
  await seller.goto('/purchase-orders');
  await seller.getByRole('link', { name: orderNumber }).click();
  await expect(seller.getByText('Waiting on you')).toBeVisible();
  await seller.getByRole('button', { name: 'Accept order' }).click();
  await expect(headerChip(seller)).toHaveText('Confirmed');

  // 7-8. The supplier schedules and dispatches a delivery.
  await seller.getByRole('link', { name: 'Schedule delivery' }).click();
  await seller.getByRole('button', { name: 'Schedule delivery' }).click();
  await expect(headerChip(seller)).toHaveText('Planned');
  await seller.getByRole('button', { name: 'Mark as dispatched' }).click();
  await expect(headerChip(seller)).toHaveText('Dispatched');

  // 9. The operator records the goods received against the delivery.
  await buyer.reload();
  await buyer.getByRole('link', { name: 'Record goods received' }).click();
  await buyer.getByLabel('Delivery').selectOption({ index: 1 });
  await expect(buyer.getByLabel('Accepted quantity for BRG-001')).toHaveValue('20');
  await buyer.getByRole('button', { name: 'Record goods received' }).click();
  await expect(headerChip(buyer)).toHaveText('Fully received');

  // 10-11. The supplier invoices; MineFlow matches it automatically.
  await seller.goto('/purchase-orders');
  await seller.getByRole('link', { name: orderNumber }).click();
  await seller.getByRole('link', { name: 'Submit invoice' }).click();
  await seller.getByLabel('Invoice number').fill(invoiceNumber);
  await seller.getByRole('button', { name: 'Submit invoice' }).click();
  await expect(seller.getByRole('heading', { level: 1 })).toContainText(invoiceNumber);
  await expect(headerChip(seller)).toHaveText('Matched', { timeout: 45_000 });

  // 12. The operator's finance user approves the matched invoice.
  await buyer.goto('/invoices');
  await buyer.getByRole('link', { name: invoiceNumber }).click();
  await expect(buyer.getByRole('heading', { name: 'Matched against the order and goods received' })).toBeVisible();
  await buyer.getByLabel('Decision note').fill('Matched order and receipt.');
  await buyer.getByRole('button', { name: 'Approve invoice' }).click();
  await expect(headerChip(buyer)).toHaveText('Approved');

  // 13. The order's progress track is complete and the audit history records it.
  await buyer.goto('/purchase-orders');
  await buyer.getByRole('link', { name: orderNumber }).click();
  await expect(buyer.getByRole('list', { name: 'Order progress' }).locator('li.done')).toHaveCount(6);
  await buyer.goto('/audit?entityType=PurchaseOrder');
  await expect(buyer.getByRole('cell', { name: 'Purchase order submitted' }).first()).toBeVisible();
});
