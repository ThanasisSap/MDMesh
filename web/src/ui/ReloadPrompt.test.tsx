import { describe, expect, it } from 'vitest';
import { differentConsoleBuild } from './ReloadPrompt';
describe('console build identity', () => {
  it('does not offer another reload for the same served build', () => {
    expect(differentConsoleBuild({ id: 'a', version: '0.6.2' }, 'a')).toBe(false);
  });
  it('detects a rebuilt console even with the same release version', () => {
    expect(differentConsoleBuild({ id: 'b', version: '0.6.2' }, 'a')).toBe(true);
  });
  it('ignores malformed and missing markers', () => {
    for (const value of [null, {}, { current: '0.6.2' }, { id: '', version: 'dev' }])
      expect(differentConsoleBuild(value, 'a')).toBe(false);
  });
});
