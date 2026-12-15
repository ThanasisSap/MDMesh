// Copyright (C) 2026 the MDMesh contributors. Licensed under the Apache License, Version 2.0.
import { defineMessages, type MessageDescriptor } from '@mdmesh/console';

export const messages: Record<string, MessageDescriptor> = defineMessages({
  title: { id: 'digiparts.audio.title', defaultMessage: 'Audio Status' },
  ring: { id: 'digiparts.audio.ring', defaultMessage: 'Ring volume' },
  notification: { id: 'digiparts.audio.notification', defaultMessage: 'Notification volume' },
  media: { id: 'digiparts.audio.media', defaultMessage: 'Media volume' },
  alarm: { id: 'digiparts.audio.alarm', defaultMessage: 'Alarm volume' },
  call: { id: 'digiparts.audio.call', defaultMessage: 'Call volume' },
  mode: { id: 'digiparts.audio.mode', defaultMessage: 'Ringer mode' },
  normal: { id: 'digiparts.audio.normal', defaultMessage: 'Normal' },
  vibrate: { id: 'digiparts.audio.vibrate', defaultMessage: 'Vibrate' },
  silent: { id: 'digiparts.audio.silent', defaultMessage: 'Silent' },
  muted: { id: 'digiparts.audio.muted', defaultMessage: 'Muted' },
  notMuted: { id: 'digiparts.audio.notMuted', defaultMessage: 'Not muted' },
  missing: { id: 'digiparts.audio.missing', defaultMessage: 'Not reported' },
  updated: { id: 'digiparts.audio.updated', defaultMessage: 'Last updated' },
  indices: { id: 'digiparts.audio.indices', defaultMessage: 'Index: {current}; maximum: {max}; minimum: {min}' },
});
