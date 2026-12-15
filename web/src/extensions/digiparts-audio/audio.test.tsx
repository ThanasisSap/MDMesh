// Copyright (C) 2026 the MDMesh contributors. Licensed under the Apache License, Version 2.0.
import { render, screen, within } from '@testing-library/react';
import { IntlProvider, FormattedMessage } from '@mdmesh/console';
import { describe, expect, it } from 'vitest';
import { KeyValueGroup, type TelemetrySnapshot } from '@mdmesh/console';
import { renderConsole, settled, stubApi, ROLES } from '@mdmesh/console/testing';
import extension from './index';
import { audioItems } from './AudioStatus';
import { messages } from './messages';

const capturedAt = Date.UTC(2026, 11, 8, 10, 20, 30);
const snapshot: TelemetrySnapshot = { audio: {
  capturedAt, ringerMode: 'vibrate',
  ring: { current: 0, max: 7, min: 0, percent: 0, muted: false },
  notification: { current: 7, max: 7, min: 0, percent: 100, muted: true },
  media: { current: 9, max: 15, percent: 60, muted: false },
  alarm: { current: null, max: null, percent: null, muted: null },
  call: { current: 1, max: 5, min: 1, percent: 20 },
} };

function show(telemetry: TelemetrySnapshot | null) {
  return render(<IntlProvider locale="en"><KeyValueGroup
    title={<FormattedMessage {...messages.title} />} items={audioItems({ telemetry })}
  /></IntlProvider>);
}

describe('Audio Status', () => {
  it('renders zero, full scale, device-specific scales and independent mute states', () => {
    show(snapshot);
    expect(screen.getByRole('meter', { name: 'Ring volume' }).getAttribute('aria-valuenow')).toBe('0');
    expect(screen.getByRole('meter', { name: 'Notification volume' }).getAttribute('aria-valuenow')).toBe('100');
    expect(screen.getByRole('meter', { name: 'Media volume' }).getAttribute('aria-valuenow')).toBe('60');
    expect(screen.queryByRole('meter', { name: 'Alarm volume' })).toBeNull();
    expect(screen.getByText('0%')).toBeTruthy();
    expect(screen.getByText('100%')).toBeTruthy();
    expect(screen.getByText('Muted')).toBeTruthy();
    expect(screen.getByText('Vibrate')).toBeTruthy();
    expect(document.querySelector('time')?.dateTime).toBe(new Date(capturedAt).toISOString());
  });

  it('shows Not reported for Agent 610 and missing or malformed readings', () => {
    const view = show({ dynamic: { batteryPct: 80 } });
    expect(screen.getAllByText('Not reported')).toHaveLength(7);
    view.unmount();
    show({ audio: { capturedAt: 'bad', ringerMode: 'unknown', ring: { percent: 101 }, media: { percent: -1 } } });
    expect(screen.queryAllByRole('meter')).toHaveLength(0);
    expect(screen.getAllByText('Not reported')).toHaveLength(7);
  });

  it.each(['normal', 'silent'])('renders %s mode without inferring it from volume', (ringerMode) => {
    show({ ...snapshot, audio: { ...snapshot.audio, ringerMode } });
    expect(screen.getByText(ringerMode === 'normal' ? 'Normal' : 'Silent')).toBeTruthy();
  });

  it('keeps the original timestamp and values on an offline device through the real rail slot', async () => {
    const old = Date.now() - 3_600_000;
    stubApi((path) => {
      const p = new URL(path, 'http://console').pathname.replace('/rest/private', '');
      if (p === '/devices/search') return {
        devices: { items: [{ id: 7, number: 'AUDIO-1', lastUpdate: old }], totalItemsCount: 1 }, configurations: {},
      };
      if (p === '/devices/number/AUDIO-1') return { id: 7, number: 'AUDIO-1', lastUpdate: old };
      if (p.endsWith('/telemetry')) return snapshot;
      if (p.endsWith('/state')) return { updatedAt: old, agentVersion: '0.6.2-digiparts.9' };
      if (p.endsWith('/configStatus')) return { inSync: true, supported: true };
      if (p.endsWith('/commands') || p.endsWith('/events') || p.endsWith('/locations')) return [];
      return null;
    });
    renderConsole({ extensions: [extension], path: '/devices/AUDIO-1', user: ROLES.observer });
    const heading = await screen.findByRole('heading', { name: 'Audio Status' });
    const group = heading.closest('section')!;
    expect(await within(group).findByText('0%')).toBeTruthy();
    expect(group.querySelector('time')?.dateTime).toBe(new Date(capturedAt).toISOString());
    expect(within(group).queryByRole('button')).toBeNull();
    await settled();
  });
});
