'use strict';
const net = require('node:net');
const { EventEmitter } = require('node:events');
const { setTimeout: wait } = require('node:timers/promises');
const { vi, byte, short, double, float, utf, offlineId, frame, Decoder, component } = require('./wire.cjs');

const HOST = '127.0.0.1';
const PROTOCOL = 777;
// Decimal IDs from 26.3 GameProtocols in local BuildTools. The bundle delimiter occupies ID 0.
const play = {
  acceptTeleport: 0, attack: 1, command: 7, chunks: 11, tickEnd: 13, configAck: 16,
  cookie: 21, keepAlive: 28, positionRotation: 31, rotation: 32,
  input: 43, loaded: 44, pong: 45, punch: 46, resourcePack: 50, slot: 54,
};
function entityId(id) {
  if (!Number.isInteger(id) || id < 0 || id > 0x7fffffff) throw Error('Invalid entity ID');
  return vi(id);
}
function angles(yaw, pitch) {
  if (!Number.isFinite(yaw) || Math.abs(yaw) > 360000 || !Number.isFinite(pitch) || Math.abs(pitch) > 90)
    throw Error('Invalid yaw or pitch');
}

class Client extends EventEmitter {
  constructor({ port, name, timeout = 45000, host = HOST }) {
    super();
    if (host !== HOST || !Number.isInteger(port) || port < 1 || port > 65535)
      throw Error('Specify an explicit throwaway loopback server port');
    if (!['AuditOne', 'AuditTwo'].includes(name)) throw Error('Unknown fixture identity');
    if (!Number.isInteger(timeout) || timeout < 500 || timeout > 180000) throw Error('Invalid login timeout');
    this.name = name;
    this.port = port;
    this.timeout = timeout;
    this.phase = 'closed';
  }

  connect() {
    if (this.phase !== 'closed') throw Error('Client still connected');
    this.phase = 'login';
    this.decoder = new Decoder();
    this.entityId = null;
    this.position = { x: 0, y: 0, z: 0, yaw: 0, pitch: 0 };
    this.health = null;
    this.heldSlot = 0;
    this.buttons = 0;
    this.onGround = false;
    this.sentPositionThisTick = false;
    this.positionPending = false;
    this.loaded = false;
    this.ready = false;
    this.closing = false;
    this.reason = null;
    this.keepAlives = 0;
    this.bars = new Map();
    const socket = this.socket = net.createConnection({
      host: HOST, localAddress: HOST, family: 4, port: this.port,
    });
    this.closed = new Promise(resolve => socket.once('close', resolve));
    socket.setNoDelay(true);
    return new Promise((resolve, reject) => {
      const deadline = setTimeout(() => this.fail('Timed out during ' + this.phase), this.timeout);
      this.joined = () => {
        clearTimeout(deadline);
        this.ready = true;
        this.joined = null;
        resolve(this);
        this.emit('ready', this.state());
      };
      socket.once('connect', () => {
        if (this.closing || !socket.writable) return;
        if (socket.remoteAddress !== HOST) return this.fail('Unexpected endpoint');
        this.send(0, vi(PROTOCOL), utf(HOST), short(this.port), vi(2));
        this.send(0, utf(this.name), offlineId(this.name));
      });
      socket.on('error', err => { this.reason ??= err.message; });
      socket.on('data', chunk => {
        if (this.closing) return;
        try {
          this.decoder.feed(chunk, (id, r) => {
            this.receive(id, r);
            return !this.closing;
          });
        } catch (e) {
          this.fail(this.phase + ' packet ' + this.lastId + ': ' + e.message);
        }
      });
      socket.once('close', () => {
        clearTimeout(deadline);
        clearInterval(this.ticker);
        this.phase = 'closed';
        this.loaded = this.ready = false;
        this.reason ??= this.closing ? 'client closed' : 'peer closed';
        if (this.joined) reject(Error(this.name + ': ' + this.reason));
        this.joined = null;
        this.emit('disconnect', this.reason);
      });
    });
  }

  state() {
    return { name: this.name, phase: this.phase, entityId: this.entityId, loaded: this.loaded,
      position: { ...this.position }, heldSlot: this.heldSlot, health: this.health,
      sneaking: !!(this.buttons & 32), keepAlives: this.keepAlives, bars: [...this.bars.values()] };
  }

  send(id, ...fields) {
    if (this.closing || !this.socket.writable) throw Error(this.name + ' is disconnected');
    this.socket.write(frame(id, fields, this.decoder.threshold));
  }

  action(id, ...fields) {
    if (!this.loaded || this.phase !== 'play') throw Error(this.name + ' is not in play');
    this.send(id, ...fields);
  }

