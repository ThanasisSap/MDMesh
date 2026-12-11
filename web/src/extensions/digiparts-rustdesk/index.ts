import { defineExtension, lazyComponent, ORDER } from '@mdmesh/console';
import { rustDeskItems } from './RustDeskStatus';
import { supportAccess } from './SupportControls';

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
  }, {
    slot: 'settings.section',
    id: 'rustdesk-password',
    order: ORDER.settingsSection.server + 50,
    title: 'RustDesk permanent password',
    requires: supportAccess,
    component: lazyComponent(() => import('./PasswordSettings'), 'PasswordSettings'),
  }],
});
