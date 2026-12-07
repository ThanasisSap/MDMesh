import { fireEvent, screen } from '@testing-library/react';
import { expect, it } from 'vitest';
import { renderInConsole, settled, stubApi } from '../test/console';
import { ConfigPanel } from './DeviceDetailControl';

it('shows a missing restricted app as protected in the in-sync panel', async () => {
  stubApi();
  renderInConsole(<ConfigPanel status={{ configurationId: 1, currentRevision: 'a', appliedRevision: 'a',
    inSync: true, supported: true, liveOutcomes: { revision: 'a', outcomes: {
      'appRestrictions.com.example.app': 'deferred: Not installed',
    } } }} configName="Test" isDeviceOwner androidSdkInt={35} busy={false} now={0} />);
  expect(screen.getByText('Configuration in sync')).toBeTruthy();
  fireEvent.click(screen.getByText('Show 1 setting'));
  expect(screen.getByText('Protected – Not installed')).toBeTruthy();
  await settled();
});