  fail(reason) {
    this.reason = reason;
    this.closing = true;
    this.socket.destroy();
  }

  async close() {
    if (this.phase === 'closed') return;
    this.closing = true;
    clearInterval(this.ticker);
    const socket = this.socket;
    socket.end();
    const force = setTimeout(() => socket.destroy(), 1000);
    await this.closed;
    clearTimeout(force);
  }

  configure() {
    this.phase = 'configuration';
    this.loaded = false;
    clearInterval(this.ticker);
    // ClientInformation with very small view distance, default chat, no public listing.
    this.send(0, utf('en_us'), byte(2), vi(0), byte(1, 0x7f), vi(1), byte(0, 0), vi(0));
  }

  receive(id, r) {
    this.lastId = id;
    if (this.phase === 'login') {
      switch (id) {
        case 0: return this.fail(r.utf());
        case 1: return this.fail('Encryption requested. This helper supports offline loopback only.');
        case 2:
          this.send(3);
          this.configure();
          return;
        case 3: this.decoder.threshold = r.vi(); return;
        case 4: return this.send(2, vi(r.vi()), byte(0)); // No login plugin payload.
        case 5: return this.send(4, utf(r.utf()), byte(0));
        default: return this.fail('Unknown login packet ' + id);
      }
    }

    const config = this.phase === 'configuration';
    if (id === (config ? 2 : 32)) return this.fail(component(r) || 'Disconnected by server');
    if (id === (config ? 4 : 45)) {
      this.keepAlives++;
      return this.send(config ? 4 : play.keepAlive, r.take(8));
    }
    if (id === (config ? 5 : 62)) return this.send(config ? 5 : play.pong, r.take(4));
    if (id === (config ? 0 : 21)) return this.send(config ? 1 : play.cookie, utf(r.utf()), byte(0));
    if (id === (config ? 9 : 82)) return this.send(config ? 6 : play.resourcePack, r.take(16), vi(1));
    if (id === (config ? 12 : 132)) return this.fail('Server transfer refused');
    if (config) {
      switch (id) {
        case 3:
          this.send(3);
          this.phase = 'play';
          clearInterval(this.ticker);
          this.ticker = setInterval(() => {
            if (!this.loaded || this.closing || !this.socket.writable) return;
            this.send(play.tickEnd);
            this.sentPositionThisTick = false;
            if (this.positionPending) this.sendPosition();
          }, 50);
          return;
        case 15: return this.send(7, vi(0)); // No cached packs. Server supplies complete registries.
        case 20: return this.fail('Code of conduct requires manual agreement. No response was sent.');
        default: return;
      }
    }
    switch (id) {
      case 9: return this.boss(r);
      case 11: return this.send(play.chunks, float(5));
      case 48: { // Level particles in protocol 777. DUST carries RGB and size. CRIT has no options.
        const particle = r.vi();
        if (particle === 21 && this.listenerCount('dust')) {
          const rgb = r.int() & 0xffffff, size = r.float();
          r.take(2);
          return this.emit('dust', { rgb, size, point: [r.double(), r.double(), r.double()] });
        }
        if (particle !== 13 || !this.listenerCount('crit')) return;
        r.take(2);
        const point = [r.double(), r.double(), r.double()];
        const spread = [r.float(), r.float(), r.float()];
        r.take(12);
        return this.emit('crit', { point, spread, count: r.vi() });
      }
      case 119: { // Positional sound. A registered event is encoded with its numeric ID plus one.
        if (!this.listenerCount('sound')) return;
        const holder = r.vi();
        if (!holder) return;
        const category = r.vi();
        const point = [r.int() / 8, r.int() / 8, r.int() / 8];
        return this.emit('sound', { holder, category, point, volume: r.float(), pitch: r.float() });
      }
      case 50:
        this.entityId = r.int();
        if (this.loaded && this.joined) this.joined();
        return;
      case 73: return this.teleport(r);
      case 74: {
        const yaw = r.float() + (r.byte() ? this.position.yaw : 0);
        const pitch = r.float() + (r.byte() ? this.position.pitch : 0);
        if (this.loaded) this.look(yaw, pitch);
        else Object.assign(this.position, { yaw, pitch });
        return;
      }
      case 84:
        this.buttons = 0;
        this.loaded = false;
        this.emit('respawn');
        return;
      case 89: case 114: case 116: case 124: {
        const text = component(r);
        const channel = id === 124 ? (r.byte() ? 'actionbar' : 'chat')
          : id === 89 ? 'actionbar' : id === 114 ? 'subtitle' : 'title';
        this.emit('message', text, channel);
        return;
      }
      case 103:
        if (r.vi() === this.entityId) this.emit('velocity', r.velocity());
        return;
      case 106:
        this.health = r.float();
        this.emit('health', this.health);
        return;
      case 107: this.heldSlot = r.vi(); this.emit('slot', this.heldSlot); return;
      case 120: this.send(play.configAck); this.configure(); return;
      default: return;
    }
  }

