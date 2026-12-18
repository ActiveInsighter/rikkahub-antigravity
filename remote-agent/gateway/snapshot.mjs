import { execFile, spawn } from 'node:child_process';
import { mkdir, readFile, realpath, stat, writeFile } from 'node:fs/promises';
import { join } from 'node:path';
import { promisify } from 'node:util';

const exec = promisify(execFile);
const MAX_PATCH_BYTES = 48 * 1024;
const SNAPSHOT_EXCLUDES = [
  '.git',
  '.rikka-files-*/',
  'node_modules/',
  '.gradle/',
  '.cache/',
  'build/',
  'dist/',
  '.env',
  '.env.*',
  '*.pem',
  '*.key',
  'id_rsa',
  'id_rsa.*',
].join('\n') + '\n';

async function git(args, env, { timeout = 30000, maxBuffer = 2 * 1024 * 1024, signal } = {}) {
  const { stdout } = await exec('/usr/bin/git', args, { env, timeout, maxBuffer, signal });
  return stdout;
}

async function snapshotRepo(root, sessionId) {
  if (!/^[a-z0-9]{15}$/.test(sessionId)) throw new Error('Invalid snapshot session id');
  const gitDir = join(root, sessionId + '.git');
  await mkdir(root, { recursive: true, mode: 0o700 });
  let exists = false;
  try { exists = (await stat(gitDir)).isDirectory(); } catch {}
  if (!exists) {
    await mkdir(gitDir, { recursive: true, mode: 0o700 });
    await git(['init', '--bare', '-q', gitDir], process.env);
  }
  const infoDir = join(gitDir, 'info');
  await mkdir(infoDir, { recursive: true, mode: 0o700 });
  await writeFile(join(infoDir, 'exclude'), SNAPSHOT_EXCLUDES, { mode: 0o600 });
  return gitDir;
}

/**
 * Commit the current working tree contents into an independent bare snapshot
 * repository. The project's own branches, index and HEAD are never changed.
 */
export async function takeSnapshot({ root, sessionId, cwd, env = process.env, message = '' }) {
  const gitDir = await snapshotRepo(root, sessionId);
  const workTree = await realpath(cwd);
  const add = ['--git-dir', gitDir, '--work-tree', workTree, 'add', '-A', '--', '.'];
  await git(add, env, { timeout: 60000 });
  const tree = (await git(['--git-dir', gitDir, 'write-tree'], env)).trim();
  let parent = '';
  try {
    parent = (await git(['--git-dir', gitDir, 'rev-parse', '--verify', 'refs/rikka/current^{commit}'], env)).trim();
  } catch {
    parent = '';
  }
  const commitArgs = [
    '--git-dir', gitDir, '-c', 'user.name=Rikka Gateway', '-c', 'user.email=rikka-gateway@localhost',
    'commit-tree', tree,
  ];
  if (parent) commitArgs.push('-p', parent);
  commitArgs.push('-m', message || 'snapshot ' + sessionId);
  const commit = (await git(commitArgs, env)).trim();
  await git(['--git-dir', gitDir, 'update-ref', 'refs/rikka/current', commit], env);
  return commit;
}

function parseNameStatus(text) {
  const tokens = text.split('\0').filter((token, index, all) => index < all.length - 1 || token !== '');
  const files = [];
  for (let index = 0; index < tokens.length;) {
    const code = tokens[index++];
    if (!code) continue;
    const status = code[0];
    if (status === 'R' || status === 'C') {
      const from = tokens[index++];
      const to = tokens[index++];
      if (to !== undefined) files.push({ status: status === 'R' ? 'renamed' : 'copied', from, path: to });
    } else {
      const path = tokens[index++];
      if (path === undefined) break;
      files.push({
        status: status === 'A' ? 'added' : status === 'D' ? 'deleted' : status === 'T' ? 'type_changed' : 'modified',
        path,
      });
    }
  }
  return files;
}

