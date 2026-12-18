import test from 'node:test';
import assert from 'node:assert/strict';
import {
  createSseParser,
  createTaskWatcher,
  frameCollection,
  subscriptionTopic,
} from '../gateway/watch.mjs';

const OWNER = 'abcdefghij12345';
const wait = (ms) => new Promise((resolve) => setTimeout(resolve, ms));
const encoder = new TextEncoder();

async function until(predicate, timeoutMs = 1000) {
  const end = Date.now() + timeoutMs;
  while (Date.now() < end) {
    if (predicate()) return;
    await wait(5);
  }
  assert.fail('Timed out waiting for watcher condition');
}

function sseResponse(frames, { signal, close = false } = {}) {
  const stream = new ReadableStream({
    start(controller) {
      signal?.addEventListener('abort', () => controller.error(signal.reason ?? new Error('aborted')), { once: true });
      for (const frame of frames) controller.enqueue(encoder.encode(frame));
      if (close) controller.close();
    },
  });
  return new Response(stream, { status: 200, headers: { 'content-type': 'text/event-stream' } });
}

test('realtime topics encode PocketBase subscription options and parse frame collections', () => {
  assert.equal(subscriptionTopic('aw_remote_tasks'), 'aw_remote_tasks/*');
  assert.throws(() => subscriptionTopic('bad/name'), /Invalid realtime collection/u);
  const topic = subscriptionTopic('aw_remote_tasks', { fields: 'id,owner,state', filter: 'state = "queued"' });
  assert.deepEqual(JSON.parse(decodeURIComponent(topic.split('?options=')[1])), {
    query: { fields: 'id,owner,state', filter: 'state = "queued"' },
  });
  assert.equal(frameCollection(topic), 'aw_remote_tasks');
  assert.equal(frameCollection('aw_worker_ping/*?options=x'), 'aw_worker_ping');
});

test('the SSE parser reassembles split frames and tolerates comments', () => {
  const parse = createSseParser();
  assert.deepEqual(parse('id:1\nevent: PB_CON'), []);
  const frames = parse('NECT\ndata: {"clientId"\r\ndata: :"abc"}\n\n: keep-alive\n\nevent:x\ndata:1\n\n');
  assert.deepEqual(frames, [
    { name: 'PB_CONNECT', id: '1', data: '{"clientId"\n:"abc"}', oversized: false },
    { name: 'x', id: '', data: '1', oversized: false },
  ]);
  const [oversized] = createSseParser({ maxEventBytes: 4 })('event:a\ndata:12345\n\n');
  assert.equal(oversized.oversized, true);
});

test('the watcher wakes for queued task events, ignores unrelated events and falls back when keepalive is missing', async () => {
  const wakes = [];
  const subscriptions = [];
  let connects = 0;
  const fetchImpl = async (url, init = {}) => {
    if (init.method === 'POST') {
      const body = JSON.parse(init.body);
      subscriptions.push(body);
      if (body.subscriptions.length > 1) return new Response('unknown collection', { status: 400 });
      return new Response(null, { status: 204 });
    }
    assert.equal(url, 'http://127.0.0.1:8091/api/realtime');
    assert.equal(new Headers(init.headers).get('Authorization'), 'Bearer test-token');
    connects += 1;
    const frames = [
      'event: PB_CONNECT\ndata: {"clientId":"client-1"}\n\n',
      `event: aw_remote_tasks/*\ndata: ${JSON.stringify({ action: 'update', record: { id: 't1', owner: OWNER, state: 'running' } })}\n\n`,
      `event: aw_remote_tasks/*\ndata: ${JSON.stringify({ action: 'update', record: { id: 't2', owner: 'other000000000', state: 'queued' } })}\n\n`,
      `event: aw_remote_tasks/*\ndata: ${JSON.stringify({ action: 'update', record: { id: 't3', owner: OWNER, state: 'queued' } })}\n\n`,
      'event: aw_remote_tasks/*\ndata: not-json\n\n',
      'event: aw_worker_ping/*\ndata: {"action":"update","record":{"id":"p1"}}\n\n',
    ];
    return sseResponse(frames, { signal: init.signal });
  };
  const watcher = createTaskWatcher({
    baseUrl: 'http://127.0.0.1:8091',
    token: 'test-token',
    owner: OWNER,
    keepaliveCollection: 'aw_worker_ping',
    onWake: (reason) => wakes.push(reason),
    fetchImpl,
    log: () => {},
    options: { reconnectMinMs: 5, reconnectMaxMs: 10 },
  });
  try {
    watcher.start();
    await until(() => wakes.length >= 3);
    assert.equal(connects, 1);
    assert.equal(subscriptions[0].subscriptions.length, 2);
    assert.equal(subscriptions[1].subscriptions.length, 1);
    assert.equal(subscriptions[1].subscriptions[0].startsWith('aw_remote_tasks/*'), true);
    assert.deepEqual(wakes, ['realtime-connect', 'realtime', 'realtime']);
    assert.equal(watcher.status().connected, true);
    assert.equal(watcher.status().keepalive, false);
    assert.equal(watcher.status().events, 4);
  } finally {
    watcher.stop();
  }
});

test('the watcher reconnects after a stream closes and catches up once subscribed', async () => {
  let gets = 0;
  const wakes = [];
  const fetchImpl = async (_url, init = {}) => {
    if (init.method === 'POST') return new Response(null, { status: 204 });
    gets += 1;
    return sseResponse([`event: PB_CONNECT\ndata: {"clientId":"c${gets}"}\n\n`], {
      signal: init.signal,
      close: true,
    });
  };
  const watcher = createTaskWatcher({
    baseUrl: 'http://127.0.0.1:8091',
    token: 'test-token',
    owner: OWNER,
    keepaliveCollection: null,
    onWake: (reason) => wakes.push(reason),
    fetchImpl,
    log: () => {},
    options: { reconnectMinMs: 5, reconnectMaxMs: 10 },
  });
  try {
    watcher.start();
    await until(() => gets >= 3);
    assert.ok(wakes.filter((reason) => reason === 'realtime-connect').length >= 3);
    assert.ok(watcher.status().reconnects >= 2);
  } finally {
    watcher.stop();
  }
});

test('the watcher validates its identity and options', () => {
  const base = { baseUrl: 'http://127.0.0.1:8091', token: 't', owner: OWNER };
  assert.throws(() => createTaskWatcher({ ...base, token: '' }), /token/u);
  assert.throws(() => createTaskWatcher({ ...base, owner: 'bad' }), /owner/u);
  assert.throws(() => createTaskWatcher({ ...base, keepaliveCollection: 'bad/name' }), /keepalive/u);
  assert.throws(() => createTaskWatcher({ ...base, options: { reconnectMinMs: 0 } }), /reconnectMinMs/u);
  assert.throws(() => createTaskWatcher({ ...base, baseUrl: 'http://pb.example.com' }), /HTTPS or loopback/u);
});
