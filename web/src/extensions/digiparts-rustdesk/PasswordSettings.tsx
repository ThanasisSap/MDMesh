import { useState } from 'react';
import { apiClient, Button, Card, CardHeader, usePermission, type DeviceView, type SettingsSectionProps } from '@mdmesh/console';
import { supportAccess, supportBase } from './SupportControls';

export function PasswordSettings({ anchorId, headingId }: SettingsSectionProps) {
  const allowed = usePermission(supportAccess);
  const [query, setQuery] = useState('');
  const [devices, setDevices] = useState<DeviceView[]>([]);
  const [selected, setSelected] = useState<Map<number, string>>(new Map());
  const [password, setPassword] = useState('');
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState('');
  if (!allowed) return null;
  async function search() {
    try {
      const result = await apiClient.post<{ devices: { items: DeviceView[] } }>('/private/devices/search', {
        value: query, pageSize: 50, pageNum: 1,
      });
      setDevices(result.devices.items);
    } catch { setMessage('Device search unavailable'); }
  }
  async function apply(clear: boolean) {
    setBusy(true); setMessage('');
    const value = password;
    setPassword('');
    try {
      await apiClient.post(`${supportBase}/password`, {
        deviceIds: [...selected.keys()], clear, ...(clear ? {} : { password: value }),
      });
      setMessage('Saved for selected enrolled devices. Follow application status on each device.');
    } catch { setMessage('Change refused. Check enrollment, permissions, password length and server key configuration.'); }
    finally { setBusy(false); }
  }
  return <Card id={anchorId} aria-labelledby={headingId}>
    <CardHeader title="RustDesk permanent password" titleId={headingId} />
    <p>Set, rotate or revoke the common password on explicitly selected enrolled devices. Requires Agent 614 and DigiParts RustDesk v3.</p>
    <label>Find devices <input value={query} onChange={(e) => setQuery(e.target.value)} /></label>
    <Button onClick={() => void search()} disabled={busy}>Search devices</Button>
    {devices.map((device) => <label key={device.id} style={{ display: 'block' }}>
      <input type="checkbox" checked={selected.has(device.id)} disabled={busy} onChange={(e) => {
        const next = new Map(selected);
        if (e.target.checked) next.set(device.id, device.number); else next.delete(device.id);
        setSelected(next);
      }} /> {device.number}
    </label>)}
    <p>Selected ({selected.size}): {[...selected.values()].join(', ') || 'None'}</p>
    <Button disabled={busy || !selected.size} onClick={() => setSelected(new Map())}>Clear selection</Button>
    <label>New permanent password <input type="password" autoComplete="new-password" value={password}
      minLength={8} maxLength={256} disabled={busy} onChange={(e) => setPassword(e.target.value)} /></label>
    <Button disabled={busy || !selected.size || password.length < 8 || password.length > 256}
      onClick={() => void apply(false)}>Set or change password</Button>
    <Button disabled={busy || !selected.size} onClick={() => void apply(true)}>Revoke password</Button>
    {message && <p role="status">{message}</p>}
  </Card>;
}
