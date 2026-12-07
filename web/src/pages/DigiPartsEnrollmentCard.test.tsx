import { fireEvent, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import * as api from '../api/digipartsEnrollment';
import { ROLES, renderInConsole, settled, stubApi } from '../test/console';
import { chooseOption } from '../test/select';
import { DigiPartsEnrollmentCard } from './DigiPartsEnrollmentCard';

const old = { id: 11, versionName: '1.0', versionCode: 606, sha256: 'a', createdAt: 1, active: false };
const current = { id: 12, versionName: '1.1', versionCode: 607, sha256: 'b', createdAt: 2, active: true };

function serve() {
  let active = 12;
  return stubApi((path, init) => {
    const p = new URL(path, 'http://console').pathname;
    if (p === '/rest/private/digiparts-enrollment') return [old, current].map((v) => ({ ...v, active: v.id === active }));
    if (p === '/rest/private/applications/search') return [
      { id: 7, name: 'Agent', pkg: 'com.mdmesh.agent' },
      { id: 8, name: 'Other', pkg: 'com.example.other' },
    ];
    if (p === '/rest/private/applications/7/versions') return [
      { id: 70, applicationId: 7, version: '1.2', versionCode: 608 },
    ];
    if (p === '/rest/private/digiparts-enrollment/activate/11' && init?.method === 'POST') active = 11;
    return null;
  });
}

afterEach(() => vi.restoreAllMocks());

describe('DigiParts enrollment agent', () => {
  it('lists only agent versions, verifies a library selection and activates an approved rollback', async () => {
    const calls = serve();
    renderInConsole(<DigiPartsEnrollmentCard />, { user: ROLES.admin });
    expect(await screen.findByText(/version code 607.*Signature verified/)).toBeTruthy();
    await waitFor(() => expect(screen.getByLabelText('Agent version from application library').hasAttribute('disabled')).toBe(false));
    chooseOption(screen.getByLabelText('Agent version from application library'), { value: '70' });
    fireEvent.click(screen.getByRole('button', { name: 'Verify and activate' }));
    expect(await screen.findByText(/Signature verified against the DigiParts certificate/)).toBeTruthy();
    expect(calls.mock.calls.some(([url, init]) => String(url).endsWith('/approve/70') && init?.method === 'POST')).toBe(true);
    expect(calls.mock.calls.some(([url]) => String(url).includes('/applications/8/versions'))).toBe(false);

    await waitFor(() => expect(screen.getByLabelText('Previously verified version').hasAttribute('disabled')).toBe(false));
    chooseOption(screen.getByLabelText('Previously verified version'), { value: '11' });
    fireEvent.click(screen.getByRole('button', { name: 'Activate previous version' }));
    expect(await screen.findByText(/previously verified version is active/)).toBeTruthy();
    await waitFor(() => expect(screen.getByText(/version code 606.*Signature verified/)).toBeTruthy());
    expect(calls.mock.calls.some(([url, init]) => String(url).endsWith('/activate/11') && init?.method === 'POST')).toBe(true);
    await settled();
  });

  it('shows verification errors and keeps the previous active version', async () => {
    serve();
    vi.spyOn(api, 'approveEnrollmentApk').mockRejectedValue(new Error('APK signature does not match'));
    renderInConsole(<DigiPartsEnrollmentCard />, { user: ROLES.admin });
    await screen.findByText(/version code 607.*Signature verified/);
    await waitFor(() => expect(screen.getByLabelText('Agent version from application library').hasAttribute('disabled')).toBe(false));
    chooseOption(screen.getByLabelText('Agent version from application library'), { value: '70' });
    fireEvent.click(screen.getByRole('button', { name: 'Verify and activate' }));
    expect((await screen.findByRole('alert')).textContent).toContain('APK signature does not match');
    expect(screen.getByText(/version code 607.*Signature verified/)).toBeTruthy();
    expect(screen.queryByText(/Signature verified against the DigiParts certificate/)).toBeNull();
    await settled();
  });

  it('hides the controls and makes no management calls for a non-deployment admin', async () => {
    const calls = serve();
    renderInConsole(<DigiPartsEnrollmentCard />, { user: ROLES.user });
    await settled();
    expect(screen.queryByText('DigiParts enrollment agent')).toBeNull();
    expect(calls.mock.calls.some(([url]) => String(url).includes('digiparts-enrollment'))).toBe(false);
    expect(calls.mock.calls.some(([url]) => String(url).includes('applications/search'))).toBe(false);
  });
});
