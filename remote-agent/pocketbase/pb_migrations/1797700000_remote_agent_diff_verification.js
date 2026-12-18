/* global migrate, TextField, NumberField, JSONField */

migrate(app => {
  const add = (collection, field) => {
    if (!collection.fields.getByName(field.name)) collection.fields.add(field);
  };

  const machines = app.findCollectionByNameOrId('aw_remote_machines');
  add(machines, new TextField({ name: 'runtimeVersion', max: 64 }));
  add(machines, new NumberField({ name: 'concurrency', onlyInt: true, min: 1, max: 8 }));
  add(machines, new JSONField({ name: 'agents', maxSize: 4096 }));
  app.save(machines);

  const tasks = app.findCollectionByNameOrId('aw_remote_tasks');
  add(tasks, new JSONField({ name: 'verification', maxSize: 65536 }));
  add(tasks, new TextField({ name: 'verificationState', max: 16 }));
  app.save(tasks);
}, app => {
  for (const [name, fields] of [
    ['aw_remote_tasks', ['verification', 'verificationState']],
    ['aw_remote_machines', ['runtimeVersion', 'concurrency', 'agents']],
  ]) {
    const collection = app.findCollectionByNameOrId(name);
    for (const field of fields) {
      if (collection.fields.getByName(field)) collection.fields.removeByName(field);
    }
    app.save(collection);
  }
});
