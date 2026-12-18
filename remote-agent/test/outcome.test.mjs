import test from 'node:test';
import assert from 'node:assert/strict';
import { classifyStopReason } from '../gateway/outcome.mjs';

test('ACP stop reasons distinguish completion, limits, refusal and unknown values', () => {
  assert.deepEqual(classifyStopReason('end_turn'), {
    reason: 'end_turn', state: 'succeeded', completionKind: 'complete', retryable: false,
  });
  for (const reason of ['max_tokens', 'max_turn_requests']) {
    assert.deepEqual(classifyStopReason(reason), {
      reason, state: 'interrupted', completionKind: 'incomplete', retryable: true,
    });
  }
  assert.equal(classifyStopReason('refusal').state, 'failed');
  assert.deepEqual(classifyStopReason('cancelled'), {
    reason: 'cancelled', state: 'canceled', completionKind: 'canceled', retryable: true,
  });
  assert.equal(classifyStopReason('error').state, 'failed');
  assert.deepEqual(classifyStopReason('future_reason'), {
    reason: 'future_reason', state: 'failed', completionKind: 'unknown', retryable: true,
  });
  assert.equal(classifyStopReason(undefined).reason, 'unknown');
});

test('the workspace lock serializes overlapping session writers', async () => {
  const { createWorkspaceLocks } = await import('../gateway/locks.mjs');
  const acquire = createWorkspaceLocks();
  const order = [];
  const releaseA = await acquire('session-a');
  const second = acquire('session-a').then(release => {
    order.push('second-acquired');
    release();
    order.push('second-released');
  });
  const other = acquire('session-b').then(release => {
    order.push('other-acquired');
    release();
  });
  await other;
  await new Promise(resolve => setTimeout(resolve, 10));
  assert.deepEqual(order, ['other-acquired']);
  order.push('first-released');
  releaseA();
  await second;
  assert.deepEqual(order, ['other-acquired', 'first-released', 'second-acquired', 'second-released']);
});
