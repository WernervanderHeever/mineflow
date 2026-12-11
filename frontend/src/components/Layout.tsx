import { useState } from 'react';
import { NavLink, Outlet, useLocation } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { api } from '../api/client';
import type { Page, Notification } from '../api/types';
import { useAuth, usePermissions } from '../auth/AuthContext';
import { humanise } from '../lib/format';

export function Logo({ size = 26 }: { size?: number }) {
  return (
    <svg width={size} height={size} viewBox="0 0 32 32" aria-hidden="true">
      <rect width="32" height="32" rx="6" fill="#2c3a48" />
      <path d="M7 23V9l9 8 9-8v14" fill="none" stroke="#E8A317" strokeWidth="3" strokeLinejoin="round" />
    </svg>
  );
}

interface NavItem { to: string; label: string; show: boolean }

export function Layout() {
  const { me, signOut } = useAuth();
  const p = usePermissions();
  const [menuOpen, setMenuOpen] = useState(false);
  const location = useLocation();
  const unread = useQuery({
    queryKey: ['notifications', 'unread-count'],
    queryFn: () => api<Page<Notification>>('/notifications?unreadOnly=true&size=1'),
    refetchInterval: 30_000,
  });

  const work: NavItem[] = [
    { to: '/', label: 'Overview', show: true },
    { to: '/purchase-orders', label: 'Purchase orders', show: p.isBuyer || p.isSupplier },
    { to: '/deliveries', label: 'Deliveries', show: p.isBuyer || p.isSupplier },
    { to: '/goods-received', label: 'Goods received', show: p.isBuyer || p.isSupplier },
    { to: '/invoices', label: 'Invoices', show: p.isBuyer || p.isSupplier },
    { to: '/exceptions', label: 'Invoice discrepancies', show: p.isBuyer && p.canFinance },
  ];
  const organisation: NavItem[] = [
    { to: '/relationships', label: p.isBuyer ? 'Suppliers' : 'Customers', show: p.isBuyer || p.isSupplier },
    { to: '/integrations', label: 'Integrations', show: p.canAdmin },
    { to: '/users', label: 'People', show: p.canAdmin || p.isPlatform },
    { to: '/settings', label: 'Matching rules', show: p.isBuyer && p.can('FINANCE_MANAGER', 'ORG_ADMIN') },
    { to: '/audit', label: 'Audit history', show: p.canAudit },
  ];
  const platform: NavItem[] = [{ to: '/platform/organisations', label: 'Organisations', show: p.isPlatform }];

  const group = (title: string, items: NavItem[]) => {
    const visible = items.filter((item) => item.show);
    if (visible.length === 0) return null;
    return (
      <div className="nav-group">
        <div className="nav-group-title">{title}</div>
        {visible.map((item) => (
          <NavLink key={item.to} to={item.to} end={item.to === '/'} onClick={() => setMenuOpen(false)}>
            {item.label}
          </NavLink>
        ))}
      </div>
    );
  };

  const unreadCount = unread.data?.totalElements ?? 0;

  return (
    <div className={`shell${menuOpen ? ' menu-open' : ''}`}>
      <aside className="sidebar" aria-label="Main navigation">
        <NavLink to="/" className="brand"><Logo /> MineFlow</NavLink>
        {me && (
          <div className="org-badge">
            <strong>{me.organisation.name}</strong>
            {humanise(me.organisation.organisationType)}
          </div>
        )}
        <nav className="nav">
          {group('Work', work)}
          {group('Organisation', organisation)}
          {group('Platform', platform)}
        </nav>
        {me && (
          <div className="sidebar-footer">
            <div>{me.firstName} {me.lastName}</div>
            <div className="small">{me.roles.map(humanise).join(', ')}</div>
            <button type="button" onClick={() => void signOut()}>Sign out</button>
          </div>
        )}
      </aside>
      <div className="main">
        <div className="topbar">
          <button type="button" className="btn small menu-toggle" aria-expanded={menuOpen}
            onClick={() => setMenuOpen((open) => !open)}>Menu</button>
          <NavLink to="/notifications" className="bell" aria-label={`Notifications, ${unreadCount} unread`}>
            Notifications {unreadCount > 0 && <span className="badge">{unreadCount}</span>}
          </NavLink>
        </div>
        <main className="content" key={location.pathname}>
          <Outlet />
        </main>
      </div>
    </div>
  );
}
