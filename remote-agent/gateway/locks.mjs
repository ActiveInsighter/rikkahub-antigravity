// Serialize work that can mutate the same session workspace inside one Gateway
// process. The database lease protects scheduling; this lock also protects the
// filesystem from an older process that is still shutting down after its lease
// was recovered by a newer claim.
export function createWorkspaceLocks() {
  const tails = new Map();

  return async function acquireWorkspaceLock(key, signal) {
    if (typeof key !== 'string' || !key) throw new Error('Workspace lock key is required');
    const previous = tails.get(key) || Promise.resolve();
    let resolveLock;
    const held = new Promise(resolve => { resolveLock = resolve; });
    const tail = previous.catch(() => {}).then(() => held);
    tails.set(key, tail);

    await previous.catch(() => {});
    const release = () => {
      resolveLock();
      if (tails.get(key) === tail) tails.delete(key);
    };
    if (signal?.aborted) {
      release();
      throw signal.reason instanceof Error ? signal.reason : new Error('Workspace lock aborted');
    }
    return release;
  };
}
