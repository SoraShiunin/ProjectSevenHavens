'use strict';

// Compiles the opt-in fixtures, then runs one throwaway, loopback-only Spigot instance at a time.
// The packaged plugin, Spigot distribution and the operator's own EULA file must already exist.
const fs = require('node:fs');
const path = require('node:path');
const cp = require('node:child_process');
const net = require('node:net');
const crypto = require('node:crypto');
const { Client, wait } = require('./protocol/client.cjs');
const { offlineId } = require('./protocol/wire.cjs');

const specs = {
  owner: { auto: true, ok: 'OWNER_SETTINGS GENERATION_AND_RELOAD_PASS', restart: 'OWNER_SETTINGS RESTART_AND_RELOAD_PASS' },
  recovery: { ok: 'RECOVERY_CHECK SEED_PASS', restart: 'RECOVERY_CHECK RESTART_PASS' },
  stamina: { auto: true, ok: 'STAMINA_REGRESSION PASS' },
  config: { noHarness: true },
  storage: { noHarness: true },
  profile: { ops: 1, ok: 'PROFILE_CHECK RECONNECT_PASS', helpers: ['FeedbackChecks'] },
  packet: { ops: 1 },
  mobility: { ok: 'MOBILITY_CHECK PASS' },
  combat: { ok: 'COMBATCHECK ALL_PASS' },
  earth: { ops: 2, ok: 'EARTH_CHECK PASS', helpers: ['EquipmentRecoveryChecks', 'ColumnChecks'] },
  projectile: { ops: 2, ok: 'PROJECTILE_CHECK PASS' },
  water: { ops: 2, ok: 'WATERCHECK COMPLETE' },
  spirit: { ok: 'SPIRIT_CHECK PASS' },
  fields: { ok: 'FIELDS_CHECK PASS' },
};
const clients = ['AuditOne', 'AuditTwo'];
const allowlist = clients.map(name => {
  const id = offlineId(name).toString('hex');
  return { name, uuid: [id.slice(0, 8), id.slice(8, 12), id.slice(12, 16), id.slice(16, 20), id.slice(20)].join('-') };
});
const selected = process.argv.length > 2 ? [...new Set(process.argv.slice(2))] : Object.keys(specs);
const target = path.resolve(__dirname, '../target');
const plugin = path.join(target, 'ProjectSevenHavens-1.0.jar');
const javaArgs = [
  '-Xms192M', '-Xmx1088M', '-XX:+UseSerialGC', '-XX:ActiveProcessorCount=3', '-XX:TieredStopAtLevel=1',
  '--enable-native-access=ALL-UNNAMED', '-Dfile.encoding=UTF-8', '-Duser.language=en', '-Duser.country=US',
  '-Dhttp.proxyHost=127.0.0.1', '-Dhttp.proxyPort=1', '-Dhttps.proxyHost=127.0.0.1', '-Dhttps.proxyPort=1',
  '-jar', 'spigot.jar', 'nogui',
];
const check = (v, message) => { if (!v) throw Error(message); };
const hash = file => crypto.createHash('sha256').update(fs.readFileSync(file)).digest('hex');
const bin = tool => path.join(process.env.JAVA_HOME, 'bin', tool + (process.platform === 'win32' ? '.exe' : ''));
const put = (dir, file, body) => fs.writeFileSync(path.join(dir, file), body, { flag: 'wx' });
const copy = (src, dest) => fs.copyFileSync(src, dest, fs.constants.COPYFILE_EXCL);
let stopping = false;

