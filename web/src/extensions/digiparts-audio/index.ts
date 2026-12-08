// Copyright (C) 2026 the MDMesh contributors. Licensed under the Apache License, Version 2.0.
import { defineExtension, ORDER } from '@mdmesh/console';
import { audioItems } from './AudioStatus';
import { messages } from './messages';

export default defineExtension({
  id: 'digiparts-audio',
  apiVersion: 1,
  title: 'Audio Status',
  contributions: [{
    slot: 'device.railGroup', id: 'digiparts-audio', order: ORDER.deviceRailGroup.status + 50,
    title: 'Audio Status', titleMessage: messages.title, items: audioItems,
  }],
});
