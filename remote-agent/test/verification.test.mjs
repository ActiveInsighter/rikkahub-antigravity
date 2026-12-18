import test from 'node:test';
import assert from 'node:assert/strict';
import { mkdtemp, rm, writeFile } from 'node:fs/promises';
import { join } from 'node:path';
import { tmpdir } from 'node:os';
import { runVerification, runVerificationCommand } from '../gateway/verification.mjs';

test('verification records real exit codes, output tails and timeouts', async t => {
  const cwd = await mkdtemp(join(tmpdir(), 'rikka-verify-'));
  t.after(() => rm(cwd, { recursive: true, force: true }));
  await writeFile(join(cwd, 'marker.txt'), 'ok\n');

  const passed = await runVerificationCommand(
    { command: '/bin/sh', args: ['-lc', 'cat marker.txt; exit 0'], timeoutSeconds: 5 },
    { cwd, env: process.env },
  );
  assert.equal(passed.exitCode, 0);
  assert.equal(passed.timedOut, false);
  assert.equal(passed.stdout.trim(), 'ok');

  const failed = await runVerificationCommand(
    { command: '/bin/sh', args: ['-lc', 'echo broken >&2; exit 7'], timeoutSeconds: 5 },
    { cwd, env: process.env },
  );
  assert.equal(failed.exitCode, 7);
  assert.match(failed.stderr, /broken/);

  const timeout = await runVerificationCommand(
    { command: '/bin/sh', args: ['-lc', 'sleep 5'], timeoutSeconds: 1 },
    { cwd, env: process.env },
  );
  assert.equal(timeout.timedOut, true);
  assert.equal(timeout.exitCode, null);
  assert.ok(timeout.durationMs < 4000);

  const truncated = await runVerificationCommand(
    { command: '/bin/sh', args: ['-lc', "head -c 20000 /dev/zero | tr '\\0' a"], timeoutSeconds: 5 },
    { cwd, env: process.env },
  );
  assert.equal(truncated.exitCode, 0);
  assert.equal(truncated.outputTruncated, true);
  assert.equal(truncated.stdout.length, 4_000);

  const batch = await runVerification({
    specs: [
      { command: '/bin/sh', args: ['-lc', 'true'], timeoutSeconds: 5 },
      { command: '/bin/sh', args: ['-lc', 'exit 3'], timeoutSeconds: 5 },
    ],
    cwd,
    env: process.env,
  });
  assert.equal(batch.state, 'failed');
  assert.deepEqual(batch.commands.map(command => command.exitCode), [0, 3]);
  assert.deepEqual(await runVerification({ specs: [], cwd, env: process.env }), { state: 'skipped', commands: [] });
});

test('verification rejects malformed commands and respects pre-aborted signals', async t => {
  const cwd = await mkdtemp(join(tmpdir(), 'rikka-verify-invalid-'));
  t.after(() => rm(cwd, { recursive: true, force: true }));
  const invalid = await runVerificationCommand({ command: '   ', args: [] }, { cwd, env: process.env });
  assert.equal(invalid.error, 'verification_command_invalid');
  const controller = new AbortController();
  controller.abort();
  const skipped = await runVerificationCommand(
    { command: '/bin/sh', args: ['-lc', 'true'], timeoutSeconds: 5 },
    { cwd, env: process.env, signal: controller.signal },
  );
  assert.equal(skipped.skipped, true);
  assert.equal((await runVerification({ specs: [{}], cwd, env: process.env })).state, 'failed');
});
