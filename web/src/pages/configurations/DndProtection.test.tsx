import { render } from '../../test/render';
import { fireEvent, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { CONFIG_FIELDS } from '../../data/configFields';
import { chooseOption } from '../../test/select';
import { FieldControl } from './controls';
import { TelemetryTab } from '../DeviceDetailTabs';

describe('DND protection', () => {
  it('starts disabled and lets the administrator select only the Helper', () => {
    const changed = vi.fn();
    const toggle = CONFIG_FIELDS.find((field) => field.key === 'dndProtectionEnabled')!;
    const helper = CONFIG_FIELDS.find((field) => field.key === 'dndHelperApplicationId')!;
    render(<><span id="toggle">Protection</span><FieldControl def={toggle} value={undefined} stored={undefined}
      onChange={changed} labelId="toggle" /><span id="helper">Helper</span>
      <FieldControl def={helper} value={null} stored={null} onChange={changed} labelId="helper" apps={[
        { id: 1, name: 'Helper', pkg: 'com.mdmesh.dndhelper', version: '1.0.3' },
        { id: 2, name: 'Other', pkg: 'com.example.other' },
      ]} /></>);
    const control = screen.getByRole('switch', { name: 'Protection' });
    expect(control.getAttribute('aria-checked')).toBe('false');
    fireEvent.click(control);
    expect(changed).toHaveBeenCalledWith(true);
    chooseOption(screen.getByRole('combobox', { name: 'Helper' }), /Helper \(1.0.3\)/);
    expect(changed).toHaveBeenCalledWith(1);
  });

  it('displays the actual reported access and service status', () => {
    render(<TelemetryTab loaded telemetry={{ dndHelper: {
      state: 'access_required', version: '1.0.3', policyAccess: false, serviceRunning: true,
    } }} />);
    expect(screen.getByText('access_required')).toBeTruthy();
    expect(screen.getByText('1.0.3')).toBeTruthy();
    expect(screen.getByText('Required')).toBeTruthy();
  });
});
