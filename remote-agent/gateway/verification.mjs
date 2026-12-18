import { spawn } from 'node:child_process';
import { StringDecoder } from 'node:string_decoder';

const MAX_OUTPUT_CHARS = 4_000;

function appendTail(current, chunk, limit = MAX_OUTPUT_CHARS) {
  const next = current + chunk;
  return next.length <= limit ? next : next.slice(next.length - limit);
}

function killGroup(child, signal) {
  if (!child.pid) return;
  try { process.kill(-child.pid, signal); }
  catch (error) { if (error.code !== 'ESRCH') throw error; }
}

/**
 * Execute one verification command under the Gateway service account and
 * return bounded output plus the real exit status. This is independent from
 * the agent's own narrative about whether tests passed.
 */
export async function runVerificationCommand(spec, { cwd, env, signal }) {
  const startedAt = Date.now();
  const command = typeof spec?.command === 'string' ? spec.command.trim() : '';
  const args = Array.isArray(spec?.args) ? spec.args.map(String) : [];
  const timeoutSeconds = Number.isSafeInteger(spec?.timeoutSeconds) && spec.timeoutSeconds > 0
    ? Math.min(spec.timeoutSeconds, 1800) : 600;
  if (!command) {
    return {
      command: '', args, exitCode: null, signal: null, durationMs: 0, timedOut: false,
      skipped: false, error: 'verification_command_invalid', stdout: '', stderr: '',
      outputTruncated: false,
    };
  }
  if (signal?.aborted) {
    return {
      command, args, exitCode: null, signal: null, durationMs: 0, timedOut: false,
      skipped: true, error: null, stdout: '', stderr: '', outputTruncated: false,
    };
  }
  return new Promise(resolve => {
    let child;
    try {
      child = spawn(command, args, {
        cwd, env, detached: true, stdio: ['ignore', 'pipe', 'pipe'], windowsHide: true,
      });
    } catch (error) {
      resolve({
        command, args, exitCode: null, signal: null, durationMs: Date.now() - startedAt, timedOut: false,
        skipped: false, error: error.code || 'verification_spawn_failed', stdout: '', stderr: '',
        outputTruncated: false,
      });
      return;
    }
    let stdout = '';
    let stderr = '';
    let outputTruncated = false;
    let stdoutChars = 0;
    let stderrChars = 0;
    let timedOut = false;
    let aborted = false;
    let spawnError = null;
    let settled = false;
    let killTimer = null;
    const stdoutDecoder = new StringDecoder('utf8');
    const stderrDecoder = new StringDecoder('utf8');
    const append = (current, chunk, totalChars) => {
      const next = appendTail(current, chunk);
      if (totalChars + chunk.length > MAX_OUTPUT_CHARS) outputTruncated = true;
      return next;
    };
    child.stdout?.on('data', chunk => {
      const text = stdoutDecoder.write(chunk);
      stdout = append(stdout, text, stdoutChars);
      stdoutChars += text.length;
    });
    child.stderr?.on('data', chunk => {
      const text = stderrDecoder.write(chunk);
      stderr = append(stderr, text, stderrChars);
      stderrChars += text.length;
    });

    const terminate = () => {
      try { killGroup(child, 'SIGTERM'); } catch {}
      killTimer = setTimeout(() => {
        try { killGroup(child, 'SIGKILL'); } catch {}
      }, 1000);
      killTimer.unref?.();
    };
    const timeout = setTimeout(() => {
      timedOut = true;
      terminate();
    }, timeoutSeconds * 1000);
    timeout.unref?.();
    const onAbort = () => {
      aborted = true;
      terminate();
    };
    signal?.addEventListener('abort', onAbort, { once: true });

    const finish = (code, exitSignal) => {
      if (settled) return;
      settled = true;
      clearTimeout(timeout);
      if (killTimer) clearTimeout(killTimer);
      signal?.removeEventListener('abort', onAbort);
      const stdoutTail = stdoutDecoder.end();
      const stderrTail = stderrDecoder.end();
      if (stdoutTail) {
        stdout = append(stdout, stdoutTail, stdoutChars);
        stdoutChars += stdoutTail.length;
      }
      if (stderrTail) {
        stderr = append(stderr, stderrTail, stderrChars);
        stderrChars += stderrTail.length;
      }
      resolve({
        command,
        args,
        exitCode: typeof code === 'number' ? code : null,
        signal: exitSignal || null,
        durationMs: Date.now() - startedAt,
        timedOut,
        skipped: false,
        error: spawnError,
        stdout,
        stderr,
        outputTruncated,
      });
    };
    child.once('error', error => {
      spawnError = error.code || 'verification_spawn_failed';
      finish(null, null);
    });
    child.once('close', (code, exitSignal) => finish(code, exitSignal));
    if (signal?.aborted) {
      aborted = true;
      terminate();
    }
  });
}

export async function runVerification({ specs, cwd, env, signal }) {
  const list = Array.isArray(specs) ? specs.slice(0, 5) : [];
  if (!list.length) return { state: 'skipped', commands: [] };
  const commands = [];
  for (const spec of list) {
    commands.push(await runVerificationCommand(spec, { cwd, env, signal }));
  }
  const failed = commands.some(item => item.skipped ? false : (
    item.error || item.timedOut || item.exitCode !== 0
  ));
  const ran = commands.some(item => !item.skipped);
  return { state: !ran ? 'skipped' : failed ? 'failed' : 'passed', commands };
}
