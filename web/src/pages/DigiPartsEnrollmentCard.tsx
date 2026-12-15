import { defineMessages, FormattedMessage, useIntl, type MessageDescriptor } from 'react-intl';
import { useCallback, useEffect, useState } from 'react';
import { getVersions, listApplications, type ApplicationVersion } from '../api/applications';
import { activateApprovedEnrollmentApk, approveEnrollmentApk, listApprovedEnrollmentApks, type ApprovedEnrollmentApk } from '../api/digipartsEnrollment';
import { useMayManageDeployment } from '../auth/useMayManageDeployment';
import { Button, Callout, Card, CardHeader, Field, Select } from '../ui';

const messages: Record<string, MessageDescriptor> = defineMessages({
  error: { id: 'digiparts.enrollment.error', defaultMessage: "The server could not complete the request." },
  approved: { id: 'digiparts.enrollment.approved', defaultMessage: "Signature verified against the DigiParts certificate. The version is active for enrollment." },
  restored: { id: 'digiparts.enrollment.restored', defaultMessage: "The previously verified version is active for enrollment." },
  refresh: { id: 'digiparts.enrollment.refresh', defaultMessage: "The activation succeeded, but the active version could not be refreshed: {error}" },
  title: { id: 'digiparts.enrollment.title', defaultMessage: "DigiParts enrollment agent" },
  loadingActive: { id: 'digiparts.enrollment.loadingActive', defaultMessage: "Loading the active version…" },
  active: { id: 'digiparts.enrollment.active', defaultMessage: "Active: <b>{version}</b> (version code {code}). Signature verified." },
  fallback: { id: 'digiparts.enrollment.fallback', defaultMessage: "No approved version is active. The configured fallback is used if available." },
  verifies: { id: 'digiparts.enrollment.verifies', defaultMessage: "The server verifies the APK and DigiParts signing certificate before activation." },
  libraryError: { id: 'digiparts.enrollment.libraryError', defaultMessage: "Could not load the application library: {error}" },
  libraryLabel: { id: 'digiparts.enrollment.libraryLabel', defaultMessage: "Agent version from application library" },
  libraryHelp: { id: 'digiparts.enrollment.libraryHelp', defaultMessage: "Only versions of com.mdmesh.agent are listed." },
  loading: { id: 'digiparts.enrollment.loading', defaultMessage: "Loading versions…" },
  choose: { id: 'digiparts.enrollment.choose', defaultMessage: "Choose a version" },
  empty: { id: 'digiparts.enrollment.empty', defaultMessage: "No agent versions available" },
  unnamed: { id: 'digiparts.enrollment.unnamed', defaultMessage: "Unnamed" },
  unknown: { id: 'digiparts.enrollment.unknown', defaultMessage: "unknown" },
  version: { id: 'digiparts.enrollment.version', defaultMessage: "{name} (version code {code})" },
  activating: { id: 'digiparts.enrollment.activating', defaultMessage: "Activating…" },
  approve: { id: 'digiparts.enrollment.approve', defaultMessage: "Verify and activate" },
  previousLabel: { id: 'digiparts.enrollment.previousLabel', defaultMessage: "Previously verified version" },
  previousHelp: { id: 'digiparts.enrollment.previousHelp', defaultMessage: "Choose an approved copy to roll back enrollment." },
  choosePrevious: { id: 'digiparts.enrollment.choosePrevious', defaultMessage: "Choose a previous version" },
  noPrevious: { id: 'digiparts.enrollment.noPrevious', defaultMessage: "No previous versions" },
  activatePrevious: { id: 'digiparts.enrollment.activatePrevious', defaultMessage: "Activate previous version" },
});

const AGENT_PACKAGE = 'com.mdmesh.agent';

/** The server enforces the same deployment-admin check on every management request. */
export function DigiPartsEnrollmentCard() {
  const canManage = useMayManageDeployment();
  return canManage ? <EnrollmentManagement /> : null;
}

