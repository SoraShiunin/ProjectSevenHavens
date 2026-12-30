'use strict';

// Compile fixtures once. Each worker uses a different throwaway, loopback-only Spigot instance.
// The packaged plugin, Spigot distribution and the operator's own EULA file must already exist.
const fs = require('node:fs');
const path = require('node:path');
const cp = require('node:child_process');
const net = require('node:net');
const os = require('node:os');
const crypto = require('node:crypto');
const { Client, wait } = require('./protocol/client.cjs');
const { offlineId } = require('./protocol/wire.cjs');

// Use only the two known offline distributions, selected before creating any server.
const releases = {
  'dfe27886121b411bcb222d4fb5d2adf2b9adc85629db3d3db4474f79a64ee13d': { protocol: 777, banner: '4665-Spigot-bed90fc-227878d (MC: 26.3)' },
  '0e63d4b974baeb30238d8db9aecba9249b0d5066e2917359b62575621cb5c8af': { protocol: 779, banner: '4682-Spigot-1e5f116-0b284fe (MC: 26.4.1)' },
};
const specs = {
  owner: { auto: true, ok: 'OWNER_SETTINGS GENERATION_AND_RELOAD_PASS', restart: 'OWNER_SETTINGS RESTART_AND_RELOAD_PASS' },
  recovery: { ok: 'RECOVERY_CHECK SEED_PASS', restart: 'RECOVERY_CHECK RESTART_PASS' },
  stamina: { auto: true, ok: 'STAMINA_REGRESSION PASS' },
  config: { noHarness: true },
  badsettings: { noHarness: true, reject: 'Cannot load presets.yml (InvalidConfigurationException)' },
  blockedlibrary: { noHarness: true, reject: 'Blood is required. Cannot enable ProjectSevenHavens.' },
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
  elements: { ops: 2, ok: 'ELEMENTS_CHECK PASS', helpers: ['RegistrySimulation','TeamSimulation'] },
  extended: { ops: 2, ok: 'WILDS_CHECK PASS', timeout: 360, harness: 'wilds' },
  wilds: { ops: 2, ok: 'WILDS_CHECK PASS', timeout: 360, helpers: [
    'TeamWaterChecks', 'TeamGuardChecks', 'TeamFlameChecks', 'TeamEarthChecks',
    'UndertowChecks', 'AirExtraChecks', 'ChiExtraChecks', 'EarthExtraChecks',
    'FireExtraChecks', 'WaterExtraChecks', 'DarkCastChecks', 'DarkStateChecks',
    'LightCastChecks', 'LightStateChecks', 'PrimalChecks', 'SpiritMotionChecks',
    'SpiritExtraChecks',
    'RosterChecks', 'AirChecks', 'TideChecks', 'IceChecks', 'BloodChecks', 'EarthChecks',
    'ShapeChecks', 'MetalChecks', 'FireChecks', 'HeatChecks', 'ChiChecks', 'AvatarChecks',
  ] },
};
const clients = ['AuditOne', 'AuditTwo'];
const allowlist = clients.map(name => {
  const id = offlineId(name).toString('hex');
  return { name, uuid: [id.slice(0, 8), id.slice(8, 12), id.slice(12, 16), id.slice(16, 20), id.slice(20)].join('-') };
});
function selectSuites(args) {
  const priorities = args.filter(name => name !== 'full');
  const remaining = !args.length || args.includes('full') ? Object.keys(specs) : [];
  return [...new Set([...priorities, ...remaining])];
}
const selected = selectSuites(process.argv.slice(2));
const displayCoverage = process.env.PSH_TEST_DISPLAY_COVERAGE === '1';
const target = path.resolve(__dirname, '../target');
const pluginVersion = '2.0.0';
const bloodVersion = '0.5.1';
const plugin = path.join(target, `ProjectSevenHavens-${pluginVersion}.jar`);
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

// Observe both players' actual block updates. Server state alone cannot exclude
// a remove-and-replace packet in the middle of an otherwise stable frame.
function observeFlightAndRing(client, read) {
  const ring = new Map(), flight = new Map();
  let floor, done = false;
  function record(map, key, state) {
    if (!map.has(key)) map.set(key, []);
    map.get(key).push(state);
  }
  client.on('block', ({ x, y, z, state }) => {
    if (done || x < 5 || x > 9 || z < 2 || z > 12) return;
    const log = read();
    if (log.includes('ELEMENTS_CHECK RING_STILL_END')) { done = true; return; }
    if (floor === undefined) {
      const match = /ELEMENTS_CHECK STONE_START floor=(-?\d+)/.exec(log);
      if (!match) return;
      floor = Number(match[1]);
    }
    const height = y - floor;
    if (!log.includes('ELEMENTS_CHECK STONE_END') && x === 7 && z >= 8 && height >= 0 && height <= 2)
      record(flight, height + '/' + z, state);
    if (log.includes('ELEMENTS_CHECK RING_STILL_START') && height === 2 && Math.abs(x-7) + Math.abs(z-4) === 2)
      record(ring, x + '/' + z, state);
  });
  return () => {
    const source = flight.get('0/8') || [];
    const cells = ['1/8','2/8','2/9','2/10','2/11','2/12'];
    const state = source[0];
    check(state > 0 && source.includes(0) && source.at(-1) === state,
      'EarthBlast mark, draw or restoration missing ' + JSON.stringify([...flight]));
    for (const key of cells) {
      const states = flight.get(key) || [];
      const changes = states.filter((id, i) => i === 0 || id !== states[i-1]);
      check(changes.length === 2 && changes[0] === state && changes[1] === 0,
        'Unexpected EarthBlast updates ' + JSON.stringify([...flight]));
    }
    const updates = [...ring.values()].flat();
    check(ring.size === 4 && updates[0] > 0 && new Set(updates).size === 1,
      'WaterRing guard changed or vanished ' + JSON.stringify([...ring]));
    console.log('Client blocks EarthBlast cells', cells.length, 'restored', cells.length,
      'WaterRing cells', ring.size, 'updates', updates.length, 'interruptions 0');
  };
}

