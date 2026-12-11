import { useQuery } from '@tanstack/react-query';
import { api } from '../api/client';
import type { Page, Relationship, UUID } from '../api/types';
import { useAuth } from '../auth/AuthContext';

/** The caller's commercial relationships (both directions), shared across pages. */
export function useRelationships() {
  return useQuery({
    queryKey: ['relationships'],
    queryFn: () => api<Page<Relationship>>('/supplier-relationships?size=200'),
    staleTime: 60_000,
  });
}

/** Resolves organisation IDs to display names using relationships and the caller's own organisation. */
export function useOrgNames(): (id: UUID | undefined) => string {
  const { me } = useAuth();
  const { data } = useRelationships();
  const names = new Map<UUID, string>();
  if (me) names.set(me.organisation.id, me.organisation.name);
  for (const relationship of data?.content ?? []) {
    if (relationship.customerName) names.set(relationship.customerTenantId, relationship.customerName);
    if (relationship.supplierName) names.set(relationship.supplierTenantId, relationship.supplierName);
  }
  return (id) => (id ? names.get(id) ?? `Organisation ${id.slice(0, 8)}` : '—');
}
