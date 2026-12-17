import { render, screen, fireEvent, waitFor, within } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { KeyValueGroup, type TelemetrySnapshot } from '@mdmesh/console';
import { renderConsole, settled, stubApi, ROLES } from '@mdmesh/console/testing';
import extension from './index';
import { rustDeskItems } from './RustDeskStatus';

const snapshot: TelemetrySnapshot = {
  rustDesk: {
    capturedAt: 1234,
    installed: true,
    id: '123456789',
    isReady: true,
    isCapturing: false,
  },
};

function show(telemetry: TelemetrySnapshot | null) {
  return render(
    <KeyValueGroup
      title="RustDesk"
      items={rustDeskItems({ telemetry })}
    />
  );
}

describe('RustDesk Status', () => {

  it('renders the ID and service status', () => {
    show(snapshot);

    expect(screen.getByText('Installed')).toBeTruthy();
    expect(screen.getByText('123456789')).toBeTruthy();
    expect(screen.getByText('Ready (last reported)')).toBeTruthy();
    expect(screen.getByText('Inactive (last reported)')).toBeTruthy();
    expect(screen.getByText(/Stale status/)).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Copy' })).toBeTruthy();
  });

  it('supports older agents without RustDesk telemetry', () => {
    show({ dynamic: { batteryPct: 80 } });

    expect(screen.getAllByText('Not reported')).toHaveLength(4);
    expect(screen.getByText('Not available')).toBeTruthy();
    expect(screen.queryByRole('button')).toBeNull();
  });

  it('reports RustDesk as not installed', () => {
    show({
      rustDesk: {
        capturedAt: 1234,
        installed: false,
      },
    });

    expect(screen.getByText('Not installed')).toBeTruthy();
    expect(screen.getByText('Not available')).toBeTruthy();
    expect(screen.queryByRole('button')).toBeNull();
  });

  it('renders active screen capture', () => {
    show({
      rustDesk: {
        ...snapshot.rustDesk,
        isCapturing: true,
      },
    });

    expect(screen.getByText('Active (last reported)')).toBeTruthy();
  });

  it('keeps unknown permanent password state distinct from not set', () => {
    show({ rustDesk: { capturedAt: 1234, installed: true, permanentPasswordState: 'unknown' } });
    expect(screen.getByText('Unknown')).toBeTruthy();
    expect(screen.queryByText('Not set')).toBeNull();
  });

  it('copies the RustDesk ID', async () => {
    const writeText = vi.fn().mockResolvedValue(undefined);
    const original = Object.getOwnPropertyDescriptor(navigator, 'clipboard');

    Object.defineProperty(navigator, 'clipboard', {
      configurable: true,
      value: { writeText },
    });

    try {
      show(snapshot);

      fireEvent.click(screen.getByRole('button', { name: 'Copy' }));

      await waitFor(() => {
        expect(writeText).toHaveBeenCalledWith('123456789');
        expect(screen.getByText('Copied')).toBeTruthy();
      });
    } finally {
      if (original) {
        Object.defineProperty(navigator, 'clipboard', original);
      } else {
        Reflect.deleteProperty(navigator, 'clipboard');
      }
    }
  });

  it('renders RustDesk in the real device rail', async () => {
    const old = Date.now() - 3_600_000;

    stubApi((path) => {
      const p = new URL(path, 'http://console')
        .pathname.replace('/rest/private', '');

      if (p === '/devices/search') return {
        devices: {
          items: [{ id: 7, number: 'RUST-1', lastUpdate: old }],
          totalItemsCount: 1,
        },
        configurations: {},
      };

      if (p === '/devices/number/RUST-1')
        return { id: 7, number: 'RUST-1', lastUpdate: old };

      if (p.endsWith('/telemetry')) return snapshot;

      if (p.endsWith('/state'))
        return { updatedAt: old, agentVersion: '0.6.4-digiparts.2' };

      if (p.endsWith('/configStatus'))
        return { inSync: true, supported: true };

      if (p.endsWith('/commands') ||
          p.endsWith('/events') ||
          p.endsWith('/locations')) return [];

      return null;
    });

    renderConsole({
      extensions: [extension],
      path: '/devices/RUST-1',
      user: ROLES.observer,
    });

    const heading = await screen.findByRole('heading', {
      name: 'RustDesk',
    });

    const group = heading.closest('section')!;

    expect(await within(group).findByText('123456789')).toBeTruthy();
    expect(within(group).getByText('Installed')).toBeTruthy();

    await settled();
  });
});
