import { useEffect, useState } from 'react';
import { Button } from './Button';
import { Notice } from './Card';
import { IconSync } from './icons';

export function differentConsoleBuild(value: unknown, current: string): value is { id: string; version: string } {
  return typeof value === 'object' && value !== null && 'id' in value &&
    typeof value.id === 'string' && value.id.length > 0 && value.id !== current &&
    'version' in value && typeof value.version === 'string';
}

/** Compare the served console asset with this bundle, independently of the server release. */
export function ReloadPrompt() {
  const [live, setLive] = useState<string | null>(null);
  const [dismissed, setDismissed] = useState(false);
  useEffect(() => {
    if (import.meta.env.DEV) return;
    const controller = new AbortController();
    const poll = async () => {
      try {
        const response = await fetch('/console-build.json', { cache: 'no-store', signal: controller.signal });
        if (!response.ok) return;
        const build: unknown = await response.json();
        setLive(differentConsoleBuild(build, __CONSOLE_BUILD__.id) ? build.version : null);
      } catch { /* A missing marker or an unavailable server offers no reload. */ }
    };
    void poll();
    const timer = window.setInterval(() => void poll(), 60_000);
    return () => { controller.abort(); window.clearInterval(timer); };
  }, []);
  if (dismissed || live === null) return null;
  return <Notice tone="idle" icon={<IconSync size={16} />} aria-label="New console version"
    action={<><Button variant="primary" size="sm" onClick={() => window.location.reload()}>Reload</Button>
      <Button variant="ghost" size="sm" onClick={() => setDismissed(true)}>Later</Button></>}>
    <span>Console <b className="v2-mono">v{live}</b> is live. Reload to load it.</span>
  </Notice>;
}
