import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { api, refreshSession, session } from '../api/client';
import type { AuthTokens, Me, OrganisationType, Role, UUID } from '../api/types';

interface AuthState {
  status: 'loading' | 'signed-out' | 'signed-in';
  me: Me | null;
  signIn: (email: string, password: string, tenantId?: UUID) => Promise<void>;
  signOut: () => Promise<void>;
}

const AuthContext = createContext<AuthState | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient();
  const [status, setStatus] = useState<AuthState['status']>('loading');
  const [me, setMe] = useState<Me | null>(null);

  const loadMe = useCallback(async () => {
    const profile = await api<Me>('/auth/me');
    setMe(profile);
    setStatus('signed-in');
  }, []);

  useEffect(() => {
    session.onExpired(() => {
      setMe(null);
      setStatus('signed-out');
      queryClient.clear();
    });
    (async () => {
      if (session.refreshToken() && (await refreshSession())) {
        try {
          await loadMe();
          return;
        } catch {
          session.clear();
        }
      }
      setStatus('signed-out');
    })();
  }, [loadMe, queryClient]);

  const signIn = useCallback(async (email: string, password: string, tenantId?: UUID) => {
    const tokens = await api<AuthTokens>('/auth/login', {
      body: { email, password, tenantId: tenantId || undefined },
      anonymous: true,
    });
    session.set(tokens);
    queryClient.clear();
    await loadMe();
  }, [loadMe, queryClient]);

  const signOut = useCallback(async () => {
    const refreshToken = session.refreshToken();
    if (refreshToken) {
      await api('/auth/logout', { body: { refreshToken }, anonymous: true }).catch(() => undefined);
    }
    session.clear();
    queryClient.clear();
    setMe(null);
    setStatus('signed-out');
  }, [queryClient]);

  const value = useMemo(() => ({ status, me, signIn, signOut }), [status, me, signIn, signOut]);
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthState {
  const context = useContext(AuthContext);
  if (!context) throw new Error('useAuth must be used inside AuthProvider');
  return context;
}

const BUYER_TYPES: OrganisationType[] = ['MINING_OPERATOR', 'MINING_CONTRACTOR'];
const SUPPLIER_TYPES: OrganisationType[] = ['SUPPLIER', 'LOGISTICS_PROVIDER', 'MINING_CONTRACTOR'];

/** Role and organisation-type checks for showing UI. The backend remains the authority. */
export function usePermissions() {
  const { me } = useAuth();
  return useMemo(() => {
    const roles = new Set<Role>(me?.roles ?? []);
    const type = me?.organisation.organisationType;
    const can = (...candidates: Role[]) => candidates.some((role) => roles.has(role));
    return {
      tenantId: me?.organisation.id,
      can,
      isBuyer: type !== undefined && BUYER_TYPES.includes(type),
      isSupplier: type !== undefined && SUPPLIER_TYPES.includes(type),
      isPlatform: roles.has('PLATFORM_ADMIN'),
      canBuy: can('ORG_ADMIN', 'PROCUREMENT_MANAGER', 'PROCUREMENT_OFFICER'),
      canManageOrders: can('ORG_ADMIN', 'PROCUREMENT_MANAGER'),
      canReceive: can('WAREHOUSE_MANAGER', 'ORG_ADMIN'),
      canFinance: can('FINANCE_MANAGER', 'FINANCE_OFFICER', 'ORG_ADMIN'),
      canSupply: can('SUPPLIER_ADMIN', 'SUPPLIER_OPERATOR'),
      canAdmin: can('ORG_ADMIN', 'SUPPLIER_ADMIN'),
      canAudit: can('AUDITOR', 'ORG_ADMIN', 'SUPPLIER_ADMIN', 'PROCUREMENT_MANAGER', 'FINANCE_MANAGER', 'PLATFORM_ADMIN'),
    };
  }, [me]);
}
