import { setTimeout as sleep } from 'node:timers/promises';

const COLLECTION = /^[A-Za-z0-9_]+$/;

export const DEFAULT_WATCH_OPTIONS = Object.freeze({
  idleTimeoutMs: 150_000,
  reconnectMinMs: 1_000,
  reconnectMaxMs: 60_000,
  maxEventBytes: 1024 * 1024,
});

/** A PocketBase realtime subscription topic with optional server-side query options. */
export function subscriptionTopic(collection, query) {
  if (typeof collection !== 'string' || !COLLECTION.test(collection)) {
    throw new Error('Invalid realtime collection');
  }
  const base = `${collection}/*`;
  if (!query) return base;
  return `${base}?options=${encodeURIComponent(JSON.stringify({ query }))}`;
}

export function frameCollection(name) {
  return String(name).split('?')[0].split('/')[0];
}

export function createSseParser({ maxEventBytes = DEFAULT_WATCH_OPTIONS.maxEventBytes } = {}) {
  let buffer = '';
  let event = { name: 'message', data: [], id: '' };
  let size = 0;
  return function push(chunk) {
    buffer += chunk;
    const frames = [];
    for (;;) {
      const newline = buffer.indexOf('\n');
      if (newline < 0) break;
      let line = buffer.slice(0, newline);
      buffer = buffer.slice(newline + 1);
      if (line.endsWith('\r')) line = line.slice(0, -1);
      if (line === '') {
        if (event.data.length > 0 || event.name !== 'message') {
          frames.push({
            name: event.name,
            id: event.id,
            data: event.data.join('\n'),
            oversized: size > maxEventBytes,
          });
        }
        event = { name: 'message', data: [], id: '' };
        size = 0;
        continue;
      }
      if (line.startsWith(':')) continue;
      const colon = line.indexOf(':');
      const field = colon < 0 ? line : line.slice(0, colon);
      const value = colon < 0 ? '' : line.slice(colon + 1).replace(/^ /u, '');
      if (field === 'event') event.name = value;
      else if (field === 'id') event.id = value;
      else if (field === 'data') {
        size += value.length;
        if (size <= maxEventBytes) event.data.push(value);
      }
    }
    if (buffer.length > maxEventBytes) {
      throw new Error('Realtime stream line exceeds the size limit.');
    }
    return frames;
  };
}

function normalizeOrigin(value) {
  const url = new URL(value);
  if (url.protocol !== 'https:' && !(url.protocol === 'http:' && ['localhost', '127.0.0.1', '[::1]'].includes(url.hostname))) {
    throw new Error('pocketbaseUrl must be HTTPS or loopback HTTP');
  }
  if (url.username || url.password || url.search || url.hash) {
    throw new Error('pocketbaseUrl must not contain credentials, query, or fragment');
  }
  return `${url.origin}${url.pathname.replace(/\/+$/u, '')}`;
}

/**
 * Subscribe to queued `aw_remote_tasks` for one gateway owner.
 *
 * PocketBase realtime is best effort: the watcher only signals "look at the
 * queue again". `onWake` is also called after every successful (re)subscribe so
 * the caller can catch up on events that landed while disconnected. The
 * optional keepalive collection receives periodic record updates (from a
 * PocketBase cron hook) whose events keep idle SSE connections alive through
 * proxies.
 */
