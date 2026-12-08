import { screen } from '@testing-library/react';
import { expect, it } from 'vitest';
import { render } from '../../test/render';
import { eventView } from './eventView';
it('renders the event verb instead of its message ID', () => {
  const view = eventView({ id: 1, type: 'wifi.disabled', ts: 1 }, {});
  render(<span>{view.what}</span>);
  expect(screen.getByText('disabled Wi-Fi')).toBeTruthy();
  expect(screen.queryByText(/activity.event/)).toBeNull();
});
