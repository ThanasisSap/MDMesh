import { useState } from 'react';
import type { DeviceContextValue } from '@mdmesh/console';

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
  telemetry
}: Pick<DeviceContextValue, 'telemetry'>) {
  const rustDesk = record(telemetry?.rustDesk);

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
    {
      key: 'is-ready',
      label: 'Screen sharing',
      value: status(
        rustDesk?.isReady,
        'Ready',
        'Not ready'
      ),
    },
    {
      key: 'is-capturing',
      label: 'Screen capture',
      value: status(
        rustDesk?.isCapturing,
        'Active',
        'Inactive'
      ),
    },
  ];
}
