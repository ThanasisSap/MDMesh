import { defineExtension, lazyComponent, ORDER } from '@mdmesh/console';
import { rustDeskItems } from './RustDeskStatus';
import { supportAccess } from './SupportControls';
import { IconDevices } from '../../ui/icons';

export default defineExtension({
  id: 'digiparts-rustdesk',
  apiVersion: 1,
  title: 'RustDesk',
  contributions: [{
    slot: 'route.page', id: 'rustdesk-fleet', path: '/rustdesk', requires: supportAccess,
    component: lazyComponent(() => import('./RustDeskFleet'), 'RustDeskFleet'),
  }, {
    slot: 'nav.item', id: 'rustdesk-fleet', order: ORDER.navItem.devices + 50,
    label: 'RustDesk', icon: IconDevices, to: '/rustdesk', requires: supportAccess,
  }, {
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