function prepare() {
  check(selected.every(name => Object.hasOwn(specs, name)), 'Choose from ' + Object.keys(specs).join(', '));
  check(process.env.JAVA_HOME && process.env.PSH_TEST_SPIGOT && process.env.PSH_TEST_EULA,
    'Set JAVA_HOME, PSH_TEST_SPIGOT and PSH_TEST_EULA as described in docs/spigot-validation.md');
  check(fs.existsSync(plugin), 'Package the plugin with Maven first');
  const spigot = path.resolve(process.env.PSH_TEST_SPIGOT);
  const eula = fs.readFileSync(process.env.PSH_TEST_EULA, 'utf8');
  const properties = eula.split(/\r?\n/).map(line => line.trim()).filter(line => line && !/^[#!]/.test(line));
  check(properties.length === 1 && properties[0] === 'eula=true', 'Supply your own accepted eula.txt');
  const sha = hash(plugin);
  const serverHash = hash(spigot);
  const dir = fs.mkdtempSync(path.join(target, 'spigot-checks-'));
  console.log('Disposable files', dir);
  console.log('Spigot SHA-256', serverHash, '\nPlugin SHA-256', sha);
  const tools = (app, args) => cp.execFileSync(bin(app), args, { cwd: dir, stdio: 'inherit', windowsHide: true });
  tools('java', ['-version']);
  const suites = selected.filter(name => !specs[name].noHarness);
  if (suites.length) {
    tools('jar', ['xf', spigot, 'META-INF/libraries']);
    const sources = suites.map(name => {
      const home = path.join(__dirname, name);
      const manifest = fs.readFileSync(path.join(home, 'plugin.yml'), 'utf8');
      const main = manifest.match(/^main:\s*checks\.(\w+)/m)?.[1];
      check(main, 'Bad harness descriptor for ' + name);
      const classes = [main, ...(specs[name].helpers || [])];
      return { name, home, classes };
    });
    const classpath = [plugin, path.join(dir, 'META-INF/libraries', '*')].join(path.delimiter);
    tools('javac', ['-encoding', 'UTF-8', '-proc:none', '--release', '21', '-classpath', classpath, '-d', dir,
      ...sources.flatMap(({home, classes}) => classes.map(c => path.join(home, c + '.java')))]);
    for (const { name, home, classes: included } of sources) {
      const classes = fs.readdirSync(path.join(dir, 'checks'))
        .filter(f => included.some(c => f.startsWith(c + '$') || f === c + '.class'));
      for (const c of included) check(classes.includes(c + '.class'), 'Missing test class ' + c);
      tools('jar', ['cf', name + '.jar', '-C', home, 'plugin.yml', ...classes.map(f => 'checks/' + f)]);
    }
  }
  return { dir, eula, sha, serverHash, spigot };
}

async function freePort() {
  const socket = net.createServer();
  await new Promise((ok, fail) => socket.once('error', fail).listen(0, '127.0.0.1', ok));
  const port = socket.address().port;
  await new Promise((ok, fail) => socket.close(error => error ? fail(error) : ok()));
  return port;
}

async function run(name, { dir, sha, spigot, serverHash, eula }) {
  const spec = specs[name];
  const port = await freePort();
  const home = fs.mkdtempSync(path.join(dir, name + '-'));
  const plugins = path.join(home, 'plugins');
  fs.mkdirSync(plugins);
  const dest = path.join(plugins, name === 'config' ? 'ProjectSevenHavens+audit.jar' : path.basename(plugin));
  copy(plugin, dest);
  copy(spigot, path.join(home, 'spigot.jar'));
  check(hash(dest) === sha && hash(path.join(home, 'spigot.jar')) === serverHash, 'Artifact changed during checks');
  if (!spec.noHarness) copy(path.join(dir, name + '.jar'), path.join(plugins, name + 'Check.jar'));
  if (name === 'storage') require('./protocol/storage.cjs').seed(home);
  if (name === 'stamina') {
    const data = path.join(plugins, 'ProjectSevenHavens');
    fs.mkdirSync(data);
    copy(path.join(__dirname, 'stamina', 'migration.yml'), path.join(data, 'config.yml'));
  }
  put(home, 'eula.txt', eula);
  put(home, 'whitelist.json', JSON.stringify(allowlist) + '\n');
  put(home, 'server.properties', [
    'server-ip=127.0.0.1', 'server-port=' + port, 'online-mode=false', 'enforce-secure-profile=false',
    'motd=Disposable PSH validation', 'white-list=true', 'max-players=2', 'pvp=true', 'difficulty=normal',
    'view-distance=3', 'simulation-distance=3', 'spawn-protection=0', 'allow-flight=true', 'generate-structures=false',
    'level-type=minecraft:flat', 'level-name=audit', 'level-seed=871902', 'enable-query=false', 'enable-rcon=false',
    'enable-status=false', 'accepts-transfers=false', 'enable-jmx-monitoring=false', 'management-server-enabled=false',
    'allow-nether=false', 'max-tick-time=120000', 'gamemode=survival', 'max-chained-neighbor-updates=10000',
    'pause-when-empty-seconds=-1', 'sync-chunk-writes=false', 'broadcast-console-to-ops=false',
    'generator-settings={"biome":"minecraft:plains","layers":[{"block":"minecraft:bedrock","height":1},{"block":"minecraft:dirt","height":2},{"block":"minecraft:grass_block","height":1}]}',
    '',
  ].join('\n'));
  put(home, 'bukkit.yml', 'settings:\n  allow-end: false\n  spawn-radius: 0\nspawn-limits:\n  monsters: 0\n  animals: 0\n  water-animals: 0\n  ambient: 0\n');
  put(home, 'spigot.yml', 'settings:\n  bungeecord: false\nworld-settings:\n  default:\n    verbose: false\n');
  for (const phase of spec.restart ? [1, 2] : [1]) {
    check(!stopping, 'Interrupted');
    await pass({ name, spec, phase, port, home, dir, sha });
  }
}

async function pass({ name, spec, phase, port, home, dir, sha }) {
  const tag = phase === 1 ? name : name + '-restart';
  const expect = phase === 1 ? spec.ok : spec.restart;
  const props = fs.readFileSync(path.join(home, 'server.properties'), 'utf8').split(/\r?\n/);
  for (const key of ['server-ip=127.0.0.1', 'server-port=' + port, 'white-list=true', 'enable-rcon=false']) {
    check(props.includes(key), 'Isolation check failed for ' + key);
  }
  console.log('RUN', tag, port);
  const clientsHere = [];
  let serverLog = '';
  let gone = false;
  let movement;
  const child = cp.spawn(bin('java'), javaArgs, { cwd: home, windowsHide: true, stdio: 'pipe' });
  const exit = new Promise(resolve => {
    child.once('error', error => { gone = true; resolve({ error: error.message }); });
    child.once('close', (code, signal) => { gone = true; resolve({ code, signal }); });
  });
  for (const stream of [child.stdout, child.stderr]) {
    stream.setEncoding('utf8');
    stream.on('data', data => { serverLog += data.replace(/\r/g, '').replace(/\x1b\[[\d;]*m/g, ''); });
  }
  child.stdin.on('error', () => {}); // The two automatic harnesses initiate shutdown themselves.
  function cmd(line) {
    check(!gone && child.stdin.writable, 'Server already exited');
    child.stdin.write(line + '\n');
  }
  const read = () => serverLog;
  async function until(pattern, seconds = 150, from = 0) {
    const expiry = Date.now() + seconds * 1000;
    for (;;) {
      const match = pattern.exec(serverLog.slice(from));
      if (match) return match[0];
      check(!stopping && !gone && Date.now() < expiry, 'Stopped or timed out waiting for ' + pattern);
      await wait(100);
    }
  }

  const report = { name: tag, sha, server: path.basename(home), started: new Date().toISOString() };
  const botFile = path.join(home, 'client.jsonl');
  try {
    await until(/Done \(|OWNER_SETTINGS |STAMINA_REGRESSION /, 240);
    check(serverLog.includes('127.0.0.1:' + port), 'Server did not bind to the selected loopback port');
    check(serverLog.includes('Spigot version 4665-Spigot-bed90fc-227878d (MC: 26.3)'), 'Unexpected Spigot build');
    check(serverLog.includes('Enabling ProjectSevenHavens v1.0'), 'PSH did not enable');
    if (spec.auto) {
      await until(/_PASS|STAMINA_REGRESSION PASS|Stopping server|AssertionError|REGRESSION FAILED/, 55);
      for (let i = 0; i < 350 && !gone && !stopping; i++) await wait(100);
      check(gone && serverLog.includes(expect), 'Missing shutdown or marker ' + expect);
    } else {
      check(!serverLog.includes('Disabling ProjectSevenHavens'), 'PSH disabled early');
      if (name === 'storage') {
        await require('./protocol/storage.cjs').verify({ home, cmd, read, until });
      } else if (name === 'config') {
        await require('./protocol/config.cjs')({ home, cmd, until, read, wait, check });
      } else {
        for (const name of clients) clientsHere.push(new Client({ name, port, timeout: 60000 }));
        const [a, b] = clientsHere;
        const actionBars = new Map(clientsHere.map(client => [client, []]));
        const activity = new Map(clientsHere.map(client => [client, []]));
        if (name === 'earth') {
          for (const client of clientsHere) {
            client.on('dust', e => {
              if (e.rgb === 0xf2873a && Math.abs(e.size - .8) < .001) activity.get(client).push(e.point);
            });
          }
          movement = setInterval(() => {
            if (!serverLog.includes('EARTH_CHECK stage grounded earth observers')
                || serverLog.includes('EARTH_CHECK stage blind activity finished')) return;
            for (const client of clientsHere) {
              if (client.ready && client.loaded && !client.closing) client.move(0, 0, 0, true);
            }
          }, 55);
        }
        const rapidSounds = [], rapidParticles = [];
        if (name === 'combat') {
          b.on('sound', e => {
            if (e.holder === 1312 && e.category === 7 && Math.abs(e.volume - .58) < .001) rapidSounds.push(e);
          });
          b.on('crit', e => {
            if (e.count === 5 && Math.abs(e.spread[0] - .055) < .001) rapidParticles.push(e);
          });
        }
        for (const client of clientsHere) {
          for (const type of ['message', 'disconnect', 'ready', 'teleport', 'slot', 'velocity', 'health', 'boss']) {
            client.on(type, (value, channel) => {
              const event = { name: client.name, type, value, channel };
              if (channel === 'actionbar' && type === 'message') actionBars.get(client).push(value.replace(/§./g, ''));
              fs.appendFileSync(botFile, JSON.stringify(event) + '\n');
            });
          }
        }
        async function connect() {
          await Promise.all(clientsHere.map(c => c.connect()));
          await wait(1800);
          for (const c of clientsHere) check(c.ready, c.name + ' login failed: ' + c.reason);
        }
        await connect();
        for (let i = 0; i < (spec.ops || 0); i++) cmd('op ' + clientsHere[i].name);
        await wait(750);
        if (name === 'mobility') {
          // Acknowledge the harness positions. Do not synthesize a server-side jump or flight result.
          movement = setInterval(() => {
            if (!a.ready || !a.loaded || a.closing) return;
            const y = /MOBILITY_CHECK GROUND x=[^ ]+ y=(-?[0-9.]+)/.exec(serverLog)?.[1];
            if (y != null) a.move(0, 0, 0, Math.abs(a.position.y - Number(y)) < .06);
          }, 55);
        }
        if (name === 'packet') {
          await require('./protocol/packet.cjs')({ cmd, until, read, wait, check, a, b });
        } else {
          let from = serverLog.length;
          cmd(name + 'check start');
          if (name === 'profile') {
            const start = await until(/PROFILE_CHECK (?:START_PASS|FAILED|rejected)/, 150, from);
            check(start === 'PROFILE_CHECK START_PASS', start);
            await Promise.all(clientsHere.map(c => c.close()));
            await wait(1000);
            await connect();
            from = serverLog.length;
            cmd('profilecheck reconnect');
          }
          // Combat logs individual assertions before it restores the fixtures and emits the final status.
          const failure = name === 'combat' ? 'COMBATCHECK FAILED\\b'
            : '(?:PROFILE_CHECK|MOBILITY_CHECK|SPIRIT_CHECK|WATERCHECK|RECOVERY_CHECK|EARTH_CHECK|PROJECTILE_CHECK|FIELDS_CHECK) (?:FAILED|PARTIAL|FAIL\\b|rejected)';
          const result = await until(new RegExp(expect + '|' + failure), name === 'earth' ? 245 : 180, from);
          await wait(850);
          check(result === expect, result + ' (wanted ' + expect + ')');
          if (name === 'combat') {
            const hits = actionBars.get(b).flatMap(line => /^RapidPunch · (\d+)\/4 hits$/.exec(line)?.slice(1) || []);
            check(hits.slice(-9).join('') === '123412341', 'Wrong RapidPunch counters ' + hits.join(','));
            check(rapidSounds.length === hits.length && rapidParticles.length === hits.length,
              'RapidPunch effects ' + JSON.stringify({ hits, sounds: rapidSounds, particles: rapidParticles }));
            for (const [i, hit] of hits.entries())
              check(Math.abs(rapidSounds[i].pitch - (1.12 + (Number(hit) - 1) * .14)) < .001,
                'RapidPunch pitch did not match strike ' + hit);
            console.log('RapidPunch hit counters', hits.slice(-9).join(','), 'sounds', rapidSounds.length,
              'impacts', rapidParticles.length);
          }
          if (name === 'earth') {
            check(activity.get(a).length > 0 && activity.get(b).length === 0,
              'Unexpected private Tremorsense packets ' + JSON.stringify([activity.get(a), activity.get(b)]));
            console.log('Private active earth cues', activity.get(a).length, 'bystander', activity.get(b).length);
          }
          if (name === 'water') {
            const notices = actionBars.get(a);
            for (const prefix of ['WaterManipulation · Plantbending required', 'Torrent · 1/16 nearby plant blocks',
              'Torrent · 15/16 nearby plant blocks', 'OctopusForm · 1/16 nearby plant blocks']) {
              check(notices.some(line => line.startsWith(prefix)), 'No client action bar for ' + prefix);
              check(!actionBars.get(b).some(line => line.startsWith(prefix)), 'Source feedback leaked to second player');
            }
            console.log('Water source feedback delivered to caster only');
          }
        }
        check(a.ready && b.ready, 'Lost a client: ' + (a.reason || b.reason));
      }
    }
  } catch (error) {
    report.failure = error.message;
  } finally {
    clearInterval(movement);
    await Promise.allSettled(clientsHere.map(c => c.close()));
    if (!gone && !serverLog.includes('Stopping server')) {
      try { cmd('stop'); } catch { /* Wait for the process to close below. */ }
    }
    for (let i = 0; i < 600 && !gone; i++) await wait(100);
    if (!gone) { report.forced = true; child.kill('SIGTERM'); }
    const result = await exit;
    report.stopped = serverLog.includes('Stopping server') && serverLog.includes('Disabling ProjectSevenHavens')
      && !report.forced && result.code === 0;
    const lines = serverLog.split('\n');
    const errors = lines.filter(l => /ERROR\]|SEVERE|Could not (?:pass|enable|load)|AssertionError|Exception in thread/.test(l));
    const expected = name === 'config' ? errors.filter(l => l.includes('Cannot load config.yml')) : [];
    report.unexpectedErrors = errors.filter(l => !expected.includes(l));
    report.warnings = lines.filter(l => l.includes('WARN]')).length;
    report.ok = !report.failure && !stopping && report.stopped && !report.unexpectedErrors.length
      && expected.length === (name === 'config' ? 1 : 0);
    put(home, 'console-' + phase + '.txt', serverLog);
    fs.appendFileSync(path.join(dir, 'results.jsonl'), JSON.stringify(report) + '\n');
    console.log('RESULT', tag, report.ok ? 'PASS' : 'FAIL', 'stopped', report.stopped,
      'unexpected errors', report.unexpectedErrors.length, 'warnings', report.warnings);
    if (report.unexpectedErrors.length) console.error(report.unexpectedErrors.slice(0, 3));
  }
  check(report.ok, report.failure || 'Failed ' + tag + ' in ' + home);
}

async function main() {
  const environment = prepare();
  for (const signal of ['SIGINT', 'SIGTERM']) process.on(signal, () => { stopping = true; });
  let failures = 0;
  for (const suite of selected) {
    if (stopping) break;
    try { await run(suite, environment); }
    catch (error) { console.error(suite, error.message); failures++; }
  }
  if (stopping || failures) process.exitCode = 1;
}

main().catch(error => { console.error(error.message); process.exitCode = 1; });
