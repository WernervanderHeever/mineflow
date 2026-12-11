import type { ReactNode } from 'react';
import { Navigate, Route, Routes, useLocation } from 'react-router-dom';
import { useAuth } from './auth/AuthContext';
import { Layout } from './components/Layout';
import { Loading } from './components/ui';
import { LoginPage } from './pages/LoginPage';
import { RegisterPage } from './pages/RegisterPage';
import { DashboardPage } from './pages/DashboardPage';
import { PurchaseOrdersPage } from './pages/PurchaseOrdersPage';
import { PurchaseOrderNewPage } from './pages/PurchaseOrderNewPage';
import { PurchaseOrderDetailPage } from './pages/PurchaseOrderDetailPage';
import { DeliveriesPage } from './pages/DeliveriesPage';
import { DeliveryNewPage } from './pages/DeliveryNewPage';
import { DeliveryDetailPage } from './pages/DeliveryDetailPage';
import { GoodsReceivedPage } from './pages/GoodsReceivedPage';
import { GoodsReceivedNewPage } from './pages/GoodsReceivedNewPage';
import { InvoicesPage } from './pages/InvoicesPage';
import { InvoiceNewPage } from './pages/InvoiceNewPage';
import { InvoiceDetailPage } from './pages/InvoiceDetailPage';
import { ExceptionsPage, ReconciliationRedirect } from './pages/ExceptionsPage';
import { RelationshipsPage } from './pages/RelationshipsPage';
import { UsersPage } from './pages/UsersPage';
import { IntegrationsPage } from './pages/IntegrationsPage';
import { IntegrationDetailPage } from './pages/IntegrationDetailPage';
import { NotificationsPage } from './pages/NotificationsPage';
import { AuditPage } from './pages/AuditPage';
import { OrganisationsPage } from './pages/OrganisationsPage';
import { SettingsPage } from './pages/SettingsPage';
import { NotFoundPage } from './pages/NotFoundPage';

function RequireAuth({ children }: { children: ReactNode }) {
  const { status } = useAuth();
  const location = useLocation();
  if (status === 'loading') return <Loading label="Signing you in…" />;
  if (status === 'signed-out') return <Navigate to="/login" replace state={{ from: location.pathname }} />;
  return <>{children}</>;
}

export function App() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route path="/register" element={<RegisterPage />} />
      <Route element={<RequireAuth><Layout /></RequireAuth>}>
        <Route index element={<DashboardPage />} />
        <Route path="purchase-orders" element={<PurchaseOrdersPage />} />
        <Route path="purchase-orders/new" element={<PurchaseOrderNewPage />} />
        <Route path="purchase-orders/:id" element={<PurchaseOrderDetailPage />} />
        <Route path="deliveries" element={<DeliveriesPage />} />
        <Route path="deliveries/new" element={<DeliveryNewPage />} />
        <Route path="deliveries/:id" element={<DeliveryDetailPage />} />
        <Route path="goods-received" element={<GoodsReceivedPage />} />
        <Route path="goods-received/new" element={<GoodsReceivedNewPage />} />
        <Route path="invoices" element={<InvoicesPage />} />
        <Route path="invoices/new" element={<InvoiceNewPage />} />
        <Route path="invoices/:id" element={<InvoiceDetailPage />} />
        <Route path="exceptions" element={<ExceptionsPage />} />
        <Route path="reconciliations/:id" element={<ReconciliationRedirect />} />
        <Route path="relationships" element={<RelationshipsPage />} />
        <Route path="users" element={<UsersPage />} />
        <Route path="integrations" element={<IntegrationsPage />} />
        <Route path="integrations/:id" element={<IntegrationDetailPage />} />
        <Route path="notifications" element={<NotificationsPage />} />
        <Route path="audit" element={<AuditPage />} />
        <Route path="platform/organisations" element={<OrganisationsPage />} />
        <Route path="settings" element={<SettingsPage />} />
        <Route path="*" element={<NotFoundPage />} />
      </Route>
    </Routes>
  );
}
