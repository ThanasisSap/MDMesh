import { useState } from 'react';
import type { DeviceContextValue } from '@mdmesh/console';
import { SupportControls } from './SupportControls';

function record(value: unknown): Record<string, unknown> | null {
  return value !== null &&
    typeof value === 'object' &&
    !Array.isArray(value)
    ? value as Record<string, unknown>
    : null;
}

function status(value: unknown, yes: string, no: string) {
  return value === true ? yes
    : value === false ? no
    : 'Not reported';
}

function RustDeskId({ value }: { value: unknown }) {
  const [copied, setCopied] = useState(false);

  const id = typeof value === 'string'
    ? value.trim()
    : '';

  if (!id) return <span>Not available</span>;

  async function copyId() {
    try {
      await navigator.clipboard.writeText(id);
      setCopied(true);
    } catch {
      setCopied(false);
    }
  }

  return (
    <span>
      <span>{id}</span>
      {' '}
      <button
        type="button"
        onClick={copyId}
        title="Copy RustDesk ID"
      >
        {copied ? 'Copied' : 'Copy'}
      </button>
    </span>
  );
}

export function rustDeskItems({
  telemetry, device, now = Date.now(),
}: Pick<DeviceContextValue, 'telemetry'> & Partial<Pick<DeviceContextValue, 'device' | 'now'>>) {
  const rustDesk = record(telemetry?.rustDesk);
  const capturedAt = typeof rustDesk?.capturedAt === 'number' ? rustDesk.capturedAt : null;
  const fresh = capturedAt !== null && capturedAt <= now + 30_000 && now - capturedAt < 120_000;
  const reported = (value: string) => value === 'Not reported' || fresh ? value : `${value} (last reported)`;

  return [
    {
      key: 'installed',
      label: 'Installation',
      value: status(
        rustDesk?.installed,
        'Installed',
        'Not installed'
      ),
    },
    {
      key: 'rustdesk-id',
      label: 'RustDesk ID',
      value: <RustDeskId value={rustDesk?.id} />,
    },
    { key: 'version', label: 'RustDesk version', value: typeof rustDesk?.versionName === 'string' ? `${rustDesk.versionName}${typeof rustDesk.versionCode === 'number' ? ` (${rustDesk.versionCode})` : ''}` : 'Not reported' },
    { key: 'permanent-password', label: 'Permanent password', value: rustDesk?.permanentPasswordState === 'set' ? 'Set' : rustDesk?.permanentPasswordState === 'not_set' ? 'Not set' : 'Unknown' },
    {
      key: 'is-ready',
      label: 'Screen sharing',
      value: reported(status(
        rustDesk?.isReady,
        'Ready',
        'Not ready'
      )),
    },
    {
      key: 'is-capturing',
      label: 'Screen capture',
      value: reported(status(
        rustDesk?.isCapturing,
        'Active',
        'Inactive'
      )),
    },
    {
      key: 'captured-at', label: 'Status updated',
      value: capturedAt === null ? 'Unknown update time' : `${new Date(capturedAt).toLocaleString()}${fresh ? '' : ' · Stale status'}`,
    },
    ...(device ? [{ key: 'remote-support', label: 'Remote support', value: <SupportControls
      deviceId={device.id} supported={rustDesk?.managementSupported === true} /> }] : []),
  ];
}
