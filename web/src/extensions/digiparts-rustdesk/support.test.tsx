import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { SupportControls } from './SupportControls';
import { PasswordSettings } from './PasswordSettings';

const mock = vi.hoisted(() => ({ allowed: true, get: vi.fn(), post: vi.fn() }));
vi.mock('@mdmesh/console', async (original) => ({
  ...await original<typeof import('@mdmesh/console')>(),
  usePermission: () => mock.allowed,
  apiClient: { get: mock.get, post: mock.post },
}));
beforeEach(() => {
  mock.allowed = true; mock.get.mockReset(); mock.post.mockReset();
  mock.get.mockResolvedValue([]); mock.post.mockResolvedValue(undefined);
});
describe('RustDesk support access and secret handling', () => {
  it('hides actions and never queries API for an unauthorized user', () => {
    mock.allowed = false;
    render(<><SupportControls deviceId={1} /><PasswordSettings anchorId="settings" headingId="heading" /></>);
    expect(screen.queryByRole('button')).toBeNull();
    expect(mock.get).not.toHaveBeenCalled(); expect(mock.post).not.toHaveBeenCalled();
  });
  it('sends a support request only to the selected device and shows its outcome and time', async () => {
    render(<SupportControls deviceId={7} supported />);
    await waitFor(() => expect(mock.get).toHaveBeenCalled());
    mock.get.mockResolvedValue([{ kind: 'support', state: 'declined', updatedAt: 1700000000000, expiresAt: 1, attempts: 0 }]);
    fireEvent.click(screen.getByRole('button', { name: 'Request Remote Support' }));
    await screen.findByText(/Support request: declined/);
    expect(mock.post).toHaveBeenCalledWith('/plugins/digiparts-rustdesk/private/device/7/support', {});
    expect(screen.getByText(/does not confirm screen sharing/)).toBeTruthy();
  });
  it('sets and revokes for explicit selections and clears the password input', async () => {
    mock.post.mockImplementation(async (path: string) => path === '/private/devices/search'
      ? { devices: { items: [{ id: 7, number: 'PHONE-7' }, { id: 8, number: 'PHONE-8' }] } } : undefined);
    render(<PasswordSettings anchorId="settings" headingId="heading" />);
    fireEvent.click(screen.getByRole('button', { name: 'Search devices' }));
    fireEvent.click(await screen.findByRole('checkbox', { name: 'PHONE-7' }));
    fireEvent.change(screen.getByLabelText('New permanent password'), { target: { value: 'test-secret-value' } });
    fireEvent.click(screen.getByRole('button', { name: 'Set or change password' }));
    await screen.findByText(/Saved for selected enrolled devices/);
    expect(mock.post).toHaveBeenCalledWith('/plugins/digiparts-rustdesk/private/password', {
      deviceIds: [7], clear: false, password: 'test-secret-value',
    });
    expect((screen.getByLabelText('New permanent password') as HTMLInputElement).value).toBe('');
    expect(screen.queryByText('test-secret-value')).toBeNull();
    fireEvent.click(screen.getByRole('button', { name: 'Revoke password' }));
    await waitFor(() => expect(mock.post).toHaveBeenLastCalledWith('/plugins/digiparts-rustdesk/private/password', {
      deviceIds: [7], clear: true,
    }));
  });
  it('uses a constant error instead of displaying API error text', async () => {
    mock.post.mockRejectedValue(new Error('test-secret-value'));
    render(<SupportControls deviceId={7} supported />);
    fireEvent.click(screen.getByRole('button', { name: 'Request Remote Support' }));
    await screen.findByText('Support request unavailable');
    expect(screen.queryByText('test-secret-value')).toBeNull();
  });
});
