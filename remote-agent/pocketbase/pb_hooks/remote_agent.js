/* global Record, BadRequestError, NotFoundError, ApiError */

const projects = 'aw_remote_projects';
const sessions = 'aw_remote_sessions';
const tasks = 'aw_remote_tasks';
const events = 'aw_remote_events';
const machines = 'aw_remote_machines';
const bindings = 'aw_remote_project_bindings';
const active = ['running', 'canceling'];
const terminal = ['succeeded', 'failed', 'canceled', 'interrupted'];

function reject(message) { throw new BadRequestError(message); }
function conflict(message) { throw new ApiError(409, message); }
function forbidden(message) { throw new ApiError(403, message); }
function transaction(app, fn) {
  let result;
  app.runInTransaction(tx => { result = fn(tx); });
  return result;
}
function find(app, collection, filter, params, sort = '', limit = 1, offset = 0) {
  return app.findRecordsByFilter(collection, filter, sort, limit, offset, params);
}
function byId(app, collection, id) {
  if (!id) return null;
  return find(app, collection, 'id = {:id}', { id })[0] || null;
}
function owned(app, collection, id, owner) {
  const record = find(app, collection, 'id = {:id} && owner = {:owner}', { id, owner })[0];
  if (!record) throw new NotFoundError();
  return record;
}
function save(app, record, values) {
  for (const [key, value] of Object.entries(values)) record.set(key, value);
  app.save(record);
  return record;
}
function create(app, collection, values) {
  return save(app, new Record(app.findCollectionByNameOrId(collection)), values);
}
function visibleSession(record) {
  if (record.getBool('deleted')) throw new NotFoundError();
  return record;
}
function json(record, key, fallback) {
  return JSON.parse(record.getString(key) || 'null') ?? fallback;
}
function safeEqual(left, right) {
  if (typeof left !== 'string' || typeof right !== 'string' || left.length !== right.length) return false;
  let difference = 0;
  for (let index = 0; index < left.length; index += 1) {
    difference |= left.charCodeAt(index) ^ right.charCodeAt(index);
  }
  return difference === 0;
}
function projectView(record) {
  return { id: record.id, name: record.getString('name'), agents: json(record, 'agents', []) };
}
function machineView(app, record) {
  const owner = record.getString('owner');
  const rows = find(app, bindings, 'owner = {:owner} && machine = {:machine} && enabled = true',
    { owner, machine: record.id }, '+created,+id', 100);
  const available = [];
  for (const binding of rows) {
    const project = byId(app, projects, binding.getString('project'));
    if (!project?.getBool('enabled')) continue;
    available.push({
      projectId: project.id, name: project.getString('name'),
      agents: json(project, 'agents', []), localRepoKey: binding.getString('localRepoKey'),
    });
  }
  return {
    id: record.id, name: record.getString('name'), enabled: record.getBool('enabled'),
    lastSeen: record.getInt('lastSeen') || 0,
    runtimeVersion: record.getString('runtimeVersion') || null,
    concurrency: record.getInt('concurrency') || 0,
    agents: json(record, 'agents', []),
    projects: available,
  };
}
function sessionView(record) {
  return {
    id: record.id, projectId: record.getString('project'), agent: record.getString('agent'),
    title: record.getString('title'), pinned: record.getBool('pinned'), options: json(record, 'options', []),
    created: record.getString('created'), updated: record.getString('updated'),
    machineId: record.getString('machine') || null, recoveryRequired: record.getBool('recoveryRequired'),
    runtimeVersion: record.getString('runtimeVersion') || null,
  };
}
function taskView(record) {
  return {
    id: record.id, sessionId: record.getString('session'), machineId: record.getString('machine') || null,
    prompt: record.getString('prompt'), state: record.getString('state'), runAt: record.getInt('runAt'),
    retryOf: record.getString('retryOf') || null, config: json(record, 'config', {}),
    files: json(record, 'files', { inputs: [], outputs: [] }), cursor: record.getInt('cursor'),
    created: record.getString('created'), stopReason: record.getString('stopReason') || null,
    completionKind: record.getString('completionKind') || null,
    verification: json(record, 'verification', []),
    verificationState: record.getString('verificationState') || null,
    pendingApproval: record.getString('approvalId') && !record.getString('decision') ?
      { id: record.getString('approvalId'), options: json(record, 'approvalOptions', []) } : null,
  };
}
function checkedText(value, max, name) {
  if (typeof value !== 'string' || !value.trim() || value.length > max) reject('Invalid ' + name);
  return value;
}
function keys(body) {
  if (!/^[A-Za-z0-9_-]{16,80}$/.test(body.requestKey || '')) reject('Invalid idempotency key');
  return body.requestKey;
}
function taskConfig(config) {
  if (config == null) return {};
  if (typeof config !== 'object' || Array.isArray(config)) reject('Invalid configuration');
  const result = {};
  for (const key of ['model', 'thought_level']) {
    if (config[key] !== undefined) result[key] = checkedText(config[key], 256, key);
  }
  return result;
}
function taskVerification(input) {
  if (input == null) return [];
  if (!Array.isArray(input) || input.length > 5) reject('At most five verification commands are supported');
  return input.map(spec => {
    if (!spec || typeof spec !== 'object' || Array.isArray(spec)) reject('Invalid verification command');
    const command = checkedText(spec.command, 500, 'verification command').trim();
    const args = spec.args ?? [];
    if (!Array.isArray(args) || args.length > 20 ||
      !args.every(arg => typeof arg === 'string' && arg.length <= 500)) {
      reject('Invalid verification arguments');
    }
    const timeoutSeconds = spec.timeoutSeconds ?? 600;
    if (!Number.isSafeInteger(timeoutSeconds) || timeoutSeconds < 1 || timeoutSeconds > 1800) {
      reject('Invalid verification timeout');
    }
    return { command, args: [...args], timeoutSeconds };
  });
}
function taskFiles(files) {
  if (files == null) return { inputs: [], outputs: [] };
  if (typeof files !== 'object' || Array.isArray(files)) reject('Invalid files');
  const inputs = files.inputs ?? [];
  const outputs = files.outputs ?? [];
  const safeSegment = /^[A-Za-z0-9_][A-Za-z0-9_.-]{0,79}$/;
  if (!Array.isArray(inputs) || inputs.length > 5 || !Array.isArray(outputs) || outputs.length > 5) {
    reject('At most five input files or output paths are supported');
  }
  const normalizedInputs = inputs.map(input => {
    if (!input || typeof input.id !== 'string' || !/^[a-f0-9-]{36}$/.test(input.id) ||
      typeof input.name !== 'string' || !safeSegment.test(input.name)) reject('Invalid input file');
    return { id: input.id, name: input.name };
  });
  if (new Set(normalizedInputs.map(input => input.name)).size !== inputs.length) reject('Duplicate input name');
  for (const path of outputs) {
    if (typeof path !== 'string' || path.length > 240 ||
      !path.split('/').every(part => safeSegment.test(part))) reject('Invalid output path');
  }
  if (new Set(outputs).size !== outputs.length) reject('Duplicate output path');
  return { inputs: normalizedInputs, outputs };
}
function requireProject(app, id, owner, agent) {
  const project = owned(app, projects, id, owner);
  if (!project.getBool('enabled') || !json(project, 'agents', []).includes(agent)) {
    throw new NotFoundError();
  }
  return project;
}
function machineSupportsAgent(machine, agent) {
  const capabilities = json(machine, 'agents', []);
  return !Array.isArray(capabilities) || capabilities.length === 0 || capabilities.includes(agent);
}
function resolveBinding(app, owner, project, agent, requestedMachine) {
  if (requestedMachine !== undefined && requestedMachine !== null && requestedMachine !== '') {
    if (typeof requestedMachine !== 'string' || !/^[a-z0-9]{15}$/.test(requestedMachine)) {
      reject('Invalid machineId');
    }
    const machine = owned(app, machines, requestedMachine, owner);
    if (!machine.getBool('enabled') || !machineSupportsAgent(machine, agent)) throw new NotFoundError();
    const binding = find(app, bindings,
      'owner = {:owner} && project = {:project} && machine = {:machine} && enabled = true',
      { owner, project: project.id, machine: machine.id })[0];
    if (!binding) throw new NotFoundError();
    return { machine, binding };
  }
  // Existing single-machine clients can omit machineId while there is only one
  // enabled binding. Once a project is available on more than one machine the
  // choice must be explicit so the server can prove where the work will run.
  const rows = find(app, bindings, 'owner = {:owner} && project = {:project} && enabled = true',
    { owner, project: project.id }, '+created,+id', 10);
  const candidates = rows.filter(row => {
    const machine = byId(app, machines, row.getString('machine'));
    return machine?.getBool('enabled') && machine.getString('owner') === owner &&
      machineSupportsAgent(machine, agent);
  });
  if (!candidates.length) throw new NotFoundError();
  if (candidates.length > 1) conflict('machineId is required for a project available on multiple machines');
  const machine = owned(app, machines, candidates[0].getString('machine'), owner);
  return { machine, binding: candidates[0] };
}
function requireSessionBinding(app, owner, session) {
  const project = requireProject(app, session.getString('project'), owner, session.getString('agent'));
  const machineId = session.getString('machine');
  const bindingId = session.getString('binding');
  if (!machineId || !bindingId) conflict('Session has no machine binding');
  const machine = owned(app, machines, machineId, owner);
  if (!machine.getBool('enabled')) conflict('Session machine is disabled');
  if (!machineSupportsAgent(machine, session.getString('agent'))) conflict('Session agent is not supported by this machine');
  const binding = find(app, bindings,
    'id = {:id} && owner = {:owner} && project = {:project} && machine = {:machine} && enabled = true',
    { id: bindingId, owner, project: project.id, machine: machine.id })[0];
  if (!binding) conflict('Session machine binding is disabled');
  return { project, machine, binding };
}
function requireMachine(app, machineAuth) {
  if (!machineAuth || typeof machineAuth.id !== 'string' || !/^[a-z0-9]{15}$/.test(machineAuth.id) ||
    typeof machineAuth.token !== 'string' || !machineAuth.token || machineAuth.token.length > 256) {
    forbidden('Invalid machine credentials');
  }
  const machine = byId(app, machines, machineAuth.id);
  if (!machine || !machine.getBool('enabled') || !safeEqual(machine.getString('token'), machineAuth.token)) {
    forbidden('Invalid machine credentials');
  }
  return machine;
}
function touchMachine(app, machine, now) {
  if (machine.getInt('lastSeen') < now - 5000) save(app, machine, { lastSeen: now });
}
function updateMachineCapabilities(app, machine, info, now) {
  if (!info || typeof info !== 'object' || Array.isArray(info)) return;
  const values = {};
  if (typeof info.version === 'string' && info.version.trim() && info.version.length <= 64 &&
    info.version !== machine.getString('runtimeVersion')) {
    values.runtimeVersion = info.version.trim();
  }
  if (Number.isSafeInteger(info.concurrency) && info.concurrency >= 1 && info.concurrency <= 8 &&
    info.concurrency !== machine.getInt('concurrency')) {
    values.concurrency = info.concurrency;
  }
  if (Array.isArray(info.agents) && info.agents.length <= 32 &&
    info.agents.every(agent => typeof agent === 'string' && /^[A-Za-z0-9_.-]{1,40}$/.test(agent)) &&
    JSON.stringify(info.agents) !== JSON.stringify(json(machine, 'agents', []))) {
    values.agents = info.agents;
  }
  if (Object.keys(values).length) save(app, machine, { ...values, lastSeen: now });
}
function newTask(tx, owner, session, body, source) {
  const requestKey = keys(body);
  const prompt = source ? source.getString('prompt') : checkedText(body.prompt, 48000, 'prompt');
  const config = source ? json(source, 'config', {}) : taskConfig(body.config);
  const files = taskFiles(source ? json(source, 'files', null) : body.files);
  const verification = source ? json(source, 'verification', []) : taskVerification(body.verification);
  const requestedTime = body.runAt ?? 0;
  const retryOf = source?.id || '';
  const existing = find(tx, tasks, 'owner = {:owner} && requestKey = {:requestKey}', { owner, requestKey })[0];
  if (existing) {
    if (existing.getString('session') !== session.id || existing.getString('prompt') !== prompt ||
      JSON.stringify(json(existing, 'config', {})) !== JSON.stringify(config) ||
      JSON.stringify(json(existing, 'files', { inputs: [], outputs: [] })) !== JSON.stringify(files) ||
      JSON.stringify(json(existing, 'verification', [])) !== JSON.stringify(verification) ||
      existing.getInt('runAt') !== requestedTime || existing.getString('retryOf') !== retryOf) {
      conflict('Idempotency key already used with different arguments');
    }
    return taskView(existing);
  }
  if (!Number.isSafeInteger(requestedTime) || requestedTime < 0 ||
    requestedTime > Date.now() + 365 * 86400000) reject('Invalid scheduled time');
  if (session.getBool('recoveryRequired')) {
    conflict('Session requires recovery before another task can run');
  }
  const { project, machine, binding } = requireSessionBinding(tx, owner, session);
  const pending = find(tx, tasks, 'owner = {:owner} && (state = "scheduled" || state = "queued")', { owner }, '', 100);
  if (pending.length >= 100) throw new ApiError(429, 'Too many pending tasks');
  return taskView(create(tx, tasks, { owner, session: session.id, project: project.id,
    machine: machine.id, binding: binding.id, requestKey, prompt, config, files, verification,
    retryOf, runAt: requestedTime, state: 'scheduled', verificationState: '' }));
}

