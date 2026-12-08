import { apiClient } from './client';

export interface DeviceEvent {
  id: number;
  type: string;
  ts: number;
  detail?: string | null;
  eventId?: string | null;
}

export interface EventCursor { ts: number; id: number }
export interface EventQuery { since?: number; limit?: number; before?: EventCursor }

export async function getEvents(deviceId: number | string, query: EventQuery = {}): Promise<DeviceEvent[]> {
  const params = new URLSearchParams({ since: String(query.since ?? 0), limit: String(query.limit ?? 200) });
  if (query.before) {
    params.set('beforeTs', String(query.before.ts));
    params.set('beforeId', String(query.before.id));
  }
  return apiClient.get<DeviceEvent[]>(`/private/agent/v1/devices/${deviceId}/events?${params}`);
}