// Match by entity ID after the run. Server stdout and the two TCP streams can arrive in any order.
function observeNativeFragment(client) {
  const displays = new Map();
  client.on('blockDisplay', (id, action, point) => {
    if (action === 'spawn') displays.set(id, { origin: point, moves: [], removed: false });
    const display = displays.get(id);
    if (action === 'move') display.moves.push(point);
    if (action === 'remove') display.removed = true;
  });
  return log => {
    const trace = /PROJECTILE_CHECK DEBRIS id=(\d+) origin=(\S+) tick6=(\S+)/.exec(log);
    check(trace, 'Missing server fragment observation');
    const display = displays.get(Number(trace[1]));
    check(display, client.name + ' did not see the owned debris spawn');
    // Relative positions are encoded in units of 1/4096 block.
    const matches = (point, expected) => point.every((x, i) => Math.abs(x - expected[i]) <= 1 / 4096);
    const origin = trace[2].split(',').map(Number), tick6 = trace[3].split(',').map(Number);
    check(matches(display.origin, origin), client.name + ' fragment spawned away from the original block');
    // The tracker can repeat the spawn position before the first displacement.
    const moves = display.moves.length && matches(display.moves[0], origin) ? display.moves.slice(1) : display.moves;
    const frame = moves.findIndex(point => matches(point, tick6));
    check(frame === 1 && !matches(moves[0], origin),
      client.name + ' expected two displacements through tick six ' + JSON.stringify(display.moves));
    const [x, up, z] = moves[frame].map((v, i) => v - display.origin[i]);
    check(up >= 1.4 && Math.hypot(x, z) >= 1 && display.removed,
      client.name + ' fragment stalled or lingered ' + JSON.stringify(display));
    console.log('Projectile debris', client.name, 'tick 6 up', up.toFixed(2), 'sideways',
      Math.hypot(x, z).toFixed(2), 'displacements', moves.length, 'removed');
  };
}

// The first Combustion launch is the stock straight shot. Its two launch sparks
// and the next fixture teleport share the particle stream's ordering, unlike stdout.
function observeCombustion(client) {
  const rays = [];
  let launch, finished = false;
  client.on('firework', ({ count, spread, point }) => {
    if (count !== 2 || spread.some(n => n !== 0) || Math.abs(point[0] - 7.5) > .001
        || Math.abs(point[2] - 4.85) > .001) return;
    if (launch) finished = true;
    else launch = point;
  });
  client.on('teleport', () => { if (launch) finished = true; });
  client.on('cloud', ray => {
    if (!launch || finished || rays.length > 40) return;
    const [x, y, z] = ray.point;
    if (Math.abs(x - launch[0]) < .001 && Math.abs(y - launch[1]) < .001
        && z > launch[2] && z < 18) rays.push(ray);
  });
  return () => {
    if (!launch || rays.length !== 40) return 'received ' + rays.length + '/40 cloud rays';
    // At 17 samples per stride, rings 20 and 100 land in strides two and six.
    const stride = (31.36 / 20) * 17 / 16;
    const distances = [stride + .3, 5 * stride + 1.5];
    for (const [i, distance] of distances.entries()) {
      const ring = rays.filter(ray => Math.abs(ray.point[2] - launch[2] - distance) < .001);
      if (ring.length !== 20) return 'circle ' + (i + 1) + ' has ' + ring.length + '/20 rays';
      const angles = [];
      for (const { count, spread: [x, y, z], speed } of ring) {
        // With count zero the spread is a single directed ray, normalized from (cos, sin, 3).
        if (count !== 0 || !(Math.abs(Math.hypot(x, y) - 1 / Math.sqrt(10)) < .0001
            && Math.abs(z - 3 / Math.sqrt(10)) < .0001 && speed.every(v => Math.abs(v - .275 * 1.45) < .0001)))
          return 'invalid direction or speed in circle ' + (i + 1);
        angles.push(Math.atan2(y, x));
      }
      angles.sort((a, b) => a - b);
      angles.push(angles[0] + 2 * Math.PI);
      for (let k = 1; k < angles.length; k++)
        if (Math.abs(angles[k] - angles[k - 1] - Math.PI / 10) > .0001)
          return 'uneven or duplicated rays in circle ' + (i + 1);
    }
    return null;
  };
}