function publicRequest(e) {
  const app = e.app;
  const owner = e.auth.id;
  const method = e.request.method;
  const path = e.request.pathValue('path').split('/');
  const [group, id, action, approvalId] = path;
  const body = method === 'POST' ? (e.requestInfo().body || {}) : {};
  const query = e.request.url.query();
  const page = Number(query.get('page') || 1);
  if (!Number.isSafeInteger(page) || page < 1 || page > 10000) reject('Invalid page');
  const pageOf = (collection, filter, params, sort, view) => {
    const rows = find(app, collection, filter, params, sort, 51, (page - 1) * 50);
    return { items: rows.slice(0, 50).map(view), nextPage: rows.length > 50 ? page + 1 : null };
  };
  if (method === 'GET') {
    if (group === 'identity' && path.length === 1) return {
      id: owner, enrolled: Boolean(find(app, projects, 'owner = {:owner} && enabled = true', { owner }).length),
    };
    if (group === 'machines' && path.length === 1) {
      const rows = find(app, machines, 'owner = {:owner} && enabled = true', { owner }, '+name,+id', 51, (page - 1) * 50);
      return { items: rows.slice(0, 50).map(record => machineView(app, record)),
        nextPage: rows.length > 50 ? page + 1 : null };
    }
    if (group === 'projects' && path.length === 1) {
      return pageOf(projects, 'owner = {:owner} && enabled = true', { owner }, '+name,+id', projectView);
    }
    if (group === 'sessions' && path.length === 1) {
      return pageOf(sessions, 'owner = {:owner} && deleted = false', { owner }, '-created,-id', record => {
        const task = find(app, tasks, 'session = {:session}', { session: record.id }, '-created,-id')[0];
        return {
          ...sessionView(record),
          latestTask: task ? { id: task.id, state: task.getString('state'), created: task.getString('created') } : null,
        };
      });
    }
    if (group === 'sessions' && path.length === 2) return sessionView(visibleSession(owned(app, sessions, id, owner)));
    if (group === 'sessions' && path.length === 3 && action === 'tasks') {
      visibleSession(owned(app, sessions, id, owner));
      return pageOf(tasks, 'owner = {:owner} && session = {:id}', { owner, id }, '-created,-id', taskView);
    }
    if (group === 'tasks' && path.length === 2) return taskView(owned(app, tasks, id, owner));
    if (group === 'tasks' && path.length === 3 && action === 'diff') {
      const task = owned(app, tasks, id, owner);
      const row = find(app, events, 'task = {:id} && type = "diff"', { id }, '-sequence', 1)[0];
      if (!row) return { taskId: task.id, available: false };
      const data = json(row, 'data', null) || {};
      return { ...data, taskId: task.id, available: data.available !== false };
    }
    if (group === 'tasks' && path.length === 3 && action === 'events') {
      const task = owned(app, tasks, id, owner);
      const after = Number(query.get('after') || 0);
      if (!Number.isSafeInteger(after) || after < 0) reject('Invalid cursor');
      const rows = find(app, events, 'task = {:id} && sequence > {:after} && sequence <= {:cursor}',
        { id, after, cursor: task.getInt('cursor') }, '+sequence', 50);
      const items = rows.map(row => ({
        sequence: row.getInt('sequence'), type: row.getString('type'), data: json(row, 'data', null),
      }));
      const cursor = items.length ? items[items.length - 1].sequence : after;
      return { items, cursor, state: task.getString('state'),
        done: terminal.includes(task.getString('state')) && cursor >= task.getInt('cursor') };
    }
    throw new NotFoundError();
  }
  return transaction(app, tx => {
    if (group === 'sessions' && path.length === 1) {
      const agent = checkedText(body.agent, 40, 'agent');
      const title = checkedText(body.title, 120, 'title');
      const project = requireProject(tx, body.projectId || '', owner, agent);
      const { machine, binding } = resolveBinding(tx, owner, project, agent, body.machineId);
      const requestKey = keys(body);
      const existing = find(tx, sessions, 'owner = {:owner} && requestKey = {:requestKey}', { owner, requestKey })[0];
      if (existing) {
        visibleSession(existing);
        const originalTitle = existing.getString('originalTitle') || existing.getString('title');
        if (existing.getString('project') !== project.id || existing.getString('agent') !== agent ||
          existing.getString('machine') !== machine.id || existing.getString('binding') !== binding.id ||
          originalTitle !== title) {
          conflict('Idempotency key already used with different arguments');
        }
        return sessionView(existing);
      }
      return sessionView(create(tx, sessions, { owner, project: project.id, agent, title, requestKey,
        machine: machine.id, binding: binding.id, recoveryRequired: false }));
    }
    if (group === 'sessions' && path.length === 3 && action === 'tasks') {
      return newTask(tx, owner, visibleSession(owned(tx, sessions, id, owner)), body);
    }
    if (group === 'sessions' && path.length === 3 && action === 'metadata') {
      const session = visibleSession(owned(tx, sessions, id, owner));
      if (body.title !== undefined) {
        const title = checkedText(body.title, 120, 'title');
        if (!session.getString('originalTitle')) session.set('originalTitle', session.getString('title'));
        session.set('title', title);
      }
      if (body.pinned !== undefined) {
        if (typeof body.pinned !== 'boolean') reject('Invalid pinned value');
        session.set('pinned', body.pinned);
      }
      tx.save(session);
      return sessionView(session);
    }
    if (group === 'sessions' && path.length === 3 && action === 'delete') {
      const session = owned(tx, sessions, id, owner);
      const pending = find(tx, tasks,
        'session = {:id} && (state = "scheduled" || state = "queued" || state = "running" || state = "canceling")',
        { id })[0];
      if (pending) conflict('Cancel the active session tasks before deleting');
      if (!session.getBool('deleted')) save(tx, session, { deleted: true });
      return { id, deleted: true };
    }
    if (group === 'sessions' && path.length === 3 && action === 'recover') {
      const session = owned(tx, sessions, id, owner);
      if (body.confirm !== true) reject('Recovery confirmation is required');
      return sessionView(save(tx, session, { recoveryRequired: false }));
    }
    if (group !== 'tasks') throw new NotFoundError();
    const task = owned(tx, tasks, id, owner);
    const state = task.getString('state');
    if (path.length === 3 && action === 'cancel') {
      if (state === 'scheduled' || state === 'queued') save(tx, task, { state: 'canceled' });
      if (state === 'running') save(tx, task, { state: 'canceling' });
      return taskView(task);
    }
    if (path.length === 3 && action === 'retry') {
      if (!['failed', 'canceled', 'interrupted'].includes(state)) conflict('Task cannot be retried');
      return newTask(tx, owner, visibleSession(owned(tx, sessions, task.getString('session'), owner)), body, task);
    }
    if (path.length === 4 && action === 'approvals') {
      if (state !== 'running' || task.getString('approvalId') !== approvalId) conflict('Approval is closed');
      const choice = json(task, 'approvalOptions', []).find(option => option.optionId === body.optionId);
      if (!choice) reject('Invalid approval option');
      const decision = task.getString('decision');
      if (decision && decision !== choice.optionId) conflict('Approval already decided');
      if (!decision) save(tx, task, { decision: choice.optionId });
      return taskView(task);
    }
    throw new NotFoundError();
  });
}

