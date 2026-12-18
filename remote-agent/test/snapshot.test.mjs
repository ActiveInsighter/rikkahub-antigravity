import test from 'node:test';
import assert from 'node:assert/strict';
import { execFile } from 'node:child_process';
import { mkdir, mkdtemp, readFile, rename, rm, writeFile } from 'node:fs/promises';
import { join } from 'node:path';
import { tmpdir } from 'node:os';
import { promisify } from 'node:util';
import { readWorktreeBase, snapshotDiff, takeSnapshot, writeWorktreeBase } from '../gateway/snapshot.mjs';

const exec = promisify(execFile);
const SESSION = 'abcdefghij12345';

test('snapshot diff tracks turns while ignoring caches secrets and turn files', async t => {
  const root = await mkdtemp(join(tmpdir(), 'rikka-snapshot-'));
  t.after(() => rm(root, { recursive: true, force: true }));
  const repo = join(root, 'repo');
  const snapshots = join(root, 'snapshots');
  await mkdir(repo, { recursive: true });
  const git = (args) => exec('/usr/bin/git', ['-C', repo, ...args]);
  await git(['init', '-q']);
  await git(['config', 'user.name', 'Test']);
  await git(['config', 'user.email', 'test@example.test']);
  await writeFile(join(repo, 'a.txt'), 'base\n');
  await writeFile(join(repo, 'delete.txt'), 'remove me\n');
  await git(['add', '.']);
  await git(['commit', '-qm', 'base']);

  const start = await takeSnapshot({ root: snapshots, sessionId: SESSION, cwd: repo, env: process.env, message: 'start' });
  assert.match(start, /^[a-f0-9]{40}$/);

  await writeFile(join(repo, 'a.txt'), 'base\nchanged\n');
  await writeFile(join(repo, 'b.txt'), 'new file\n');
  await rm(join(repo, 'delete.txt'));
  await mkdir(join(repo, 'node_modules', 'pkg'), { recursive: true });
  await writeFile(join(repo, 'node_modules', 'pkg', 'index.js'), 'ignored\n');
  await mkdir(join(repo, 'build'), { recursive: true });
  await writeFile(join(repo, 'build', 'output.txt'), 'ignored\n');
  await writeFile(join(repo, '.env'), 'SECRET=ignored\n');
  await writeFile(join(repo, 'private.key'), 'ignored\n');
  await mkdir(join(repo, '.rikka-files-test'), { recursive: true });
  await writeFile(join(repo, '.rikka-files-test', 'output.txt'), 'ignored\n');

  const end = await takeSnapshot({ root: snapshots, sessionId: SESSION, cwd: repo, env: process.env, message: 'end' });
  const diff = await snapshotDiff({ root: snapshots, sessionId: SESSION, from: start, to: end, env: process.env });
  assert.deepEqual(diff.summary.files.map(file => [file.path, file.status]), [
    ['a.txt', 'modified'],
    ['b.txt', 'added'],
    ['delete.txt', 'deleted'],
  ]);
  assert.equal(diff.summary.additions, 2);
  assert.equal(diff.summary.deletions, 1);
  assert.equal(diff.summary.fileCount, 3);
  assert.equal(diff.summary.truncated, false);
  assert.match(diff.patch, /\+changed/);
  assert.match(diff.patch, /\+new file/);
  assert.doesNotMatch(diff.patch, /node_modules|build\/output|SECRET|private\.key|\.rikka-files/);

  // The next turn starts from the previous end snapshot, so only new changes appear.
  await rename(join(repo, 'b.txt'), join(repo, 'renamed.txt'));
  const third = await takeSnapshot({ root: snapshots, sessionId: SESSION, cwd: repo, env: process.env, message: 'third' });
  const renameDiff = await snapshotDiff({ root: snapshots, sessionId: SESSION, from: end, to: third, env: process.env });
  assert.equal(renameDiff.summary.files.length, 1);
  assert.equal(renameDiff.summary.files[0].status, 'renamed');
  assert.equal(renameDiff.summary.files[0].from, 'b.txt');
  assert.equal(renameDiff.summary.files[0].path, 'renamed.txt');

  const unchanged = await takeSnapshot({ root: snapshots, sessionId: SESSION, cwd: repo, env: process.env, message: 'same' });
  const empty = await snapshotDiff({ root: snapshots, sessionId: SESSION, from: third, to: unchanged, env: process.env });
  assert.equal(empty.summary.fileCount, 0);
  assert.equal(empty.patch, '');
});

test('snapshot patch is bounded and base metadata round trips', async t => {
  const root = await mkdtemp(join(tmpdir(), 'rikka-snapshot-limit-'));
  t.after(() => rm(root, { recursive: true, force: true }));
  const work = join(root, 'work');
  await mkdir(work, { recursive: true });
  await exec('/usr/bin/git', ['-C', work, 'init', '-q']);
  await exec('/usr/bin/git', ['-C', work, 'config', 'user.name', 'Test']);
  await exec('/usr/bin/git', ['-C', work, 'config', 'user.email', 'test@example.test']);
  await writeFile(join(work, 'large.txt'), 'a\n');
  await exec('/usr/bin/git', ['-C', work, 'add', '.']);
  await exec('/usr/bin/git', ['-C', work, 'commit', '-qm', 'base']);
  const start = await takeSnapshot({ root: join(root, 'snap'), sessionId: SESSION, cwd: work });
  await writeFile(join(work, 'large.txt'), 'a\n' + 'b'.repeat(500) + '\n');
  const end = await takeSnapshot({ root: join(root, 'snap'), sessionId: SESSION, cwd: work });
  const diff = await snapshotDiff({
    root: join(root, 'snap'), sessionId: SESSION, from: start, to: end, maxPatchBytes: 120,
  });
  assert.equal(diff.truncated, true);
  assert.equal(diff.summary.patchTruncated, true);
  assert.ok(diff.patch.length <= 120);
  assert.equal(diff.summary.fileCount, 1);

  await writeWorktreeBase(join(root, 'meta'), SESSION, start);
  assert.equal(await readWorktreeBase(join(root, 'meta'), SESSION), start);
  assert.equal(await readWorktreeBase(join(root, 'missing'), SESSION), '');
  assert.match(await readFile(join(root, 'meta', '.meta', SESSION + '.base'), 'utf8'), new RegExp(start));
});
