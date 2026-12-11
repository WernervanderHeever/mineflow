import { useRef, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api, download } from '../api/client';
import type { Delivery, DocumentInfo, PurchaseOrder } from '../api/types';
import { usePermissions } from '../auth/AuthContext';
import { ErrorNotice, Facts, Field, Loading, PageHeader, Panel, StatusChip } from '../components/ui';
import { date, dateTime, humanise, qty } from '../lib/format';
import { useOrgNames } from '../lib/useOrgNames';

export function DeliveryDetailPage() {
  const { id } = useParams<{ id: string }>();
  const p = usePermissions();
  const orgName = useOrgNames();
  const queryClient = useQueryClient();
  const fileInput = useRef<HTMLInputElement>(null);
  const [documentType, setDocumentType] = useState<DocumentInfo['documentType']>('PROOF_OF_DELIVERY');
  const [cancelReason, setCancelReason] = useState<string | null>(null);

  const delivery = useQuery({ queryKey: ['delivery', id], queryFn: () => api<Delivery>(`/deliveries/${id}`) });
  const po = useQuery({
    queryKey: ['purchase-order', delivery.data?.purchaseOrderId],
    queryFn: () => api<PurchaseOrder>(`/purchase-orders/${delivery.data!.purchaseOrderId}`),
    enabled: !!delivery.data,
  });
  const documents = useQuery({ queryKey: ['delivery-documents', id], queryFn: () => api<DocumentInfo[]>(`/deliveries/${id}/documents`) });

  const refresh = () => {
    void queryClient.invalidateQueries({ queryKey: ['delivery', id] });
    void queryClient.invalidateQueries({ queryKey: ['deliveries'] });
  };
  const transition = useMutation({
    mutationFn: ({ path, body }: { path: string; body?: unknown }) =>
      api(`/deliveries/${id}/${path}`, body !== undefined ? { body } : { method: 'POST' }),
    onSuccess: () => { setCancelReason(null); refresh(); },
  });
  const upload = useMutation({
    mutationFn: (file: File) => {
      const form = new FormData();
      form.append('file', file);
      return api(`/deliveries/${id}/documents?documentType=${documentType}`, { form });
    },
    onSuccess: () => {
      if (fileInput.current) fileInput.current.value = '';
      void queryClient.invalidateQueries({ queryKey: ['delivery-documents', id] });
    },
  });

  if (delivery.isPending) return <Loading />;
  if (delivery.error) return <ErrorNotice error={delivery.error} />;
  const d = delivery.data;
  const isSupplier = d.supplierTenantId === p.tenantId;
  const lineById = new Map((po.data?.items ?? []).map((line) => [line.id, line]));
  const onTheWay = d.status === 'DISPATCHED' || d.status === 'IN_TRANSIT';

  return (
    <div className="stack">
      <PageHeader back={{ to: '/deliveries', label: 'Deliveries' }}
        title={<>{d.deliveryReference} <StatusChip status={d.status} /></>}
        subtitle={<>For order {po.data ? <Link to={`/purchase-orders/${d.purchaseOrderId}`}>{po.data.orderNumber}</Link> : '…'}, {isSupplier ? `to ${orgName(d.tenantId)}` : `from ${orgName(d.supplierTenantId)}`}</>}
        actions={<>
          {isSupplier && p.canSupply && d.status === 'PLANNED' && (
            <>
              <button className="btn primary" disabled={transition.isPending} onClick={() => transition.mutate({ path: 'dispatch' })}>Mark as dispatched</button>
              <button className="btn danger" onClick={() => setCancelReason('')}>Cancel delivery</button>
            </>
          )}
          {onTheWay && (isSupplier ? p.canSupply : p.canReceive) && (
            <button className="btn primary" disabled={transition.isPending} onClick={() => transition.mutate({ path: 'confirm-delivery', body: {} })}>Confirm delivered</button>
          )}
          {!isSupplier && p.canReceive && po.data && ['ACKNOWLEDGED', 'PARTIALLY_CONFIRMED', 'PARTIALLY_RECEIVED'].includes(po.data.status) && d.status !== 'CANCELLED' && d.status !== 'FAILED' && (
            <Link className="btn" to={`/goods-received/new?po=${d.purchaseOrderId}&delivery=${d.id}`}>Record goods received</Link>
          )}
        </>} />

      <ErrorNotice error={transition.error} />

      {cancelReason !== null && (
        <Panel title="Cancel this delivery">
          <form className="form" onSubmit={(e) => { e.preventDefault(); transition.mutate({ path: 'cancel', body: { reason: cancelReason } }); }}>
            <Field label="Reason" htmlFor="cancelReason">
              <textarea id="cancelReason" required value={cancelReason} onChange={(e) => setCancelReason(e.target.value)} />
            </Field>
            <div className="actions">
              <button className="btn danger" type="submit" disabled={!cancelReason.trim()}>Cancel delivery</button>
              <button className="btn quiet" type="button" onClick={() => setCancelReason(null)}>Keep delivery</button>
            </div>
          </form>
        </Panel>
      )}

      <Panel title="Shipment">
        <Facts items={[
          ['Expected', dateTime(d.expectedDate)],
          ['Dispatched', dateTime(d.dispatchedAt)],
          ['Delivered', dateTime(d.actualDeliveryDate)],
          ['Carrier', d.carrier],
          ['Notes', d.notes],
          ['Created', date(d.createdAt)],
        ]} />
      </Panel>

      <Panel title="Items" flush>
        <table className="grid">
          <thead><tr><th>Item</th><th className="num">Quantity on delivery</th></tr></thead>
          <tbody>
            {d.items.map((item) => {
              const line = lineById.get(item.purchaseOrderItemId);
              return (
                <tr key={item.id}>
                  <td>{line ? <><strong>{line.itemCode}</strong> <span className="muted small">{line.description}</span></> : 'Order line'}</td>
                  <td className="num">{qty(item.quantity)} {line?.unitOfMeasure}</td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </Panel>

      <Panel title="Documents" flush>
        {documents.data && documents.data.length > 0 ? (
          <table className="grid">
            <thead><tr><th>File</th><th>Type</th><th>Uploaded</th><th /></tr></thead>
            <tbody>
              {documents.data.map((doc) => (
                <tr key={doc.id}>
                  <td>{doc.fileName} <span className="muted small">({Math.ceil(doc.sizeBytes / 1024)} KB)</span></td>
                  <td>{humanise(doc.documentType)}</td>
                  <td>{dateTime(doc.createdAt)}</td>
                  <td className="num"><button className="btn small" onClick={() => void download(`/deliveries/${id}/documents/${doc.id}`)}>Download</button></td>
                </tr>
              ))}
            </tbody>
          </table>
        ) : <div className="empty small">No documents yet. Upload a signed proof of delivery or delivery note.</div>}
        <div className="body" style={{ borderTop: '1px solid var(--line)' }}>
          <ErrorNotice error={upload.error} />
          <div className="form-row" style={{ alignItems: 'end' }}>
            <Field label="Document type" htmlFor="docType">
              <select id="docType" value={documentType} onChange={(e) => setDocumentType(e.target.value as DocumentInfo['documentType'])}>
                <option value="PROOF_OF_DELIVERY">Proof of delivery</option>
                <option value="DELIVERY_NOTE">Delivery note</option>
                <option value="OTHER">Other</option>
              </select>
            </Field>
            <Field label="File" htmlFor="docFile" hint="PDF, PNG or JPEG, up to 10 MB">
              <input id="docFile" ref={fileInput} type="file" accept="application/pdf,image/png,image/jpeg"
                onChange={(e) => { const file = e.target.files?.[0]; if (file) upload.mutate(file); }} disabled={upload.isPending} />
            </Field>
          </div>
        </div>
      </Panel>
    </div>
  );
}
