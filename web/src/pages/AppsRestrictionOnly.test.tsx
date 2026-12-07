import { fireEvent, screen, waitFor } from '@testing-library/react';
import { expect, it, vi } from 'vitest';
import { renderInConsole, stubApi } from '../test/console';
import { AppsCustom } from './AppsCustom';

it('adds an app without an APK to the library without offering deployment', async () => {
  const fetch = stubApi((path, init) => path.endsWith('/private/applications/android') && init?.method === 'PUT'
    ? { id: 12, name: 'Example', pkg: 'com.example.app', version: 'restriction-only' } : []);
  renderInConsole(<AppsCustom tabs={null} baseUrl={null} onDeploy={vi.fn()} onLibraryChanged={vi.fn()} />);
  fireEvent.click(screen.getByRole('radio', { name: 'Use a link' }));
  fireEvent.change(screen.getByLabelText('Display name'), { target: { value: 'Example' } });
  fireEvent.change(screen.getByLabelText('Package name'), { target: { value: 'com.example.app' } });
  expect((screen.getByRole('button', { name: 'Add and deploy' }) as HTMLButtonElement).disabled).toBe(true);
  fireEvent.click(screen.getByRole('button', { name: 'Add to library' }));
  await waitFor(() => expect(fetch).toHaveBeenCalledWith(expect.stringContaining('/private/applications/android'), expect.anything()));
  const call = fetch.mock.calls.find(([path]) => String(path).endsWith('/private/applications/android'));
  expect(JSON.parse(String(call?.[1]?.body))).toMatchObject({ name: 'Example', pkg: 'com.example.app' });
  await screen.findByRole('button', { name: 'In library' });
});