  boss(r) {
    const key = r.take(16).toString('hex'), action = r.vi();
    const bar = this.bars.get(key) || { key };
    if (action === 1) {
      this.bars.delete(key);
      this.emit('boss', { ...bar, removed: true });
    } else if (action === 0 || action === 2 || action === 3) {
      if (action !== 2) bar.title = component(r);
      if (action !== 3) bar.progress = r.float();
      this.bars.set(key, bar);
      this.emit('boss', { ...bar });
    }
  }

  teleport(r) {
    const ticket = r.vi();
    const x = r.double(), y = r.double(), z = r.double();
    r.take(24); // velocity deltas, no physics simulation
    const yaw = r.float(), pitch = r.float(), mask = r.int(), old = this.position;
    this.position = {
      x: x + (mask & 1 ? old.x : 0), y: y + (mask & 2 ? old.y : 0), z: z + (mask & 4 ? old.z : 0),
      yaw: yaw + (mask & 8 ? old.yaw : 0), pitch: pitch + (mask & 16 ? old.pitch : 0),
    };
    if (!Object.values(this.position).every(Number.isFinite)) throw Error('Invalid teleport coordinates');
    const pos = this.position;
    this.send(play.acceptTeleport, vi(ticket), double(pos.x), double(pos.y), double(pos.z), float(pos.yaw), float(pos.pitch));
    this.onGround = false;
    // The acknowledgment already supplies a position for this client tick.
    this.sentPositionThisTick = true;
    this.positionPending = false;
    if (!this.loaded) {
      this.send(play.loaded);
      this.loaded = true;
    }
    this.emit('teleport', { ...pos });
    if (this.entityId !== null && this.joined) this.joined();
  }

  command(command) {
    if (typeof command !== 'string') throw Error('Expected command string');
    const text = command.replace(/^\//, '');
    if (!text.trim() || text.length > 256 || /[\u0000-\u001f\u007f]/.test(text)) throw Error('Invalid command');
    this.action(play.command, utf(text));
  }
  input(keys) {
    const flags = ['forward', 'backward', 'left', 'right', 'jump', 'shift', 'sprint'];
    let bits = this.buttons;
    for (const [key, active] of Object.entries(keys)) {
      if (!flags.includes(key) || typeof active !== 'boolean') throw Error('Invalid input flag ' + key);
      const flag = 1 << flags.indexOf(key);
      bits = active ? bits | flag : bits & ~flag;
    }
    this.action(play.input, byte(bits));
    this.buttons = bits;
  }
  sneak(down = true) { this.input({ shift: down }); }
  punch() { this.action(play.punch); }
  attack(id) {
    if (id === this.entityId) throw Error('Cannot target self');
    this.action(play.attack, entityId(id));
  }
  slot(index) {
    if (!Number.isInteger(index) || index < 0 || index > 8) throw Error('Slots run from 0 to 8');
    this.action(play.slot, short(index));
    this.heldSlot = index;
  }
  look(yaw, pitch = this.position.pitch) {
    angles(yaw, pitch);
    this.action(play.rotation, float(yaw), float(pitch), byte(this.onGround ? 1 : 0));
    Object.assign(this.position, { yaw, pitch });
  }
  lookAt(x, y, z) {
    const p = this.position;
    const dx = x - p.x, dy = y - p.y - (this.buttons & 32 ? 1.27 : 1.62), dz = z - p.z;
    this.look(Math.atan2(-dx, dz) * 180 / Math.PI, -Math.atan2(dy, Math.hypot(dx, dz)) * 180 / Math.PI);
  }
  sendPosition() {
    const { x, y, z, yaw, pitch } = this.position;
    this.action(play.positionRotation, double(x), double(y), double(z), float(yaw), float(pitch), byte(this.onGround ? 1 : 0));
    this.sentPositionThisTick = true;
    this.positionPending = false;
  }
  move(dx, dy, dz, onGround = true) {
    if (![dx, dy, dz].every(Number.isFinite) || Math.hypot(dx, dy, dz) > 1 || typeof onGround !== 'boolean')
      throw Error('Use a relative move no longer than one block');
    const p = this.position;
    const x = p.x + dx, y = p.y + dy, z = p.z + dz;
    Object.assign(p, { x, y, z });
    this.onGround = onGround;
    // The 26.3 server accepts one position update in each client tick.
    if (this.sentPositionThisTick) this.positionPending = true;
    else this.sendPosition();
  }
}

module.exports = { Client, wait };
