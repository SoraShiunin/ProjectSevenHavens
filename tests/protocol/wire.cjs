'use strict';
const zlib = require('node:zlib');
const crypto = require('node:crypto');

const MAX_FRAME = 0x1fffff;
const MAX_PACKET = 8 * 1024 * 1024;
const cat = (...buffers) => Buffer.concat(buffers);
const byte = (...xs) => Buffer.from(xs);

function vi(n) {
  n >>>= 0;
  const bytes = [];
  while (n >= 128) {
    bytes.push((n & 127) | 128);
    n >>>= 7;
  }
  return byte(...bytes, n);
}

function fixed(length, method) {
  return n => {
    const b = Buffer.alloc(length);
    b[method](n);
    return b;
  };
}

const short = fixed(2, 'writeUInt16BE');
const float = fixed(4, 'writeFloatBE');
const double = fixed(8, 'writeDoubleBE');

function utf(text) {
  const b = Buffer.from(text, 'utf8');
  return cat(vi(b.length), b);
}

function offlineId(name) {
  const id = crypto.createHash('md5').update('OfflinePlayer:' + name).digest();
  id[6] = (id[6] & 15) | 48;
  id[8] = (id[8] & 63) | 128;
  return id;
}

class Reader {
  constructor(buffer) { this.buffer = buffer; this.i = 0; }
  take(n) {
    if (!Number.isInteger(n) || n < 0 || this.i + n > this.buffer.length) throw Error('Truncated packet');
    const start = this.i;
    this.i += n;
    return this.buffer.subarray(start, this.i);
  }
  byte() { return this.take(1)[0]; }
  int() { return this.take(4).readInt32BE(); }
  float() { return this.take(4).readFloatBE(); }
  double() { return this.take(8).readDoubleBE(); }
  vi() {
    let n = 0;
    for (let shift = 0; shift < 35; shift += 7) {
      const b = this.byte();
      n |= (b & 127) << shift;
      if (!(b & 128)) return n;
    }
    throw Error('Invalid VarInt');
  }
  utf() { return this.take(this.vi()).toString('utf8'); }
  velocity() {
    const first = this.byte();
    if (!first) return { x: 0, y: 0, z: 0 };
    const bits = BigInt(first | (this.byte() << 8)) | (BigInt(this.take(4).readUInt32BE()) << 16n);
    const scale = (first & 3) + ((first & 4) ? this.vi() * 4 : 0);
    const get = offset => (Math.min(32766, Number((bits >> offset) & 32767n)) / 16383 - 1) * scale;
    return { x: get(3n), y: get(18n), z: get(33n) };
  }
}

// Components use unnamed network NBT. Read only bounded data and retain translation keys.
function component(reader) {
  const string = () => reader.take(reader.take(2).readUInt16BE()).toString('utf8');
  let budget = 8192;
  function tag(type, depth) {
    if (--budget < 0 || depth > 64) throw Error('Text component too large');
    switch (type) {
      case 1: return reader.byte();
      case 2: return reader.take(2).readInt16BE();
      case 3: return reader.int();
      case 4: return reader.take(8).readBigInt64BE().toString();
      case 5: return reader.float();
      case 6: return reader.double();
      case 7: case 11: case 12:
        reader.take(reader.int() * (type === 7 ? 1 : type === 11 ? 4 : 8));
        return null;
      case 8: return string();
      case 9: {
        const element = reader.byte(), count = reader.int();
        if (count < 0 || count > budget) throw Error('Text list too large');
        return Array.from({ length: count }, () => tag(element, depth + 1));
      }
      case 10: {
        const obj = Object.create(null);
        for (let code = reader.byte(); code; code = reader.byte()) obj[string()] = tag(code, depth + 1);
        return obj;
      }
      default: throw Error('Unknown NBT tag ' + type);
    }
  }
  function plain(v) {
    if (v == null) return '';
    if (typeof v !== 'object') return String(v);
    if (Array.isArray(v)) return v.map(plain).join('');
    const params = Array.isArray(v.with) ? ' ' + v.with.map(plain).join(' ') : '';
    return plain(v.text ?? v.fallback ?? v.translate ?? v.keybind ?? v['']) + params + plain(v.extra);
  }
  return plain(tag(reader.byte(), 0));
}

function frame(id, fields, threshold) {
  let payload = cat(vi(id), ...fields);
  if (threshold >= 0) payload = payload.length < threshold ? cat(byte(0), payload)
    : cat(vi(payload.length), zlib.deflateSync(payload));
  if (payload.length > MAX_FRAME) throw Error('Oversized frame');
  return cat(vi(payload.length), payload);
}

// Consume one frame at a time so Set Compression affects even the next frame in the same TCP read.
class Decoder {
  constructor() {
    this.threshold = -1;
    this.pending = Buffer.alloc(0);
  }
  feed(chunk, accept) {
    let b = this.pending.length ? cat(this.pending, chunk) : chunk;
    while (b.length) {
      let size = 0, prefix = 0;
      do {
        if (prefix === 3) throw Error('Invalid packet length');
        if (prefix === b.length) { this.pending = Buffer.from(b); return; }
        size |= (b[prefix] & 127) << (prefix * 7);
      } while (b[prefix++] & 128);
      if (!size) throw Error('Empty frame');
      if (prefix + size > b.length) break;
      let payload = b.subarray(prefix, prefix + size);
      b = b.subarray(prefix + size);
      if (this.threshold >= 0) {
        const compressed = new Reader(payload);
        const expected = compressed.vi();
        if (expected < 0 || expected > MAX_PACKET) throw Error('Oversized compressed frame');
        payload = payload.subarray(compressed.i);
        if (expected) {
          payload = zlib.inflateSync(payload, { maxOutputLength: expected });
          if (payload.length !== expected) throw Error('Bad decompressed length');
        }
      }
      const r = new Reader(payload);
      if (accept(r.vi(), r) === false) break;
    }
    this.pending = b.length ? Buffer.from(b) : Buffer.alloc(0);
  }
}

module.exports = { vi, byte, short, double, float, utf, offlineId, frame, Decoder, component };
