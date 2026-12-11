import { useEffect, useState } from 'react';
import { apiClient, Button, usePermission } from '@mdmesh/console';

export const supportAccess = { permission: 'plugin_digiparts_rustdesk_manage', serverPlugin: 'digiparts-rustdesk' };
export const supportBase = '/plugins/digiparts-rustdesk/private';
export interface OperationStatus { kind: string; action?: string; state: string; attempts: number; updatedAt: number; expiresAt: number }

export function SupportControls({ deviceId, supported = false }: { deviceId: number; supported?: boolean }) {
  const allowed = usePermission(supportAccess);
  const [operations, setOperations] = useState<OperationStatus[]>([]);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  useEffect(() => {
    if (!allowed) return;
    setOperations([]);
    let active = true;
    const refresh = () => apiClient.get<OperationStatus[]>(`${supportBase}/device/${deviceId}/status`)
      .then((data) => { if (active) { setOperations(data); setError(''); } }, () => {
        if (active) setError('Status unavailable');
      });
    void refresh();
    const timer = setInterval(() => { if (!document.hidden) void refresh(); }, 5000);
    return () => { active = false; clearInterval(timer); };
  }, [deviceId, allowed]);
  if (!allowed) return null;
  const request = operations.find((op) => op.kind === 'support');
  const pending = request && ['pending', 'notified', 'accepted', 'waiting_compatible'].includes(request.state) && request.expiresAt > Date.now();
  async function send() {
    setBusy(true); setError('');
    try {
      await apiClient.post(`${supportBase}/device/${deviceId}/support`, {});
      setOperations(await apiClient.get<OperationStatus[]>(`${supportBase}/device/${deviceId}/status`));
    } catch { setError('Support request unavailable'); }
    finally { setBusy(false); }
  }
  return <div>
    <Button disabled={busy || Boolean(pending) || !supported} onClick={() => void send()}>Request Remote Support</Button>
    {!supported && <p>Requires Agent 614 and DigiParts RustDesk v3 with management permission.</p>}
    {operations.map((op) => <p key={op.kind}>
      {op.kind === 'password' ? 'Permanent password' : 'Support request'}: {op.state}
      {op.kind === 'password' && op.action === 'clear' && ' (revocation)'}
      {' · '}{new Date(op.updatedAt).toLocaleString()}
      {op.kind === 'password' && ` · ${op.attempts} attempt(s)`}
    </p>)}
    {!operations.some((op) => op.kind === 'password') && <p>Permanent password: Not managed</p>}
    {!request && <p>Support request: None</p>}
    <p>Launch status does not confirm screen sharing. See the last reported capture state above.</p>
    {error && <p role="status">{error}</p>}
  </div>;
}
