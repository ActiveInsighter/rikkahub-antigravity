// A protocol stop reason describes why one ACP turn ended. It is not by itself
// proof that the user's request completed, and it is independent of any
// verification commands the agent ran. Keep the mapping explicit so callers
// can display an incomplete turn instead of silently treating it as success.
const outcomes = {
  end_turn: { state: 'succeeded', completionKind: 'complete', retryable: false },
  cancelled: { state: 'canceled', completionKind: 'canceled', retryable: true },
  refusal: { state: 'failed', completionKind: 'refused', retryable: true },
  max_tokens: { state: 'interrupted', completionKind: 'incomplete', retryable: true },
  max_turn_requests: { state: 'interrupted', completionKind: 'incomplete', retryable: true },
  error: { state: 'failed', completionKind: 'error', retryable: true },
};

export function classifyStopReason(reason) {
  if (typeof reason === 'string' && Object.hasOwn(outcomes, reason)) return { reason, ...outcomes[reason] };
  return { reason: typeof reason === 'string' && reason ? reason.slice(0, 64) : 'unknown',
    state: 'failed', completionKind: 'unknown', retryable: true };
}
