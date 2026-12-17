import { useCallback, useEffect, useMemo, useState } from 'react';
import { apiClient, Button, Card, CardHeader, usePermission } from '@mdmesh/console';
import { supportAccess, supportBase } from './SupportControls';

type FleetRow = {
  id: number; number: string; name?: string; online: boolean; offline: boolean;
  installed: boolean | null; rustDeskId?: string; versionName?: string; versionCode?: number;
  permanentPasswordState: 'set' | 'not_set' | 'unknown' | null; commandPending: boolean;
  commandState: string; commandAction?: string; commandUpdatedAt?: number; checkedAt: number;
  statusStale: boolean; lastUpdate?: number; passwordManageable: boolean;
};
type FleetResult = { items: FleetRow[]; totalItemsCount: number; page: number; pageSize: number; counts: Record<string, number> };
const EMPTY: FleetResult = { items: [], totalItemsCount: 0, page: 1, pageSize: 50, counts: {} };

export function RustDeskFleet() {
  const allowed = usePermission(supportAccess);
  const [data, setData] = useState<FleetResult>(EMPTY);
  const [search, setSearch] = useState('');
  const [installed, setInstalled] = useState('');
  const [passwordState, setPasswordState] = useState('');
  const [online, setOnline] = useState('');
  const [commandState, setCommandState] = useState('');
  const [sortBy, setSortBy] = useState('number');
  const [sortDir, setSortDir] = useState('ASC');
  const [page, setPage] = useState(1);
  const [selected, setSelected] = useState<number[]>([]);
  const [password, setPassword] = useState('');
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState('');
  const load = useCallback(async () => {
    if (!allowed) return;
    const query = new URLSearchParams({ search, installed, passwordState, online, commandState, sortBy, sortDir, page: String(page), pageSize: '50' });
    try { setData(await apiClient.get<FleetResult>(`${supportBase}/fleet?${query}`)); setMessage(''); }
    catch { setMessage('RustDesk fleet status unavailable'); }
  }, [allowed, search, installed, passwordState, online, commandState, sortBy, sortDir, page]);
  useEffect(() => { void load(); }, [load]);
  useEffect(() => { const timer = setInterval(() => { if (!document.hidden) void load(); }, 30_000); return () => clearInterval(timer); }, [load]);
  const selectedVisible = useMemo(() => data.items.filter((r) => selected.includes(r.id)).length, [data.items, selected]);
  if (!allowed) return null;
  async function apply(clear: boolean) {
    if (!selected.length || (!clear && (password.length < 8 || password.length > 256))) return;
    const verb = clear ? 'Delete the permanent password' : 'Set or change the permanent password';
    if (!window.confirm(`${verb} on ${selected.length} selected device(s)? This queues the operation; devices apply it at their next agent check-in.`)) return;
    setBusy(true); setMessage(''); const value = password; setPassword('');
    try {
      await apiClient.post(`${supportBase}/password`, { deviceIds: selected, clear, ...(clear ? {} : { password: value }) });
      setMessage('Command queued. The confirmed password state changes only after device telemetry reports it.');
      await load();
    } catch { setMessage('Operation unavailable. Check device access, enrollment, password length and key configuration.'); }
    finally { setBusy(false); }
  }
  function toggleSort(key: string) { if (sortBy === key) setSortDir(sortDir === 'ASC' ? 'DESC' : 'ASC'); else { setSortBy(key); setSortDir('ASC'); } }
  const counts = data.counts;
  const stats = [
    ['Total devices', counts.total], ['RustDesk installed', counts.installed], ['Without RustDesk', counts.withoutRustDesk],
    ['Password set', counts.passwordSet], ['Password not set', counts.passwordNotSet], ['Unknown state', counts.passwordUnknown], ['Pending commands', counts.pendingCommands],
  ];
  return <main>
    <h1>RustDesk fleet</h1>
    <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(140px, 1fr))', gap: 12, marginBottom: 16 }}>
      {stats.map(([label, count]) => <Card key={String(label)}><strong>{String(count ?? 0)}</strong><div>{label}</div></Card>)}
    </div>
    <Card padding="list" clip>
      <CardHeader title="Devices" actions={<Button disabled={busy} onClick={() => void load()}>Refresh</Button>} />
      <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8, padding: 12 }}>
        <label>Search <input value={search} onChange={(e) => { setSearch(e.target.value); setPage(1); }} /></label>
        <label>RustDesk <select value={installed} onChange={(e) => { setInstalled(e.target.value); setPage(1); }}><option value="">All</option><option value="installed">Installed</option><option value="missing">Without RustDesk</option></select></label>
        <label>Password <select value={passwordState} onChange={(e) => { setPasswordState(e.target.value); setPage(1); }}><option value="">All states</option><option value="set">Set</option><option value="not_set">Not set</option><option value="unknown">Unknown</option></select></label>
        <label>MDMesh <select value={online} onChange={(e) => { setOnline(e.target.value); setPage(1); }}><option value="">Online and offline</option><option value="online">Online</option><option value="offline">Offline</option></select></label>
        <label>Command <select value={commandState} onChange={(e) => { setCommandState(e.target.value); setPage(1); }}><option value="">All command states</option><option value="none">No command</option><option value="pending">Pending</option><option value="applying">Applying</option><option value="applied">Applied</option><option value="retry">Retrying</option><option value="failed">Failed</option><option value="unsupported">Unsupported</option><option value="waiting_compatible">Waiting for compatible agent</option></select></label>
      </div>
      <div style={{ overflowX: 'auto' }}><table style={{ width: '100%', borderCollapse: 'collapse' }}>
        <thead><tr>
          <th><input aria-label="Select visible devices" type="checkbox" checked={data.items.length > 0 && selectedVisible === data.items.length} onChange={(e) => setSelected(e.target.checked ? [...new Set([...selected, ...data.items.map((r) => r.id)])] : selected.filter((id) => !data.items.some((r) => r.id === id)))} /></th>
          <th><button onClick={() => toggleSort('number')}>Device</button></th><th>MDMesh</th><th>RustDesk ID</th><th><button onClick={() => toggleSort('versionName')}>Version</button></th><th>Password</th><th>Command</th><th><button onClick={() => toggleSort('checkedAt')}>Last confirmed status / checked</button></th><th>Actions</th>
        </tr></thead>
        <tbody>{data.items.map((row) => <tr key={row.id}>
          <td><input aria-label={`Select ${row.number}`} type="checkbox" disabled={!row.passwordManageable || busy} checked={selected.includes(row.id)} onChange={(e) => setSelected(e.target.checked ? [...selected, row.id] : selected.filter((id) => id !== row.id))} /></td>
          <td>{row.name ? `${row.name} / ` : ''}{row.number}<div>{row.installed === true ? 'Installed' : row.installed === false ? 'Not installed' : 'Install state unknown'}</div></td>
          <td>{row.online ? 'Online' : 'Offline'}</td><td>{row.rustDeskId || '—'}</td><td>{row.versionName || '—'}</td>
          <td>{row.installed === false ? '—' : row.permanentPasswordState === 'set' ? 'Set' : row.permanentPasswordState === 'not_set' ? 'Not set' : 'Unknown'}</td>
          <td>{row.commandState === 'none' ? 'None' : `${row.commandAction === 'clear' ? 'Delete' : 'Set'} · ${row.commandState}${row.commandPending ? ' (pending)' : ''}`}{row.commandUpdatedAt ? <div>{new Date(row.commandUpdatedAt).toLocaleString()}</div> : null}</td>
          <td>{row.checkedAt ? `${row.installed === false ? 'Not installed' : row.permanentPasswordState === 'set' ? 'Set' : row.permanentPasswordState === 'not_set' ? 'Not set' : 'Unknown'} · ${new Date(row.checkedAt).toLocaleString()}${row.statusStale ? ' · Stale' : ''}` : 'No confirmed status'}</td>
          <td>{row.passwordManageable ? <button disabled={busy} onClick={() => { setSelected([row.id]); }}>Select for password action</button> : 'Agent not enrolled'}</td>
        </tr>)}</tbody>
      </table></div>
      <div style={{ display: 'flex', gap: 12, alignItems: 'center', padding: 12 }}>
        <span>{data.totalItemsCount} devices · page {page}</span>
        <Button disabled={page <= 1} onClick={() => setPage(page - 1)}>Previous</Button>
        <Button disabled={page * data.pageSize >= data.totalItemsCount} onClick={() => setPage(page + 1)}>Next</Button>
      </div>
    </Card>
    <Card><CardHeader title={`Password action · ${selected.length} selected`} />
      <label>New permanent password <input type="password" autoComplete="new-password" value={password} minLength={8} maxLength={256} disabled={busy} onChange={(e) => setPassword(e.target.value)} /></label>{' '}
      <Button disabled={busy || !selected.length || password.length < 8 || password.length > 256} onClick={() => void apply(false)}>Set or change</Button>{' '}
      <Button disabled={busy || !selected.length} onClick={() => void apply(true)}>Delete permanent password</Button>{' '}
      <Button disabled={busy || !selected.length} onClick={() => setSelected([])}>Clear selection</Button>
    </Card>
    {message && <p role="status">{message}</p>}
  </main>;
}