function parseNumstat(text) {
  const tokens = text.split('\0');
  const stats = new Map();
  for (let index = 0; index < tokens.length;) {
    const token = tokens[index++];
    if (!token) continue;
    const match = /^(\d+|-)\t(\d+|-)\t(.*)$/.exec(token);
    if (!match) continue;
    let path = match[3];
    if (!path) {
      index += 1; // old path
      path = tokens[index++] || '';
    }
    stats.set(path, {
      additions: match[1] === '-' ? null : Number(match[1]),
      deletions: match[2] === '-' ? null : Number(match[2]),
    });
  }
  return stats;
}

function capturePatch(args, env, maxBytes) {
  return new Promise((resolve, reject) => {
    const child = spawn('/usr/bin/git', args, { env, stdio: ['ignore', 'pipe', 'pipe'] });
    const chunks = [];
    let size = 0;
    let truncated = false;
    let stderr = '';
    child.stdout.on('data', chunk => {
      if (size >= maxBytes) { truncated = true; return; }
      const remaining = maxBytes - size;
      if (chunk.length > remaining) {
        chunks.push(chunk.subarray(0, remaining));
        size = maxBytes;
        truncated = true;
      } else {
        chunks.push(chunk);
        size += chunk.length;
      }
    });
    child.stderr.on('data', chunk => { stderr = (stderr + chunk.toString('utf8')).slice(-2000); });
    child.on('error', reject);
    child.on('close', code => {
      if (code !== 0) reject(new Error('git diff failed: ' + stderr.trim()));
      else resolve({ patch: Buffer.concat(chunks).toString('utf8'), truncated });
    });
  });
}

/**
 * Compare two snapshots and return a compact summary plus a bounded unified patch.
 */
export async function snapshotDiff({ root, sessionId, from, to, env = process.env, maxPatchBytes = MAX_PATCH_BYTES }) {
  const gitDir = await snapshotRepo(root, sessionId);
  const fromCommit = await git(['--git-dir', gitDir, 'rev-parse', '--verify', from + '^{tree}'], env);
  const toCommit = await git(['--git-dir', gitDir, 'rev-parse', '--verify', to + '^{tree}'], env);
  const names = parseNameStatus(await git(
    ['--git-dir', gitDir, 'diff', '--name-status', '-z', '--find-renames', fromCommit.trim(), toCommit.trim(), '--'],
    env,
  ));
  const stats = parseNumstat(await git(
    ['--git-dir', gitDir, 'diff', '--numstat', '-z', '--find-renames', fromCommit.trim(), toCommit.trim(), '--'],
    env,
  ));
  let additions = 0;
  let deletions = 0;
  const allFiles = names.map(file => {
    const pair = stats.get(file.path) || { additions: null, deletions: null };
    if (pair.additions !== null) additions += pair.additions;
    if (pair.deletions !== null) deletions += pair.deletions;
    return { ...file, ...pair };
  }).sort((left, right) => left.path.localeCompare(right.path));
  const files = allFiles.slice(0, 50);
  const patch = await capturePatch(
    ['--git-dir', gitDir, 'diff', '--no-color', '--no-ext-diff', '--find-renames', '--unified=3',
      fromCommit.trim(), toCommit.trim(), '--'],
    env,
    maxPatchBytes,
  );
  const diffTruncated = allFiles.length !== files.length ||
    allFiles.some(file => file.additions === null) || patch.truncated;
  return {
    summary: {
      files,
      additions,
      deletions,
      fileCount: allFiles.length,
      truncated: diffTruncated,
      patchTruncated: patch.truncated,
    },
    patch: patch.patch,
    truncated: patch.truncated,
  };
}

/** Read the frozen base commit saved for a worktree, falling back to the repository base. */
export async function readWorktreeBase(root, sessionId) {
  try {
    const value = (await readFile(join(root, '.meta', sessionId + '.base'), 'utf8')).trim();
    if (/^[a-f0-9]{40,64}$/.test(value)) return value;
  } catch {}
  return '';
}

export async function writeWorktreeBase(root, sessionId, commit) {
  if (!/^[a-z0-9]{15}$/.test(sessionId) || !/^[a-f0-9]{40,64}$/.test(commit)) return;
  const dir = join(root, '.meta');
  await mkdir(dir, { recursive: true, mode: 0o700 });
  await writeFile(join(dir, sessionId + '.base'), commit + '\n', { mode: 0o600 });
}