export function createTaskWatcher({
  baseUrl,
  token,
  owner,
  keepaliveCollection = null,
  onWake = () => {},
  fetchImpl = fetch,
  log = (line) => console.warn(line),
  options = {},
  signal,
}) {
  if (typeof token !== 'string' || !token.trim()) throw new Error('Gateway realtime token is not configured');
  if (typeof owner !== 'string' || !/^[a-z0-9]{15}$/u.test(owner)) throw new Error('Invalid gateway owner');
  if (keepaliveCollection !== null &&
    (typeof keepaliveCollection !== 'string' || !COLLECTION.test(keepaliveCollection))) {
    throw new Error('Invalid keepalive collection');
  }
  for (const [name, value] of Object.entries(options)) {
    if (name in DEFAULT_WATCH_OPTIONS && (!Number.isSafeInteger(value) || value < 1)) {
      throw new RangeError(`Invalid realtime option: ${name}`);
    }
  }
  const origin = normalizeOrigin(baseUrl);
  const settings = { ...DEFAULT_WATCH_OPTIONS, ...options };
  const taskTopic = subscriptionTopic('aw_remote_tasks', {
    fields: 'id,owner,state',
    filter: `owner = "${owner}" && state = "queued"`,
  });
  const pingTopic = keepaliveCollection === null ? null : subscriptionTopic(keepaliveCollection, { fields: 'id' });
  let includeKeepalive = pingTopic !== null;

  const stop = new AbortController();
  const combined = signal ? AbortSignal.any([signal, stop.signal]) : stop.signal;
  const state = {
    connected: false,
    connectedAt: null,
    lastEventAt: null,
    events: 0,
    errors: 0,
    reconnects: 0,
    lastError: null,
  };
  let started = false;
  let failures = 0;

  function notifyWake(reason) {
    try {
      onWake(reason);
    } catch (error) {
      log(`[gateway.realtime] wake handler failed: ${error instanceof Error ? error.message : String(error)}`);
    }
  }

  async function subscribe(clientId, requestSignal) {
    const post = (topics) => fetchImpl(`${origin}/api/realtime`, {
      method: 'POST',
      redirect: 'error',
      signal: requestSignal,
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
      body: JSON.stringify({ clientId, subscriptions: topics }),
    });
    const topics = includeKeepalive ? [taskTopic, pingTopic] : [taskTopic];
    let response = await post(topics);
    if (!response.ok && topics.length > 1) {
      await response.body?.cancel().catch(() => {});
      log(`[gateway.realtime] keepalive subscription unavailable (HTTP ${response.status}); using task events only`);
      includeKeepalive = false;
      response = await post([taskTopic]);
    }
    if (!response.ok) {
      await response.body?.cancel().catch(() => {});
      throw new Error(`Realtime subscribe failed (HTTP ${response.status})`);
    }
    await response.body?.cancel().catch(() => {});
    failures = 0;
  }

  async function connectOnce() {
    const controller = new AbortController();
    const abort = () => controller.abort(combined.reason ?? new Error('Realtime watcher stopped'));
    if (combined.aborted) abort();
    else combined.addEventListener('abort', abort, { once: true });
    let idleTimer = null;
    const resetIdle = () => {
      if (idleTimer) clearTimeout(idleTimer);
      idleTimer = setTimeout(() => controller.abort(new Error('Realtime stream went idle')), settings.idleTimeoutMs);
      idleTimer.unref?.();
    };
    try {
      const response = await fetchImpl(`${origin}/api/realtime`, {
        headers: { Accept: 'text/event-stream', Authorization: `Bearer ${token}` },
        redirect: 'error',
        signal: controller.signal,
      });
      if (!response.ok || !response.body) {
        throw new Error(`Realtime connect failed (HTTP ${response.status})`);
      }
      const parser = createSseParser({ maxEventBytes: settings.maxEventBytes });
      const decoder = new TextDecoder();
      const reader = response.body.getReader();
      resetIdle();
      try {
        for (;;) {
          const { done, value } = await reader.read();
          if (done) break;
          resetIdle();
          for (const frame of parser(decoder.decode(value, { stream: true }))) {
            if (frame.name === 'PB_CONNECT') {
              const clientId = JSON.parse(frame.data || '{}').clientId;
              if (typeof clientId !== 'string' || !clientId) {
                throw new Error('Realtime PB_CONNECT carried no clientId');
              }
              await subscribe(clientId, controller.signal);
              state.connected = true;
              state.connectedAt = new Date().toISOString();
              state.lastError = null;
              notifyWake('realtime-connect');
              continue;
            }
            state.lastEventAt = new Date().toISOString();
            if (frameCollection(frame.name) !== 'aw_remote_tasks') continue;
            state.events += 1;
            let payload = null;
            if (!frame.oversized) {
              try {
                payload = JSON.parse(frame.data);
              } catch {
                payload = null;
              }
            }
            const record = payload?.record;
            if (!record || typeof record !== 'object') {
              notifyWake('realtime');
              continue;
            }
            if (record.owner === owner && record.state === 'queued') notifyWake('realtime');
          }
        }
      } finally {
        if (idleTimer) clearTimeout(idleTimer);
        reader.releaseLock();
      }
    } finally {
      combined.removeEventListener('abort', abort);
      state.connected = false;
    }
  }

  async function run() {
    while (!stop.signal.aborted && !combined.aborted) {
      try {
        await connectOnce();
        // A clean server-side close still needs a bounded reconnect backoff,
        // otherwise a misbehaving proxy could turn it into a tight loop.
        if (!stop.signal.aborted && !combined.aborted) failures = Math.min(failures + 1, 16);
      } catch (error) {
        if (stop.signal.aborted || combined.aborted) break;
        state.errors += 1;
        failures = Math.min(failures + 1, 16);
        state.lastError = error instanceof Error ? error.message : String(error);
        log(`[gateway.realtime] ${state.lastError}`);
      }
      if (stop.signal.aborted || combined.aborted) break;
      state.connected = false;
      state.reconnects += 1;
      const ceiling = Math.min(
        settings.reconnectMaxMs,
        Math.max(settings.reconnectMinMs, settings.reconnectMinMs * 2 ** Math.min(failures, 16)),
      );
      const delay = failures === 0
        ? settings.reconnectMinMs
        : Math.max(settings.reconnectMinMs, Math.floor(Math.random() * ceiling));
      await sleep(delay, undefined, { signal: combined }).catch(() => {});
    }
    state.connected = false;
  }

  return {
    topics() {
      return includeKeepalive && pingTopic ? [taskTopic, pingTopic] : [taskTopic];
    },
    start() {
      if (started) return;
      started = true;
      void run();
    },
    stop() {
      stop.abort();
    },
    status() {
      return { ...state, keepalive: includeKeepalive };
    },
  };
}