function append(tx, task, list) {
  let cursor = task.getInt('cursor');
  for (const item of list) {
    create(tx, events, { task: task.id, sequence: ++cursor, type: item.type, data: item.data });
  }
  return cursor;
}
function clearApproval() { return { approvalId: '', approvalOptions: [], decision: '' }; }

function expireStale(tx, owner, now, machineId = '') {
  let filter = '(state = "running" || state = "canceling") && leaseUntil <= {:now}';
  const params = { now };
  if (owner) { filter += ' && owner = {:owner}'; params.owner = owner; }
  if (machineId) { filter += ' && machine = {:machine}'; params.machine = machineId; }
  const stale = find(tx, tasks, filter, params, '+leaseUntil,+id', 100);
  for (const task of stale) {
    const cursor = append(tx, task, [
      { type: 'stop', data: { reason: 'interrupted', completionKind: 'interrupted', retryable: true } },
      { type: 'error', data: { code: 'execution_interrupted' } },
    ]);
    save(tx, task, { ...clearApproval(), cursor, state: 'interrupted', leaseUntil: 0, completionKind: 'interrupted' });
    const session = byId(tx, sessions, task.getString('session'));
    if (session) save(tx, session, { recoveryRequired: true });
  }
  return stale.length;
}

function internalRequest(e, operation, machineAuth) {
  const body = e.requestInfo().body || {};
  const now = Date.now();
  return transaction(e.app, tx => {
    if (operation === 'dispatch' || operation === 'reconcile') {
      const interrupted = operation === 'reconcile' ? expireStale(tx, '', now) : 0;
      const recordFilter = operation === 'dispatch' ? ' && id = {:id}' : '';
      const due = find(tx, tasks, 'state = "scheduled" && runAt <= {:now}' + recordFilter,
        operation === 'dispatch' ? { now, id: body.id || '' } : { now }, '+runAt,+created,+id', 100);
      for (const task of due) save(tx, task, { state: 'queued' });
      return { dispatched: due.length, interrupted };
    }
    const machine = requireMachine(tx, machineAuth);
    const owner = machine.getString('owner');
    if (operation === 'claim') {
      if (body.owner !== owner || !/^[a-z0-9-]{36}$/.test(body.execution || '')) {
        reject('Invalid execution identity');
      }
      updateMachineCapabilities(tx, machine, body.machine, now);
      expireStale(tx, owner, now, machine.id);
      const queue = find(tx, tasks, 'owner = {:owner} && machine = {:machine} && state = "queued"',
        { owner, machine: machine.id }, '+created,+id', 100);
      for (const task of queue) {
        const sessionId = task.getString('session');
        const session = byId(tx, sessions, sessionId);
        if (!session || session.getString('machine') !== machine.id ||
          session.getString('binding') !== task.getString('binding')) {
          const cursor = append(tx, task, [{ type: 'error', data: { code: 'binding_revoked' } }]);
          save(tx, task, { state: 'failed', cursor, completionKind: 'failed' });
          continue;
        }
        if (session.getBool('recoveryRequired')) continue;
        if (find(tx, tasks, 'session = {:sessionId} && (state = "running" || state = "canceling")',
          { sessionId }).length) continue;
        const binding = find(tx, bindings,
          'id = {:id} && owner = {:owner} && machine = {:machine} && project = {:project} && enabled = true',
          { id: session.getString('binding'), owner, machine: machine.id, project: session.getString('project') })[0];
        const project = binding ? byId(tx, projects, binding.getString('project')) : null;
        if (!binding || !project?.getBool('enabled') || !json(project, 'agents', []).includes(session.getString('agent')) ||
          !machineSupportsAgent(machine, session.getString('agent'))) {
          const code = binding && project?.getBool('enabled') && json(project, 'agents', []).includes(session.getString('agent'))
            ? 'unsupported_agent' : 'project_access_revoked';
          const cursor = append(tx, task, [{ type: 'error', data: { code } }]);
          save(tx, task, { state: 'failed', cursor, completionKind: 'failed' });
          continue;
        }
        save(tx, task, { state: 'running', execution: body.execution, leaseUntil: now + 30000,
          stopReason: '', completionKind: '', verificationState: '' });
        touchMachine(tx, machine, now);
        return { task: taskView(task), session: sessionView(session),
          workspaceKey: binding.getString('localRepoKey') || project.getString('workspaceKey'),
          nativeId: session.getString('nativeId') };
      }
      return {};
    }
    const task = find(tx, tasks, 'id = {:id} && owner = {:owner} && machine = {:machine}',
      { id: body.id || '', owner, machine: machine.id })[0];
    if (!task) throw new NotFoundError();
    const state = task.getString('state');
    if (operation === 'finish' && terminal.includes(state) && task.getString('execution') === body.execution) {
      return taskView(task);
    }
    if (!active.includes(state) || task.getString('execution') !== body.execution || task.getInt('leaseUntil') <= now) {
      conflict('Execution lease lost');
    }
    if (operation === 'heartbeat') {
      save(tx, task, { leaseUntil: now + 30000 });
      touchMachine(tx, machine, now);
      return { state, decision: task.getString('decision') };
    }
    if (operation === 'events') {
      // Validate contiguous batches and allow a response-lost write to be acknowledged again.
      const cursor = task.getInt('cursor');
      const count = Array.isArray(body.items) ? body.items.length : 0;
      if (!count || count > 50 || !Number.isSafeInteger(body.after) || body.after < 0) reject('Invalid events');
      if (cursor === body.after + count) return { cursor, state };
      if (cursor !== body.after) conflict('Event cursor changed');
      return { cursor: save(tx, task, { cursor: append(tx, task, body.items) }).getInt('cursor'), state };
    }
    if (operation === 'session') {
      const session = byId(tx, sessions, task.getString('session'));
      if (!session || session.getString('machine') !== machine.id) throw new NotFoundError();
      const values = { nativeId: checkedText(body.nativeId, 2048, 'native session ID'), options: body.options || [] };
      if (typeof body.runtimeVersion === 'string' && body.runtimeVersion && body.runtimeVersion.length <= 64) {
        values.runtimeVersion = body.runtimeVersion;
      }
      save(tx, session, values);
      return { state };
    }
    if (operation === 'approval') {
      if (state !== 'running' || task.getString('approvalId')) conflict('Cannot open approval');
      const cursor = append(tx, task, [{ type: 'approval', data: body.approval }]);
      save(tx, task, { cursor, approvalId: body.approval.id, approvalOptions: body.approval.options, decision: '' });
      return { cursor };
    }
    if (operation === 'clearApproval') {
      if (task.getString('approvalId') === body.approvalId) save(tx, task, clearApproval());
      return { state };
    }
    if (operation === 'finish') {
      if (!terminal.includes(body.state)) reject('Invalid completion state');
      const stopReason = typeof body.stopReason === 'string' && body.stopReason.length <= 64 ? body.stopReason : '';
      const verificationState = typeof body.verificationState === 'string' &&
        ['', 'passed', 'failed', 'skipped'].includes(body.verificationState) ? body.verificationState : '';
      let completionKind = typeof body.completionKind === 'string' && /^[a-z_]{1,24}$/.test(body.completionKind)
        ? body.completionKind : '';
      const nextState = state === 'canceling' ? 'canceled' : body.state;
      if (nextState === 'canceled') completionKind = 'canceled';
      if (!completionKind) completionKind = nextState === 'interrupted' ? 'interrupted' : 'complete';
      const cursor = body.result ? append(tx, task, [body.result]) : task.getInt('cursor');
      const saved = save(tx, task, { ...clearApproval(), cursor, leaseUntil: 0, state: nextState,
        stopReason, completionKind, verificationState });
      if (nextState === 'interrupted' && completionKind === 'interrupted') {
        const session = byId(tx, sessions, task.getString('session'));
        if (session) save(tx, session, { recoveryRequired: true });
      }
      touchMachine(tx, machine, now);
      return taskView(saved);
    }
    throw new NotFoundError();
  });
}

module.exports = { publicRequest, internalRequest };
