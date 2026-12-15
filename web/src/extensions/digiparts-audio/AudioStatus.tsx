// Copyright (C) 2026 the MDMesh contributors. Licensed under the Apache License, Version 2.0.
import { FormattedMessage, useIntl, type MessageDescriptor } from '@mdmesh/console';
import type { DeviceContextValue } from '@mdmesh/console';
import { messages } from './messages';
import './audio.css';

function record(value: unknown): Record<string, unknown> | null {
  return value !== null && typeof value === 'object' && !Array.isArray(value) ? value as Record<string, unknown> : null;
}

function index(value: unknown): number | null {
  return typeof value === 'number' && Number.isSafeInteger(value) && value >= 0 ? value : null;
}

function AudioVolumeValue({ value, label }: { value: unknown; label: MessageDescriptor }) {
  const intl = useIntl();
  const volume = record(value);
  const percent = index(volume?.percent);
  const reported = percent !== null && percent <= 100;
  const missing = intl.formatMessage(messages.missing);
  const description = intl.formatMessage(messages.indices, {
    current: index(volume?.current) ?? missing,
    max: index(volume?.max) ?? missing,
    min: index(volume?.min) ?? missing,
  });
  return (
    <span className="x-digiparts-audio-value" title={description}>
      <span>{reported ? intl.formatNumber(percent / 100, { style: 'percent' }) : missing}</span>
      {reported && (
        <span className="x-digiparts-audio-meter" role="meter" aria-label={intl.formatMessage(label)}
          aria-valuemin={0} aria-valuemax={100} aria-valuenow={percent}>
          <span style={{ width: `${percent}%` }} />
        </span>
      )}
      {typeof volume?.muted === 'boolean' && (
        <small><FormattedMessage {...(volume.muted ? messages.muted : messages.notMuted)} /></small>
      )}
    </span>
  );
}

function CapturedAt({ value }: { value: unknown }) {
  const intl = useIntl();
  const timestamp = index(value);
  const date = timestamp !== null && timestamp > 0 ? new Date(timestamp) : null;
  if (!date || !Number.isFinite(date.getTime())) return <FormattedMessage {...messages.missing} />;
  return <time dateTime={date.toISOString()}>{intl.formatDate(date, {
    year: 'numeric', month: 'short', day: 'numeric', hour: '2-digit', minute: '2-digit', second: '2-digit',
  })}</time>;
}

export function audioItems({ telemetry }: Pick<DeviceContextValue, 'telemetry'>) {
  const audio = record(telemetry?.audio);
  const mode = audio?.ringerMode;
  const modeMessage = mode === 'normal' ? messages.normal : mode === 'vibrate' ? messages.vibrate
    : mode === 'silent' ? messages.silent : messages.missing;
  const streams = ['ring', 'notification', 'media', 'alarm', 'call'] as const;
  return [
    ...streams.map((stream) => ({
      key: stream,
      label: <FormattedMessage {...messages[stream]} />,
      value: <AudioVolumeValue value={audio?.[stream]} label={messages[stream]} />,
    })),
    { key: 'ringer-mode', label: <FormattedMessage {...messages.mode} />, value: <FormattedMessage {...modeMessage} /> },
    { key: 'captured-at', label: <FormattedMessage {...messages.updated} />, value: <CapturedAt value={audio?.capturedAt} /> },
  ];
}
