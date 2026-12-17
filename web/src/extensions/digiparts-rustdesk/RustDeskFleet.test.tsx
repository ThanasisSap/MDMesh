import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { RustDeskFleet } from './RustDeskFleet';

const mock = vi.hoisted(() => ({ allowed: true, get: vi.fn(), post: vi.fn() }));
vi.mock('@mdmesh/console', async (original) => ({
  ...await original<typeof import('@mdmesh/console')>(),
  usePermission: () => mock.allowed,
  apiClient: { get: mock.get, post: mock.post },
}));

const fleet = {
  items: [{ id: 7, number: 'PHONE-7', online: false, offline: true, installed: true, rustDeskId: '12345', versionName: '1.5.5-digiparts.6',
    permanentPasswordState: 'unknown' as const, commandPending: true, commandState: 'applying', commandAction: 'set', checkedAt: 1700000000000, statusStale: true, passwordManageable: true }],
  totalItemsCount: 1, page: 1, pageSize: 50,
  counts: { total: 1, installed: 1, withoutRustDesk: 0, passwordSet: 0, passwordNotSet: 0, passwordUnknown: 1, pendingCommands: 1 },
};
beforeEach(() => { mock.allowed = true; mock.get.mockReset().mockResolvedValue(fleet); mock.post.mockReset().mockResolvedValue(undefined); });

describe('RustDesk fleet page', () => {
  it('shows fleet counters and separates unknown state, stale check and pending command', async () => {
    render(<RustDeskFleet />);
    expect(await screen.findByText('PHONE-7')).toBeTruthy();
    expect(screen.getAllByText('Unknown').length).toBeGreaterThanOrEqual(1);
    expect(screen.getAllByText('Offline').length).toBeGreaterThanOrEqual(1);
    expect(screen.getByText(/applying \(pending\)/)).toBeTruthy();
    expect(screen.getByText(/Stale/)).toBeTruthy();
    expect(screen.getByText('Unknown state')).toBeTruthy();
    expect(screen.getByText('Pending commands')).toBeTruthy();
    expect(JSON.stringify(mock.get.mock.calls)).not.toContain('ciphertext');
  });

  it('confirms bulk password actions and sends only the selected IDs and secret', async () => {
    const confirm = vi.spyOn(window, 'confirm').mockReturnValue(true);
    render(<RustDeskFleet />);
    fireEvent.click(await screen.findByRole('checkbox', { name: 'Select PHONE-7' }));
    fireEvent.change(screen.getByLabelText('New permanent password'), { target: { value: 'sample-password' } });
    fireEvent.click(screen.getByRole('button', { name: 'Set or change' }));
    await waitFor(() => expect(mock.post).toHaveBeenCalledWith('/plugins/digiparts-rustdesk/private/password', {
      deviceIds: [7], clear: false, password: 'sample-password',
    }));
    expect(confirm).toHaveBeenCalled();
    expect((screen.getByLabelText('New permanent password') as HTMLInputElement).value).toBe('');
    expect(screen.queryByText('sample-password')).toBeNull();
    confirm.mockRestore();
  });

  it('does not request fleet data without management permission', () => {
    mock.allowed = false;
    render(<RustDeskFleet />);
    expect(mock.get).not.toHaveBeenCalled();
  });
});
