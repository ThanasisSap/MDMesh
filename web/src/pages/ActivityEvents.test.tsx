import { fireEvent, screen, waitFor } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import * as eventsApi from '../api/events';
import { render } from '../test/render';
import { ActivityTab } from './DeviceDetailTabs';

const events = Array.from({ length: 200 }, (_, i) => ({ id: 200 - i, ts: Date.now() - 1000 - i, type: 'boot' }));
afterEach(() => vi.restoreAllMocks());
it('loads older events with a timestamp and ID cursor and removes overlap', async () => {
  const get = vi.spyOn(eventsApi, 'getEvents').mockResolvedValue([events[199], { id: 201, ts: Date.now() - 100_000, type: 'wifi.disabled' }]);
  render(<ActivityTab deviceId="device" events={events} eventsLoaded commands={[]} commandsLoaded now={Date.now()} />);
  fireEvent.click(screen.getByRole('button', { name: 'Load older events' }));
  await screen.findByText('Wi-Fi state: disabled');
  expect(get).toHaveBeenCalledWith('device', { limit: 200, before: { ts: events[199].ts, id: events[199].id } });
  expect(screen.queryByRole('button', { name: 'Load older events' })).toBeNull();
});
it('keeps the cursor available after a failed page load', async () => {
  vi.spyOn(eventsApi, 'getEvents').mockRejectedValue(new Error('offline'));
  render(<ActivityTab deviceId="device" events={events} eventsLoaded commands={[]} commandsLoaded now={Date.now()} />);
  fireEvent.click(screen.getByRole('button', { name: 'Load older events' }));
  await screen.findByRole('alert');
  await waitFor(() => expect(screen.getByRole('button', { name: 'Load older events' }).hasAttribute('disabled')).toBe(false));
});