function errorText(error: unknown, fallback: string): string {
  return error instanceof Error && error.message ? error.message : fallback;
}

function EnrollmentManagement() {
  const intl = useIntl();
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
      setLibraryError(errorText(e, intl.formatMessage(messages.error)));
    }
  }, [intl]);

  useEffect(() => {
    let cancelled = false;
    void listApprovedEnrollmentApks().then((list) => {
      if (!Array.isArray(list)) throw new Error('The server returned an invalid enrollment version list.');
      if (!cancelled) setApproved(list);
    }).catch((e: unknown) => { if (!cancelled) setError(errorText(e, intl.formatMessage(messages.error))); });
    void loadLibrary();
    return () => { cancelled = true; };
  }, [loadLibrary, intl]);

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
        ? intl.formatMessage(messages.approved)
        : intl.formatMessage(messages.restored));
      try {
        await loadApproved();
      } catch (e) {
        setError(intl.formatMessage(messages.refresh, { error: errorText(e, intl.formatMessage(messages.error)) }));
      }
    } catch (e) {
      setMessage(null);
      setError(errorText(e, intl.formatMessage(messages.error)));
    } finally {
      setBusy(false);
    }
  };

  const active = approved?.find((apk) => apk.active);
  const previous = approved?.filter((apk) => !apk.active) ?? [];
  return (
    <Card gap={12} aria-labelledby="digiparts-enrollment-title">
      <CardHeader title={intl.formatMessage(messages.title)} titleId="digiparts-enrollment-title" />
      <div role="status">
        {approved === null && !error ? intl.formatMessage(messages.loadingActive) : active
          ? <FormattedMessage {...messages.active} values={{ version: active.versionName, code: active.versionCode, b: (chunks) => <strong>{chunks}</strong> }} />
          : approved ? intl.formatMessage(messages.fallback) : null}
      </div>
      <span className="v2-enroll__help"><FormattedMessage {...messages.verifies} /></span>
      {error ? <Callout tone="alert" role="alert">{error}</Callout> : null}
      {message ? <Callout tone="ok" role="status">{message}</Callout> : null}
      {libraryError ? <Callout tone="warn" role="alert"><FormattedMessage {...messages.libraryError} values={{ error: libraryError }} /></Callout> : null}
      <Field label={intl.formatMessage(messages.libraryLabel)} help={intl.formatMessage(messages.libraryHelp)}>
        <Select value={selected} onChange={(e) => setSelected(e.target.value)} disabled={busy || versions === null || versions.length === 0}>
          <option value="">{versions === null ? intl.formatMessage(messages.loading) : versions.length ? intl.formatMessage(messages.choose) : intl.formatMessage(messages.empty)}</option>
          {versions?.map((v) => <option key={v.id} value={String(v.id)}>{intl.formatMessage(messages.version, { name: v.version || intl.formatMessage(messages.unnamed), code: v.versionCode ?? intl.formatMessage(messages.unknown) })}</option>)}
        </Select>
      </Field>
      <div><Button variant="primary" disabled={!selected || busy} onClick={() => void activate('library')}>{busy ? intl.formatMessage(messages.activating) : intl.formatMessage(messages.approve)}</Button></div>
      <Field label={intl.formatMessage(messages.previousLabel)} help={intl.formatMessage(messages.previousHelp)}>
        <Select value={rollback} onChange={(e) => setRollback(e.target.value)} disabled={busy || previous.length === 0}>
          <option value="">{previous.length ? intl.formatMessage(messages.choosePrevious) : intl.formatMessage(messages.noPrevious)}</option>
          {previous.map((v) => <option key={v.id} value={String(v.id)}>{intl.formatMessage(messages.version, { name: v.versionName, code: v.versionCode })}</option>)}
        </Select>
      </Field>
      <div><Button disabled={!rollback || busy} onClick={() => void activate('approved')}><FormattedMessage {...messages.activatePrevious} /></Button></div>
    </Card>
  );
}