// Acknowledge fixture teleports once. Never keep sending old positions during a cast.
// The only real movement requests are one spectator step and one walking step from home.
function observeWilds(clients, read) {
  const [a, b] = clients;
  const circles = clients.map(observeCombustion);
  const readings = new Map(clients.map(client => [client, new Set()]));
  let floor, sounds = 0, sonicPhase = 'waiting';
  const sonicSamples = [];
  for (const client of clients) {
    client.on('teleport', ({ x, y, z }) => {
      if (!client.ready || !client.loaded || client.closing) return;
      if (floor === undefined) {
        const match = /WILDS_CHECK ARENA floor=(-?\d+)/.exec(read());
        if (!match) return;
        floor = Number(match[1]);
      }
      const standing = x >= 1 && x < 15 && z >= 1 && z < 23 && Math.abs(y - floor - 1) < .001;
      client.move(0, 0, 0, standing);
    });
    client.on('message', (message, channel) => {
      const text = message.replace(/§./g, '');
      if (channel === 'chat' && text === 'ChiReading: AuditTwo') readings.get(client).add('target');
      if (channel === 'chat' && /^Effects: .*Night vision 2\b/.test(text)) readings.get(client).add('effects');
      if (channel === 'actionbar' && text === 'Health: 12.0 / 20.0') readings.get(client).add('health');
    });
  }
  // The console can flush both markers before the socket is drained, or after it.
  // Use only AuditOne's ordered packets to decide which sounds belong to this pulse.
  a.on('message', (message, channel) => {
    if (channel !== 'chat') return;
    const text = message.replace(/§./g, '');
    if (text === 'WILDS_CHECK SONIC_BEGIN') sonicPhase = 'flying';
    if (text === 'WILDS_CHECK SONIC_END' && sonicPhase === 'flying') sonicPhase = 'ended';
  });
  a.on('sound', ({ point: [x, y, z], volume, pitch }) => {
    if (sonicPhase !== 'flying') return;
    if (sonicSamples.length < 8) sonicSamples.push([x, y, z, volume, pitch]);
    // The packet stores positions in eighths of a block.
    if (volume === 1 && pitch === 0 && Math.abs(x - 7.5) <= .15 && y > floor + 2 && y < floor + 3
        && z >= 5.35 && z <= 8.65) sounds++;
  });
  const steps = new Set(['SCOUT_STEP', 'PATH_STEP']);
  let offset = read().length;
  const movement = setInterval(() => {
    if (!a.ready || !a.loaded || a.closing || floor === undefined) return;
    const log = read(), end = log.lastIndexOf('\n') + 1;
    const lines = log.slice(offset, end);
    offset = end;
    for (const [, step] of lines.matchAll(/\bWILDS_CHECK (SCOUT_STEP|PATH_STEP)\s*$/gm)) {
      if (!steps.has(step) || Math.abs(a.position.x - 7.5) >= .001 || Math.abs(a.position.y - floor - 1) >= .001
          || Math.abs(a.position.z - 4.5) >= .001) continue;
      steps.delete(step);
      a.move(1, 0, 0, step === 'PATH_STEP');
    }
    if (!steps.size) clearInterval(movement);
  }, 40);
  function verify() {
    const problems = [];
    if (!/WILDS_CHECK COMBUSTION_FLIGHT[\s\S]*WILDS_CHECK COMBUSTION_PRIMED/.test(read()))
      problems.push('Missing straight Combustion flight markers');
    for (const [i, verifyCircles] of circles.entries()) {
      const error = verifyCircles();
      if (error) problems.push('Combustion client ' + (i + 1) + ' ' + error);
    }
    if (!problems.length) console.log('Combustion on both clients: 2 circles of 20 cloud rays, 18 degrees apart');
    if (steps.size) problems.push('Missing client step ' + [...steps].join(', '));
    if (!/WILDS_CHECK SONIC_BEGIN[\s\S]*WILDS_CHECK SONIC_END/.test(read()) || sonicPhase !== 'ended')
      problems.push('Incomplete SonicBlast markers, client phase ' + sonicPhase);
    if (!sounds) problems.push('Missing SonicBlast pulse sound, samples ' + JSON.stringify(sonicSamples));
    if (!/WILDS_CHECK READ_BEGIN[\s\S]*WILDS_CHECK READ_END/.test(read())
        || readings.get(a).size !== 3 || readings.get(b).size) problems.push('Incorrect private ChiReading delivery');
    console.log('Wilds client steps', 2 - steps.size, 'SonicBlast pulse sounds', sounds,
      'ChiReading target, effects and health received', readings.get(a).size, 'bystander', readings.get(b).size);
    return problems;
  }
  return { movement, verify };
}

// Inspect the two release resources independently of BloodGeometry. Only the
// current platform's library should appear in each disposable plugin folder.
function inspectLibraries(dir, tools) {
  const windows = process.platform === 'win32';
  check(process.arch === 'x64' && (windows || process.platform === 'linux'),
    'Use an x64 Node.js and JDK on Windows or Linux');
  tools('jar', ['xf', plugin, 'havens.dll', 'libhavens.so']);
  const dll = fs.readFileSync(path.join(dir, 'havens.dll'));
  const so = fs.readFileSync(path.join(dir, 'libhavens.so'));
  const pe = dll.length >= 64 ? dll.readUInt32LE(60) : 0;
  check(pe >= 64 && pe + 24 <= dll.length && dll.readUInt16LE(0) === 0x5a4d
    && dll.readUInt32LE(pe) === 0x4550 && dll.readUInt16LE(pe + 4) === 0x8664
    && (dll.readUInt16LE(pe + 22) & 0x2000), 'Expected a Windows x64 havens.dll');
  check(so.length >= 64 && so.readUInt32BE(0) === 0x7f454c46 && so[4] === 2 && so[5] === 1
    && so.readUInt16LE(16) === 3 && so.readUInt16LE(18) === 62, 'Expected a Linux x64 libhavens.so');
  const digest = crypto.createHash('sha256').update(windows ? dll : so).digest('hex');
  const stem = windows ? 'havens' : 'libhavens';
  const suffix = windows ? '.dll' : '.so';
  const file = stem + '-' + bloodVersion + '-' + digest + suffix;
  return { file, digest, platform: windows ? 'Windows x64' : 'Linux x64' };
}

