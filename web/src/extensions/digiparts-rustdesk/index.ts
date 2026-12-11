import { defineExtension, ORDER } from '@mdmesh/console';
import { rustDeskItems } from './RustDeskStatus';

export default defineExtension({
  id: 'digiparts-rustdesk',
  apiVersion: 1,
  title: 'RustDesk',
  contributions: [{
    slot: 'device.railGroup',
    id: 'digiparts-rustdesk',
    order: ORDER.deviceRailGroup.status + 60,
    title: 'RustDesk',
    items: rustDeskItems,
  }],
});
