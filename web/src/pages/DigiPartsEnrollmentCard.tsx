import { useCallback, useEffect, useState } from 'react';
import { getVersions, listApplications, type ApplicationVersion } from '../api/applications';
import { activateApprovedEnrollmentApk, approveEnrollmentApk, listApprovedEnrollmentApks, type ApprovedEnrollmentApk } from '../api/digipartsEnrollment';
import { useMayManageDeployment } from '../auth/useMayManageDeployment';
import { Button, Callout, Card, CardHeader, Field, Select } from '../ui';

const AGENT_PACKAGE = 'com.mdmesh.agent';

/** The server enforces the same deployment-admin check on every management request. */
export function DigiPartsEnrollmentCard() {
  const canManage = useMayManageDeployment();
  return canManage ? <EnrollmentManagement /> : null;
}

function errorText(error: unknown): string {
  return error instanceof Error && error.message ? error.message : 'The server could not complete the request.';
}

function EnrollmentManagement() {
  const [approved, setApproved] = useState<ApprovedEnrollmentApk[] | null>(null);
  const [versions, setVersions] = useState<ApplicationVersion[] | null>(null);
  const [selected, setSelected] = useState('');
  const [rollback, setRollback] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [libraryError, setLibraryError] = useState<string | null>(null);
  const [message, setMessage] = useState<string | null>(null);

  const loadApproved = useCallback(async () => {
    const list = await listApprovedEnrollmentApks();
    if (!Array.isArray(list)) throw new Error('The server returned an invalid enrollment version list.');
    setApproved(list);
  }, []);

  const loadLibrary = useCallback(async () => {
    setLibraryError(null);
    try {
      const apps = await listApplications();
      if (!Array.isArray(apps)) throw new Error('The server returned an invalid application list.');
      const matching = apps.filter((app) => app.pkg === AGENT_PACKAGE);
      const lists = await Promise.all(matching.map((app) => getVersions(app.id)));
      if (lists.some((list) => !Array.isArray(list))) throw new Error('The server returned an invalid version list.');
      setVersions(lists.flat().sort((a, b) => (b.versionCode ?? 0) - (a.versionCode ?? 0)));
    } catch (e) {
      setVersions([]);
      setLibraryError(errorText(e));
    }
  }, []);

  useEffect(() => {
    let cancelled = false;
    void listApprovedEnrollmentApks().then((list) => {
      if (!Array.isArray(list)) throw new Error('The server returned an invalid enrollment version list.');
      if (!cancelled) setApproved(list);
    }).catch((e: unknown) => { if (!cancelled) setError(errorText(e)); });
    void loadLibrary();
    return () => { cancelled = true; };
  }, [loadLibrary]);

  const activate = async (kind: 'library' | 'approved') => {
    const id = Number(kind === 'library' ? selected : rollback);
    if (!Number.isSafeInteger(id) || id <= 0 || busy) return;
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      if (kind === 'library') await approveEnrollmentApk(id);
      else await activateApprovedEnrollmentApk(id);
      setRollback('');
      setMessage(kind === 'library'
        ? 'Signature verified against the DigiParts certificate. The version is active for enrollment.'
        : 'The previously verified version is active for enrollment.');
      try {
        await loadApproved();
      } catch (e) {
        setError(`The activation succeeded, but the active version could not be refreshed: ${errorText(e)}`);
      }
    } catch (e) {
      setMessage(null);
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  };

  const active = approved?.find((apk) => apk.active);
  const previous = approved?.filter((apk) => !apk.active) ?? [];
  return (
    <Card gap={12} aria-labelledby="digiparts-enrollment-title">
      <CardHeader title="DigiParts enrollment agent" titleId="digiparts-enrollment-title" />
      <div role="status">
        {approved === null && !error ? 'Loading the active version…' : active
          ? <>Active: <strong>{active.versionName}</strong> (version code {active.versionCode}). Signature verified.</>
          : approved ? 'No approved version is active. The configured fallback is used if available.' : null}
      </div>
      <span className="v2-enroll__help">The server verifies the APK and DigiParts signing certificate before activation.</span>
      {error ? <Callout tone="alert" role="alert">{error}</Callout> : null}
      {message ? <Callout tone="ok" role="status">{message}</Callout> : null}
      {libraryError ? <Callout tone="warn" role="alert">Could not load the application library: {libraryError}</Callout> : null}
      <Field label="Agent version from application library" help="Only versions of com.mdmesh.agent are listed.">
        <Select value={selected} onChange={(e) => setSelected(e.target.value)} disabled={busy || versions === null || versions.length === 0}>
          <option value="">{versions === null ? 'Loading versions…' : versions.length ? 'Choose a version' : 'No agent versions available'}</option>
          {versions?.map((v) => <option key={v.id} value={String(v.id)}>{v.version || 'Unnamed'} (version code {v.versionCode ?? 'unknown'})</option>)}
        </Select>
      </Field>
      <div><Button variant="primary" disabled={!selected || busy} onClick={() => void activate('library')}>{busy ? 'Activating…' : 'Verify and activate'}</Button></div>
      <Field label="Previously verified version" help="Choose an approved copy to roll back enrollment.">
        <Select value={rollback} onChange={(e) => setRollback(e.target.value)} disabled={busy || previous.length === 0}>
          <option value="">{previous.length ? 'Choose a previous version' : 'No previous versions'}</option>
          {previous.map((v) => <option key={v.id} value={String(v.id)}>{v.versionName} (version code {v.versionCode})</option>)}
        </Select>
      </Field>
      <div><Button disabled={!rollback || busy} onClick={() => void activate('approved')}>Activate previous version</Button></div>
    </Card>
  );
}