function prepare() {
  check(selected.every(name => Object.hasOwn(specs, name)), 'Choose from ' + Object.keys(specs).join(', '));
  check(process.env.JAVA_HOME && process.env.PSH_TEST_SPIGOT && process.env.PSH_TEST_EULA,
    'Set JAVA_HOME, PSH_TEST_SPIGOT and PSH_TEST_EULA as described in docs/spigot-validation.md');
  check(fs.existsSync(plugin), 'Run python build.py package first');
  const spigot = path.resolve(process.env.PSH_TEST_SPIGOT);
  const eula = fs.readFileSync(process.env.PSH_TEST_EULA, 'utf8');
  const properties = eula.split(/\r?\n/).map(line => line.trim()).filter(line => line && !/^[#!]/.test(line));
  check(properties.length === 1 && properties[0] === 'eula=true', 'Supply your own accepted eula.txt');
  const sha = hash(plugin);
  const serverHash = hash(spigot);
  check(Object.hasOwn(releases, serverHash), 'Unexpected Spigot distribution');
  const dir = fs.mkdtempSync(path.join(target, 'spigot-checks-'));
  console.log('Disposable files', dir);
  console.log('Spigot SHA-256', serverHash, '\nPlugin SHA-256', sha);
  const tools = (app, args) => cp.execFileSync(bin(app), args, { cwd: dir, stdio: 'inherit', windowsHide: true });
  tools('java', ['-version']);
  const library = inspectLibraries(dir, tools);
  console.log('Blood', bloodVersion, library.platform, 'SHA-256', library.digest);
  const suites = [...new Set(selected.filter(name => !specs[name].noHarness).map(name => specs[name].harness || name))];
  if (suites.length) {
    tools('jar', ['xf', spigot, 'META-INF/libraries']);
    if (displayCoverage) suites.push('display');
    const sources = suites.map(name => {
      const home = path.join(__dirname, name);
      const manifest = fs.readFileSync(path.join(home, 'plugin.yml'), 'utf8');
      const main = manifest.match(/^main:\s*checks\.(\w+)/m)?.[1];
      check(main, 'Bad harness descriptor for ' + name);
      const classes = [main, ...(specs[name]?.helpers || [])];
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
  return { dir, eula, sha, serverHash, spigot, library };
}

const assignedPorts = new Set();
async function freePort() {
  for (let attempt = 0; attempt < 20; attempt++) {
    const socket = net.createServer();
    await new Promise((ok, fail) => socket.once('error', fail).listen(0, '127.0.0.1', ok));
    const port = socket.address().port;
    await new Promise((ok, fail) => socket.close(error => error ? fail(error) : ok()));
    if (assignedPorts.has(port)) continue;
    assignedPorts.add(port);
    return port;
  }
  throw Error('Could not allocate a distinct loopback port');
}

// Keep receiving packets in other suites while preparing the next world.
async function copyVerified(from, to, digest) {
  await fs.promises.copyFile(from, to, fs.constants.COPYFILE_EXCL);
  const h = crypto.createHash('sha256');
  for await (const chunk of fs.createReadStream(to)) h.update(chunk);
  check(h.digest('hex') === digest, 'Artifact changed during checks');
}

async function run(name, { dir, sha, spigot, serverHash, eula, library }) {
  const spec = specs[name];
  const port = await freePort();
  const home = fs.mkdtempSync(path.join(dir, name + '-'));
  const plugins = path.join(home, 'plugins');
  fs.mkdirSync(plugins);
  const dest = path.join(plugins, name === 'config' ? 'ProjectSevenHavens+audit.jar' : path.basename(plugin));
  await copyVerified(plugin, dest, sha);
  await copyVerified(spigot, path.join(home, 'spigot.jar'), serverHash);
  if (!spec.noHarness) copy(path.join(dir, (spec.harness || name) + '.jar'), path.join(plugins, name + 'Check.jar'));
  if (displayCoverage && !spec.noHarness) copy(path.join(dir, 'display.jar'), path.join(plugins, 'DisplayCoverage.jar'));
  if (name === 'storage') require('./protocol/storage.cjs').seed(home);
  if (spec.reject) {
    const data = path.join(plugins, 'ProjectSevenHavens');
    fs.mkdirSync(data);
    if (name === 'badsettings') {
      put(data, 'presets.yml', 'Presets: [unclosed\n');
    } else {
      // A directory at the exact host library path must prevent startup.
      fs.mkdirSync(path.join(data, library.file));
    }
  }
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
    await pass({ name, spec, phase, port, home, dir, sha, serverHash, library });
  }
}

// A fixture can report its first assertion long before its other groups finish.
// Only forward known markers and a verified source location, never arbitrary log text.
function fixtureReporter(name, tag, write = console.error) {
  const marker = specs[name].ok?.split(' ')[0];
  const failure = marker && new RegExp('\\b' + marker + ' (FAIL(?:ED)?|PARTIAL|rejected|assertion)\\b');
  let reported = false, located = false;
  return line => {
    if (name === 'wilds' || name === 'extended') {
      const progress = /\bWILDS_CHECK (?:MEASURE|PROGRESS) groups=\d+\/\d+ (?:stages=\d+ )?ticks=\d+ failures=\d+/.exec(line);
      if (progress) console.log(progress[0]);
      const group = /\bWILDS_CHECK assertion ([A-Za-z0-9 ._(),+'-]{1,100}) \/ ([A-Za-z0-9 ._(),+'/-]{1,180}) \|/.exec(line);
      if (group) {
        write('FIXTURE', tag, 'assertion', group[1], '/', group[2]);
        reported = true;
        located = false;
        return;
      }
    }
    if (!failure || located) return;
    if (!reported) {
      const match = failure.exec(line);
      if (!match) return;
      reported = true;
      write('FIXTURE', tag, match[0]);
    }
    // The line after a shared require/check helper identifies the actual failing case.
    const frame = /\bchecks\.([A-Za-z0-9_]+Checks?)(?:\$[\w$]+)*\.([\w$]+)\(\1\.java:(\d{1,8})\)/.exec(line);
    if (frame && !['require', 'check'].includes(frame[2])
        && fs.existsSync(path.join(__dirname, name, frame[1] + '.java'))) {
      located = true;
      write('SOURCE', tag, frame[1] + '.java:' + frame[3]);
    }
  };
}

async function pass({ name, spec, phase, port, home, dir, sha, serverHash, library }) {
  const { protocol, banner } = releases[serverHash];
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
  // SQLite cleans up old native libraries at startup. Never scan another JVM's scratch directory.
  const tmp = fs.mkdtempSync(path.join(home, 'tmp-'));
  const args = ['-Djava.io.tmpdir=' + tmp, '-Dorg.sqlite.tmpdir=' + tmp, ...javaArgs];
  const child = cp.spawn(bin('java'), args, { cwd: home, windowsHide: true, stdio: 'pipe' });
  const exit = new Promise(resolve => {
    child.once('error', error => { gone = true; resolve({ error: error.message }); });
    child.once('close', (code, signal) => { gone = true; resolve({ code, signal }); });
  });
  const reportLine = fixtureReporter(name, tag);
  for (const stream of [child.stdout, child.stderr]) {
    let tail = '';
    stream.setEncoding('utf8');
    stream.on('data', data => {
      const clean = data.replace(/\r/g, '').replace(/\x1b\[[\d;]*m/g, '');
      serverLog += clean;
      const lines = (tail + clean).split('\n');
      tail = lines.pop();
      for (const line of lines) reportLine(line);
    });
    stream.on('end', () => reportLine(tail));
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

  const report = { name: tag, sha, serverHash, server: path.basename(home), started: new Date().toISOString() };
  const botFile = path.join(home, 'client.jsonl');
  try {
    await until(/Done \(|OWNER_SETTINGS |STAMINA_REGRESSION /, 240);
    check(serverLog.includes('127.0.0.1:' + port), 'Server did not bind to the selected loopback port');
    check(serverLog.includes('Spigot version ' + banner), 'Unexpected Spigot build');
    check(serverLog.includes(`Enabling ProjectSevenHavens v${pluginVersion}`), `PSH v${pluginVersion} did not enable`);
    const data = path.join(home, 'plugins', 'ProjectSevenHavens');
    if (!spec.reject) {
      const active = /Blood (\S+) active \(([^,]+), [1-9]\d* gameplay functions\)\./.exec(serverLog);
      check(active && active[1] === bloodVersion && active[2] === library.platform,
        'Missing Blood activation for ' + library.platform);
      const files = fs.readdirSync(data).filter(f => /\.(dll|so)$/i.test(f));
      const extracted = path.join(data, library.file);
      check(files.length === 1 && files[0] === library.file && fs.lstatSync(extracted).isFile()
        && hash(extracted) === library.digest, 'Wrong or missing extracted Blood library');
    }
    if (spec.reject) {
      const rejected = serverLog.indexOf(spec.reject);
      check(rejected >= 0 && serverLog.indexOf('Disabling ProjectSevenHavens', rejected) > rejected
        && !/Blood \S+ active \(/.test(serverLog) && !serverLog.includes('Unable to initialize ProjectSevenHavens'),
        'Expected an explicit refusal before any gameplay started');
      const files = fs.readdirSync(data);
      check(files.length === 1, 'Startup created extra data after rejection');
      if (name === 'badsettings') {
        check(files[0] === 'presets.yml' && fs.readFileSync(path.join(data, files[0]), 'utf8') === 'Presets: [unclosed\n',
          'Invalid presets file was replaced');
      } else {
        check(files[0] === library.file && fs.lstatSync(path.join(data, files[0])).isDirectory()
          && fs.readdirSync(path.join(data, files[0])).length === 0
          && serverLog.includes('Native file differs from the bundled library.'),
          'Unexpected library contents or failure reason');
      }
      console.log('PSH_STARTUP_REFUSAL_PASS', name);
    } else if (spec.auto) {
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
        for (const name of clients) clientsHere.push(new Client({ name, port, timeout: 60000, protocol }));
        const [a, b] = clientsHere;
        const actionBars = new Map(clientsHere.map(client => [client, []]));
        const cards = [];
        const welcomes = new Set();
        const listening = [];
        const activity = new Map(clientsHere.map(client => [client, []]));
        const wilds = name === 'wilds' ? observeWilds(clientsHere, read) : null;
        if (wilds) movement = wilds.movement;
        if (name === 'earth') {
          for (const client of clientsHere) {
            // Tremorsense.activity sends a single private DUST_PLUME with a distinctive spread.
            client.on('dustPlume', e => {
              if (e.count === 1 && [.07, .06, .07].every((v, i) => Math.abs(e.spread[i] - v) < .001)) {
                activity.get(client).push(e.point);
                fs.appendFileSync(botFile, JSON.stringify({ name: client.name, type: 'tremorActivity', value: e }) + '\n');
              }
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
        const checkBlocks = name === 'elements' ? clientsHere.map(client => observeFlightAndRing(client, read)) : [];
        const checkDebris = name === 'projectile' ? clientsHere.map(observeNativeFragment) : [];
        const surfSounds = [];
        if (name === 'elements') a.on('sound', e => {
          if (serverLog.includes('ELEMENTS_CHECK SURF_START') && !serverLog.includes('ELEMENTS_CHECK SURF_END')
              && Math.abs(e.volume - .28) < .001) surfSounds.push(e);
        });
        const plantSounds = [];
        let plantPhase = 0;
        if (name === 'extended') {
          a.on('message', (message, channel) => {
            if (channel !== 'chat') return;
            if (message === 'WILDS_CHECK PLANT_AUDIO_BEGIN') plantPhase = 1;
            if (message === 'WILDS_CHECK PLANT_AUDIO_END' && plantPhase === 1) plantPhase = 2;
          });
          a.on('sound', e => {
            if (plantPhase === 1 && e.point[0] === 9.125) plantSounds.push(e);
          });
        }
        const rapidSounds = [], rapidParticles = [];
        if (name === 'combat') {
          b.on('sound', e => {
            if (e.holder === (protocol === 779 ? 933 : 1312) && e.category === 7 && Math.abs(e.volume - .58) < .001) rapidSounds.push(e);
          });
          b.on('crit', e => {
            if (e.count === 5 && Math.abs(e.spread[0] - .055) < .001) rapidParticles.push(e);
          });
        }
        for (const client of clientsHere) {
          for (const type of ['message', 'disconnect', 'ready', 'teleport', 'slot', 'velocity', 'health', 'boss']) {
            client.on(type, (value, channel) => {
              const event = { name: client.name, type, value, channel };
              if (name === 'profile' && type === 'message' && channel === 'chat'
                  && value.replace(/§./g, '') === 'Thanks for using ProjectSevenHavens for Bending') welcomes.add(client);
              if (name === 'extended' && type === 'message' && channel === 'chat'
                  && /^(?:No strong vibration\.|Strong vibration .+\.)$/.test(value.replace(/§./g, '')))
                listening.push([client, value.replace(/§./g, '')]);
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
        if (name === 'elements') {
          // Exercise the same command, slot, sneak, swing and movement packets sent in play.
          // Process complete lines only. The fixture never supplies arbitrary console commands.
          let readOffset = serverLog.length, lastInput = 0, landing;
          const abilities = new Set(['Pull', 'Push', 'EarthFold', 'Shatter', 'EarthSurf', 'WaterRing',
            'PhaseChange', 'IceBridge', 'PlantControl', 'Backdraft', 'LightningStream', 'AirStep',
            'Crosswind', 'WaterArms', 'EarthBlast', 'WaterManipulation', 'RopeArrow']);
          a.on('message', line => cards.push(line.replace(/§./g, '')));
          movement = setInterval(() => {
            if (!a.ready || !a.loaded || a.closing) return;
            const end = serverLog.lastIndexOf('\n') + 1;
            const lines = serverLog.slice(readOffset, end);
            readOffset = end;
            for (const line of lines.split('\n')) {
              const ground = /ELEMENTS_CHECK AIR_STEP_START y=(-?[0-9.]+)/.exec(line);
              if (ground) landing = Number(ground[1]);
              if (line.includes('ELEMENTS_CHECK AIR_STEP_END')) landing = undefined;
              const request = /ELEMENTS_CHECK INPUT (\d+) ([A-Z]+)(?: (\w+))?(?: ([1-9]))?\s*$/.exec(line);
              if (!request || Number(request[1]) <= lastInput) continue;
              const [, sequence, key, arg, slot] = request;
              lastInput = Number(sequence);
              switch (key) {
                case 'BIND': if (abilities.has(arg) && slot) a.command('b bind ' + arg + ' ' + slot); break;
                case 'HELP': if (abilities.has(arg)) a.command('b help ' + arg); break;
                case 'SLOT': if (/^[1-9]$/.test(arg)) a.slot(Number(arg) - 1); break;
                case 'PUNCH': a.punch(); break;
                case 'BANK': a.tapBlock(7, Math.floor(a.position.y) - 1, 8, 2); break;
                case 'GROUNDSTONE': a.tapBlock(7, Math.floor(a.position.y) - 1, 7, 1); break;
                case 'WALL': a.tapBlock(7, Math.floor(a.position.y) + 1, 9, 2); break;
                case 'LEAVES': a.tapBlock(5, Math.floor(a.position.y), 8, 2); break;
                case 'SPRINT': a.sprint(true); break;
                case 'WALK': a.sprint(false); break;
                case 'SNEAK': a.sneak(true); break;
                case 'RELEASE': a.sneak(false); break;
                case 'GROUND': case 'AIR': a.move(0, 0, 0, key === 'GROUND'); break;
              }
            }
            if (landing !== undefined) a.move(0, 0, 0, Math.abs(a.position.y - landing) < .06);
          }, 55);
        }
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
          cmd(name === 'extended' ? 'wildscheck extended' : name + 'check start');
          if (name === 'elements') {
            const ready = await until(/ELEMENTS_CHECK (?:DISCONNECT_READY|FAILED|rejected)/, 230, from);
            check(ready === 'ELEMENTS_CHECK DISCONNECT_READY', ready);
            check(a.ready && b.ready, 'Missing clients before quit test');
            clearInterval(movement);
            await Promise.all(clientsHere.map(c => c.close()));
            const gone = await until(/ELEMENTS_CHECK (?:DISCONNECT_PASS|FAILED)/, 10, from);
            check(gone === 'ELEMENTS_CHECK DISCONNECT_PASS', gone);
            await wait(550);
            await connect();
            from = serverLog.length;
            cmd('elementscheck reconnect');
          }
          if (name === 'profile') {
            const start = await until(/PROFILE_CHECK (?:START_PASS|FAILED|rejected)/, 150, from);
            check(start === 'PROFILE_CHECK START_PASS', start);
            for (let i = 0; i < 50 && welcomes.size < clientsHere.length; i++) await wait(100);
            check(welcomes.size === clientsHere.length, 'Missing exact welcome in client chat');
            console.log('Verified join message for', welcomes.size, 'clients');
            for (const line of serverLog.split('\n')) if (line.includes('PROFILE_CHECK DIRECTORY ')
                || line.includes('PROFILE_CHECK ELEMENT_LABELS_PASS ')) console.log(line.slice(line.indexOf('PROFILE_CHECK')));
            await Promise.all(clientsHere.map(c => c.close()));
            await wait(1000);
            await connect();
            from = serverLog.length;
            cmd('profilecheck reconnect');
          }
          // Combat logs individual assertions before it restores the fixtures and emits the final status.
          const failure = name === 'combat' ? 'COMBATCHECK FAILED\\b'
            : (name === 'wilds' || name === 'extended') ? 'WILDS_CHECK FAILED\\b'
            : '(?:PROFILE_CHECK|MOBILITY_CHECK|SPIRIT_CHECK|WATERCHECK|RECOVERY_CHECK|EARTH_CHECK|PROJECTILE_CHECK|FIELDS_CHECK|ELEMENTS_CHECK) (?:FAILED|PARTIAL|FAIL\\b|rejected)';
          const result = await until(new RegExp(expect + '|' + failure), spec.timeout ?? (name === 'earth' ? 245 : 180), from);
          await wait(850);
          const problems = wilds ? wilds.verify() : [];
          if (result !== expect) problems.unshift(result + ' (wanted ' + expect + ')');
          check(!problems.length, problems.join(', '));
          if (name === 'extended') {
            check(/WILDS_CHECK LISTEN_BEGIN[\s\S]*WILDS_CHECK LISTEN_END/.test(serverLog)
              && listening.length === 1 && listening[0][0] === a && listening[0][1] === 'Strong vibration ahead.',
              'Missing, duplicate or public Ground Listening direction');
            console.log('Ground Listening delivered the correct bearing once and only to the caster');
            check(plantPhase === 2 && plantSounds.length === 3 && plantSounds.every((event, i) =>
              event.holder === plantSounds[0].holder && event.point[2] === 4.875 + i
              && event.volume === (i === 2 ? .5 : 1) && event.pitch === (i === 2 ? .75 : 1)),
              'Wrong default, adjusted or disabled plant sounds ' + JSON.stringify(plantSounds));
            console.log('Plant sound matched grass at 1/1 and 0.5/0.75. No sound when disabled.');
          }
          for (const verify of checkDebris) verify(serverLog);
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
          if (name === 'spirit') {
            const hints = [...actionBars.values()].flat().filter(line => /^LightForm\s*[·|:]/i.test(line));
            check(!hints.length, 'Duplicate LightForm action bar ' + JSON.stringify(hints));
            console.log('LightForm duplicate action bars', hints.length);
          }
          if (name === 'earth') {
            check(activity.get(a).length > 0 && activity.get(b).length === 0,
              'Unexpected private Tremorsense packets ' + JSON.stringify([activity.get(a), activity.get(b)]));
            console.log('Private active earth cues', activity.get(a).length, 'bystander', activity.get(b).length);
          }
          if (name === 'elements') {
            for (const verify of checkBlocks) verify();
            check(cards.some(line => /Left-click to throw one arrow/i.test(line)), 'Missing RopeArrow instructions');
            check(cards.some(line => /Sprint on earth and (?:punch|left-click) once/i.test(line)
              && /climb ledges up to 1\.5 blocks high/i.test(line) && /tap sneak to dismount/i.test(line)),
              'Missing EarthSurf activation, climb or dismount instructions');
            check(cards.some(line => /jump to climb or crouch to descend/i.test(line)), 'Missing IceBridge instructions');
            check(cards.some(line => /mark an earth block/i.test(line)), 'Missing EarthBlast instructions');
            check(cards.some(line => /nearby water, plants, snow and other valid sources/i.test(line)
              && /bent or placed ice block/i.test(line) && /natural ice is reusable/i.test(line)),
              'Missing repeat draw or finite ice instructions');
            check(cards.some(line => /Hold sneak and left-click the ground/i.test(line)), 'Missing EarthFold instructions');
            check(cards.some(line => /left-click to start the stream/i.test(line)), 'Missing LightningStream instructions');
            check(cards.some(line => /left-click two points/i.test(line)), 'Missing Crosswind instructions');
            check(surfSounds.length === 1 && surfSounds[0].pitch >= .639 && surfSounds[0].pitch <= .881
              && surfSounds[0].point[2] >= 11.5 && surfSounds[0].point[2] <= 16.5,
              'Unexpected EarthSurf sound cadence ' + JSON.stringify(surfSounds));
            console.log('EarthSurf rumble packets during 12 blocks plus 50 idle ticks', surfSounds.length,
              'volume', surfSounds[0].volume, 'pitch', surfSounds[0].pitch, 'distance', surfSounds[0].point[2] - 4.5);
            const lost = 'IceBridge · No reusable water or natural ice within 16 blocks';
            check(actionBars.get(a).some(line => line.includes(lost)), 'No bridge loss feedback');
            check(!actionBars.get(b).some(line => line.includes(lost)), 'Bridge feedback leaked to bystander');
            for (const msg of serverLog.matchAll(/ELEMENTS_CHECK MEASURE [^\n\r]+/g)) console.log(msg[0]);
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
    if (displayCoverage && !spec.noHarness) {
      const hits = lines.map(l => /\bPSH_DISPLAY ([A-Za-z0-9_>$]+) (\d+) (\d+) (\d+) (\d+)$/.exec(l)).filter(Boolean);
      for (const [, path, total, moving, quiet, woke] of hits) console.log('COVERAGE', tag, path, total, moving, quiet, woke);
      // Only the opt-in display audit reports lifetime and size statistics.
      for (const line of lines) {
        const match = /\bPSH_VISIBLE ([A-Za-z0-9_>$]+(?: [0-9.eE+-]+){7})$/.exec(line);
        if (match) console.log('VISIBILITY', tag, match[1]);
      }
      if (!serverLog.includes('PSH_DISPLAY_END')) report.failure ??= 'Missing display observer receipt';
      if (serverLog.includes('PSH_DISPLAY_BAD_PERIOD')) report.failure ??= 'Unexpected display duration';
    }
    const errors = lines.filter(l => /ERROR\]|SEVERE|Could not (?:pass|enable|load)|AssertionError|Exception in thread/.test(l));
    const expected = spec.reject ? errors.filter(l => l.includes(spec.reject))
      : name === 'config' ? errors.filter(l => l.includes('Cannot load config.yml')) : [];
    report.unexpectedErrors = errors.filter(l => !expected.includes(l));
    report.warnings = lines.filter(l => l.includes('WARN]')).length;
    report.ok = !report.failure && !stopping && report.stopped && !report.unexpectedErrors.length
      && expected.length === (name === 'config' || spec.reject ? 1 : 0);
    put(home, 'console-' + phase + '.txt', serverLog);
    fs.appendFileSync(path.join(dir, 'results.jsonl'), JSON.stringify(report) + '\n');
    console.log('RESULT', tag, report.ok ? 'PASS' : 'FAIL', 'stopped', report.stopped,
      'unexpected errors', report.unexpectedErrors.length, 'warnings', report.warnings);
    if (report.unexpectedErrors.length) console.error(report.unexpectedErrors.slice(0, 3));
  }
  check(report.ok, report.failure || 'Failed ' + tag + ' in ' + home);
}

async function main() {
  const requested = Number(process.env.PSH_TEST_WORKERS || 1);
  check(Number.isSafeInteger(requested) && requested > 0, 'PSH_TEST_WORKERS must be a positive integer');
  const workers = Math.max(1, Math.min(requested, selected.length, 6,
    Math.floor(os.availableParallelism() / 2), Math.floor((os.freemem() / 2 ** 30 - 4) / 2)));
  const environment = prepare();
  for (const signal of ['SIGINT', 'SIGTERM']) process.on(signal, () => { stopping = true; });
  const queue = selected.slice(), batchStart = performance.now();
  console.log('BATCH', queue.length, 'suites, up to', workers, 'concurrent servers');
  const failures = [];
  async function worker() {
    while (!stopping && queue.length) {
      // Dequeue before yielding. Restarts stay in run() on this suite's original port.
      const suite = queue.shift();
      const started = performance.now();
      try { await run(suite, environment); }
      catch (error) { console.error(suite, error.message); failures.push(suite); }
      finally { console.log('TIME', suite, ((performance.now() - started) / 1000).toFixed(1) + 's'); }
    }
  }
  await Promise.all(Array.from({ length: workers }, worker));
  console.log('BATCH elapsed', ((performance.now() - batchStart) / 1000).toFixed(1) + 's',
    'failed', failures.join(',') || 'none', 'pending', queue.length);
  if (stopping || failures.length) process.exitCode = 1;
}

main().catch(error => { console.error(error.message); process.exitCode = 1; });
