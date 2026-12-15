'use strict';

// Only the runner's newly created, empty plugin directory is eligible for seeding.
const fs = require('node:fs');
const path = require('node:path');
const assert = require('node:assert/strict');
const { DatabaseSync } = require('node:sqlite');
const row = ['00000000-0000-4000-8000-000000000073', 'AuditArchive', 'we;ExtraElement', 'true',
  'EarthBlast', 'WaterManipulation', 'ExtraBind'];
const grants = 'imh;ExtraSub';
const dbName = 'projectsevenhavens.db';
const expired = '00000000-0000-4000-8000-000000000074';

function seed(home) {
  const data = path.join(home, 'plugins', 'ProjectSevenHavens');
  fs.mkdirSync(data); // No recursive creation, no reuse of an existing plugin folder.
  fs.writeFileSync(path.join(data, 'energy-locks.tsv'),
    '# ProjectSevenHavens energy locks v1\n' + row[0] + '\tsevered\n' + expired + '\t1\n', { flag: 'wx' });
  const db = new DatabaseSync(path.join(data, dbName));
  try {
    db.exec('CREATE TABLE psh_players (uuid TEXT PRIMARY KEY, player TEXT, element TEXT, permaremoved TEXT, '
      + Array.from({ length: 9 }, (_, i) => 'slot' + (i + 1) + ' TEXT').join(', ') + ')');
    db.prepare('INSERT INTO psh_players (uuid, player, element, permaremoved, slot1, slot5, slot9) '
      + 'VALUES (?, ?, ?, ?, ?, ?, ?)').run(...row);
    // SQL metadata patterns treat an underscore as any character. Neither table belongs to PSH.
    db.exec("CREATE TABLE pshXboard (marker TEXT); INSERT INTO pshXboard VALUES ('keep');"
      + "CREATE TABLE pshXpresets (marker TEXT); INSERT INTO pshXpresets VALUES ('keep')");
  } finally {
    db.close();
  }
}

function inspect(home, first) {
  const file = path.join(home, 'plugins', 'ProjectSevenHavens', dbName);
  assert.ok(fs.statSync(file).isFile());
  const db = new DatabaseSync(file, { readOnly: !first });
  try {
    const results = db.prepare('SELECT uuid, player, element, permaremoved, slot1, slot5, slot9, subelement '
      + 'FROM psh_players').all();
    assert.equal(results.length, 1, 'profile count');
    const { uuid, player, element, permaremoved, slot1, slot5, slot9, subelement } = results[0];
    assert.deepEqual([uuid, player, element, permaremoved, slot1, slot5, slot9], row, 'profile changed');
    assert.equal(subelement, first ? null : grants, 'subelement migration or reload changed grants');
    const tables = new Set(db.prepare("SELECT name FROM sqlite_master WHERE type = 'table'").all().map(r => r.name));
    for (const name of ['psh_board', 'psh_presets', 'psh_cooldowns', 'psh_temp_elements']) {
      assert.ok(tables.has(name), 'missing exact table ' + name);
    }
    assert.equal(db.prepare('SELECT marker FROM pshXboard').get().marker, 'keep');
    assert.equal(db.prepare('SELECT marker FROM pshXpresets').get().marker, 'keep');
    if (first) assert.equal(db.prepare('UPDATE psh_players SET subelement = ? WHERE uuid = ?').run(grants, row[0]).changes, 1);
  } finally {
    db.close();
  }
}

async function verify({ home, cmd, read, until }) {
  inspect(home, true);
  const from = read().length;
  cmd('b reload');
  await until(/Reload complete/, 35, from);
  // Both identities are offline. Removing a saved sever must leave the separate permaremoval intact.
  cmd('b energy restore ' + expired);
  await until(/No active Energy restriction/, 10, from);
  cmd('b energy restore ' + row[0]);
  await until(/Energy restriction lifted/, 10, from);
  const restored = read().length;
  cmd('b energy restore ' + row[0]);
  await until(/No active Energy restriction/, 10, restored);
  inspect(home, false);
  console.log('PSH_STORAGE_PASS');
}

module.exports = { seed, verify };
