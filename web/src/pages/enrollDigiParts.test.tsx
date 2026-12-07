import { screen, within } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';

afterEach(() => { vi.unstubAllEnvs(); vi.unstubAllGlobals(); });

it('uses the stable DigiParts address and does not depend on the official supervisor APK', async () => {
  vi.stubEnv('VITE_AGENT_PACKAGE', 'com.mdmesh.agent');
  vi.stubEnv('VITE_AGENT_CHECKSUM', '2DMef4peWI6_Ay2FJpouph-3rFlBSO21mluk5UKjiTw');
  vi.stubEnv('VITE_AGENT_APK_URL', '/files/digiparts-agent.apk');
  vi.stubEnv('VITE_DEVICE_BASE_URL', 'https://mdm.example.com');
  vi.resetModules();
  const { buildProvisioningPayload } = await import('../enroll/provisioning');
  const payload = JSON.parse(buildProvisioningPayload('test-token')) as Record<string, unknown>;
  expect(payload['android.app.extra.PROVISIONING_DEVICE_ADMIN_PACKAGE_DOWNLOAD_LOCATION']).toBe('https://mdm.example.com/files/digiparts-agent.apk');
  const { AppRoutes } = await import('../App');
  const { renderInConsole, stubApi, settled } = await import('../test/console');
  stubApi((url, init) => {
    const path = new URL(url, 'http://console').pathname;
    if (path === '/rest/private/configurations/search' || path === '/rest/private/applications/search' || path === '/rest/private/digiparts-enrollment') return [];
    if (path === '/rest/private/agent/v1/token' && init?.method === 'POST') return { token: 'test-token', expiresAt: Date.now() + 3600000 };
    return null;
  });
  renderInConsole(<AppRoutes />, { path: '/enroll' });
  const main = within(await screen.findByRole('main'));
  expect(await main.findByText('DigiParts enrollment agent')).toBeTruthy();
  expect(await main.findByText(/No approved version is active/)).toBeTruthy();
  await settled();
  expect(main.queryByText(/This server has no agent app to give new devices/)).toBeNull();
  expect(main.queryByText(/No QR code: there is no agent to install yet/)).toBeNull();
});
