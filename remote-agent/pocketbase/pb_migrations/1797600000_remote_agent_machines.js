/* global migrate, Collection, RelationField, BoolField, TextField */

migrate(app => {
  const clients = app.findCollectionByNameOrId('aw_clients');
  const projects = app.findCollectionByNameOrId('aw_remote_projects');
  const sessions = app.findCollectionByNameOrId('aw_remote_sessions');
  const tasks = app.findCollectionByNameOrId('aw_remote_tasks');

  const relationDef = (name, collection, required = true) => ({
    name, type: 'relation', collectionId: collection.id, maxSelect: 1, required, cascadeDelete: false,
  });
  const relationField = (name, collection, required = true) =>
    new RelationField({ ...relationDef(name, collection, required) });
  const add = (collection, field) => {
    if (!collection.fields.getByName(field.name)) collection.fields.add(field);
  };

  const machines = new Collection({ name: 'aw_remote_machines', type: 'base', fields: [
    relationDef('owner', clients),
    { name: 'name', type: 'text', max: 120, required: true },
    // The credential is only read by the server-side Gateway hook. Collection
    // API rules stay closed; projections never include this field.
    { name: 'token', type: 'text', max: 256, required: true },
    { name: 'enabled', type: 'bool' },
    { name: 'lastSeen', type: 'number', onlyInt: true, min: 0 },
    { name: 'created', type: 'autodate', onCreate: true },
    { name: 'updated', type: 'autodate', onCreate: true, onUpdate: true },
  ], indexes: [
    'CREATE UNIQUE INDEX aw_remote_machine_name ON aw_remote_machines(owner, name)',
    'CREATE UNIQUE INDEX aw_remote_machine_token ON aw_remote_machines(token)',
  ] });
  app.save(machines);

  const bindings = new Collection({ name: 'aw_remote_project_bindings', type: 'base', fields: [
    relationDef('owner', clients),
    relationDef('project', projects),
    relationDef('machine', machines),
    { name: 'localRepoKey', type: 'text', max: 80, required: true },
    { name: 'enabled', type: 'bool' },
    { name: 'created', type: 'autodate', onCreate: true },
    { name: 'updated', type: 'autodate', onCreate: true, onUpdate: true },
  ], indexes: [
    'CREATE UNIQUE INDEX aw_remote_binding_project_machine ON aw_remote_project_bindings(project, machine)',
    'CREATE INDEX aw_remote_binding_machine ON aw_remote_project_bindings(machine, enabled)',
  ] });
  app.save(bindings);

  add(sessions, relationField('machine', machines, false));
  add(sessions, relationField('binding', bindings, false));
  add(sessions, new BoolField({ name: 'recoveryRequired' }));
  add(sessions, new TextField({ name: 'runtimeVersion', max: 64 }));
  app.save(sessions);

  add(tasks, relationField('machine', machines, false));
  add(tasks, relationField('binding', bindings, false));
  add(tasks, new TextField({ name: 'stopReason', max: 64 }));
  add(tasks, new TextField({ name: 'completionKind', max: 24 }));
  tasks.indexes = [...tasks.indexes, 'CREATE INDEX aw_remote_task_machine ON aw_remote_tasks(machine, state)'];
  app.save(tasks);
}, app => {
  for (const [name, fields] of [
    ['aw_remote_tasks', ['machine', 'binding', 'stopReason', 'completionKind']],
    ['aw_remote_sessions', ['machine', 'binding', 'recoveryRequired', 'runtimeVersion']],
  ]) {
    const collection = app.findCollectionByNameOrId(name);
    for (const field of fields) {
      if (collection.fields.getByName(field)) collection.fields.removeByName(field);
    }
    app.save(collection);
  }
  for (const name of ['aw_remote_project_bindings', 'aw_remote_machines']) {
    app.delete(app.findCollectionByNameOrId(name));
  }
});
