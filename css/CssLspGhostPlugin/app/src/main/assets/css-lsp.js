'use strict';
const { spawn } = require('child_process');
const fs = require('fs');
const path = require('path');

const argv = process.argv.slice(2);
const opt = (name) => { const i = argv.indexOf(name); return i >= 0 ? argv[i + 1] : null; };
let config = {};
try { config = JSON.parse(fs.readFileSync(opt('--config') || '/opt/css-lsp/config.json', 'utf8')); } catch (e) { config = {}; }
const BIN_DIRS = (process.env.CSS_LSP_BIN_DIRS || '/usr/local/bin:/usr/bin:/bin').split(':');
function systemBin(name) {
  for (const d of BIN_DIRS) {
    const f = path.join(d, name);
    try { if (fs.statSync(f).isFile()) return f; } catch (e) { continue; }
  }
  return null;
}
const CSS_SERVER = opt('--css-server') || config.cssServer || systemBin('vscode-css-language-server');
const MAX_DEPTH = 24;

function log(msg) { process.stderr.write('[css-lsp] ' + msg + '\n'); }

function encode(message) {
  const body = Buffer.from(JSON.stringify(message), 'utf8');
  return Buffer.concat([Buffer.from('Content-Length: ' + body.length + '\r\n\r\n', 'ascii'), body]);
}

function makeReader(onMessage) {
  let buf = Buffer.alloc(0);
  return (chunk) => {
    buf = Buffer.concat([buf, chunk]);
    for (;;) {
      const split = buf.indexOf('\r\n\r\n');
      if (split < 0) return;
      const m = /content-length:\s*(\d+)/i.exec(buf.subarray(0, split).toString('ascii'));
      if (!m) { buf = buf.subarray(split + 4); continue; }
      const start = split + 4;
      const len = Number(m[1]);
      if (buf.length < start + len) return;
      let msg = null;
      try { msg = JSON.parse(buf.subarray(start, start + len).toString('utf8')); } catch (e) { log('bad json: ' + e.message); }
      buf = buf.subarray(start + len);
      if (msg) onMessage(msg);
    }
  };
}

const docs = new Map();

function isEol(code) {
  return code === 13 || code === 10;
}
function lineStarts(text) {
  const starts = [0];
  for (let i = 0; i < text.length; i++) {
    const code = text.charCodeAt(i);
    if (isEol(code)) {
      if (code === 13 && i + 1 < text.length && text.charCodeAt(i + 1) === 10) i++;
      starts.push(i + 1);
    }
  }
  return starts;
}
function offsetAt(text, pos) {
  const starts = lineStarts(text);
  if (pos.line >= starts.length) return text.length;
  if (pos.line < 0) return 0;
  const lineOffset = starts[pos.line];
  if (pos.character <= 0) return lineOffset;
  const nextLineOffset = pos.line + 1 < starts.length ? starts[pos.line + 1] : text.length;
  let offset = Math.min(lineOffset + pos.character, nextLineOffset);
  while (offset > lineOffset && isEol(text.charCodeAt(offset - 1))) offset--;
  return offset;
}
function positionAt(text, offset) {
  offset = Math.max(0, Math.min(offset, text.length));
  const starts = lineStarts(text);
  let lo = 0, hi = starts.length - 1;
  while (lo < hi) {
    const mid = (lo + hi + 1) >> 1;
    if (starts[mid] <= offset) lo = mid; else hi = mid - 1;
  }
  while (offset > starts[lo] && isEol(text.charCodeAt(offset - 1))) offset--;
  return { line: lo, character: offset - starts[lo] };
}
function rangeAt(text, start, end) {
  return { start: positionAt(text, start), end: positionAt(text, end) };
}
function textInRange(text, range) {
  return text.slice(offsetAt(text, range.start), offsetAt(text, range.end));
}
function applyChanges(text, changes) {
  for (const c of changes || []) {
    if (!c.range) { text = c.text; continue; }
    let start = c.range.start, end = c.range.end;
    if (start.line > end.line || (start.line === end.line && start.character > end.character)) {
      const swap = start; start = end; end = swap;
    }
    const s = offsetAt(text, start);
    const e = offsetAt(text, end);
    text = text.slice(0, s) + c.text + text.slice(e);
  }
  return text;
}

const NAMED = {
  aliceblue: '#f0f8ff', antiquewhite: '#faebd7', aqua: '#00ffff', aquamarine: '#7fffd4', azure: '#f0ffff',
  beige: '#f5f5dc', bisque: '#ffe4c4', black: '#000000', blanchedalmond: '#ffebcd', blue: '#0000ff',
  blueviolet: '#8a2be2', brown: '#a52a2a', burlywood: '#deb887', cadetblue: '#5f9ea0', chartreuse: '#7fff00',
  chocolate: '#d2691e', coral: '#ff7f50', cornflowerblue: '#6495ed', cornsilk: '#fff8dc', crimson: '#dc143c',
  cyan: '#00ffff', darkblue: '#00008b', darkcyan: '#008b8b', darkgoldenrod: '#b8860b', darkgray: '#a9a9a9',
  darkgrey: '#a9a9a9', darkgreen: '#006400', darkkhaki: '#bdb76b', darkmagenta: '#8b008b',
  darkolivegreen: '#556b2f', darkorange: '#ff8c00', darkorchid: '#9932cc', darkred: '#8b0000',
  darksalmon: '#e9967a', darkseagreen: '#8fbc8f', darkslateblue: '#483d8b', darkslategray: '#2f4f4f',
  darkslategrey: '#2f4f4f', darkturquoise: '#00ced1', darkviolet: '#9400d3', deeppink: '#ff1493',
  deepskyblue: '#00bfff', dimgray: '#696969', dimgrey: '#696969', dodgerblue: '#1e90ff', firebrick: '#b22222',
  floralwhite: '#fffaf0', forestgreen: '#228b22', fuchsia: '#ff00ff', gainsboro: '#dcdcdc',
  ghostwhite: '#f8f8ff', gold: '#ffd700', goldenrod: '#daa520', gray: '#808080', grey: '#808080',
  green: '#008000', greenyellow: '#adff2f', honeydew: '#f0fff0', hotpink: '#ff69b4', indianred: '#cd5c5c',
  indigo: '#4b0082', ivory: '#fffff0', khaki: '#f0e68c', lavender: '#e6e6fa', lavenderblush: '#fff0f5',
  lawngreen: '#7cfc00', lemonchiffon: '#fffacd', lightblue: '#add8e6', lightcoral: '#f08080',
  lightcyan: '#e0ffff', lightgoldenrodyellow: '#fafad2', lightgray: '#d3d3d3', lightgrey: '#d3d3d3',
  lightgreen: '#90ee90', lightpink: '#ffb6c1', lightsalmon: '#ffa07a', lightseagreen: '#20b2aa',
  lightskyblue: '#87cefa', lightslategray: '#778899', lightslategrey: '#778899', lightsteelblue: '#b0c4de',
  lightyellow: '#ffffe0', lime: '#00ff00', limegreen: '#32cd32', linen: '#faf0e6', magenta: '#ff00ff',
  maroon: '#800000', mediumaquamarine: '#66cdaa', mediumblue: '#0000cd', mediumorchid: '#ba55d3',
  mediumpurple: '#9370d8', mediumseagreen: '#3cb371', mediumslateblue: '#7b68ee', mediumspringgreen: '#00fa9a',
  mediumturquoise: '#48d1cc', mediumvioletred: '#c71585', midnightblue: '#191970', mintcream: '#f5fffa',
  mistyrose: '#ffe4e1', moccasin: '#ffe4b5', navajowhite: '#ffdead', navy: '#000080', oldlace: '#fdf5e6',
  olive: '#808000', olivedrab: '#6b8e23', orange: '#ffa500', orangered: '#ff4500', orchid: '#da70d6',
  palegoldenrod: '#eee8aa', palegreen: '#98fb98', paleturquoise: '#afeeee', palevioletred: '#d87093',
  papayawhip: '#ffefd5', peachpuff: '#ffdab9', peru: '#cd853f', pink: '#ffc0cb', plum: '#dda0dd',
  powderblue: '#b0e0e6', purple: '#800080', red: '#ff0000', rebeccapurple: '#663399', rosybrown: '#bc8f8f',
  royalblue: '#4169e1', saddlebrown: '#8b4513', salmon: '#fa8072', sandybrown: '#f4a460', seagreen: '#2e8b57',
  seashell: '#fff5ee', sienna: '#a0522d', silver: '#c0c0c0', skyblue: '#87ceeb', slateblue: '#6a5acd',
  slategray: '#708090', slategrey: '#708090', snow: '#fffafa', springgreen: '#00ff7f', steelblue: '#4682b4',
  tan: '#d2b48c', teal: '#008080', thistle: '#d8bfd8', tomato: '#ff6347', turquoise: '#40e0d0',
  violet: '#ee82ee', wheat: '#f5deb3', white: '#ffffff', whitesmoke: '#f5f5f5', yellow: '#ffff00',
  yellowgreen: '#9acd32'
};

function clamp01(n) { return n < 0 ? 0 : n > 1 ? 1 : n; }

function parseHex(hex) {
  let h = hex.slice(1);
  if (h.length === 3 || h.length === 4) h = h.split('').map((c) => c + c).join('');
  if (h.length !== 6 && h.length !== 8) return null;
  const r = parseInt(h.slice(0, 2), 16);
  const g = parseInt(h.slice(2, 4), 16);
  const b = parseInt(h.slice(4, 6), 16);
  if (Number.isNaN(r) || Number.isNaN(g) || Number.isNaN(b)) return null;
  const alpha = h.length === 8 ? parseInt(h.slice(6, 8), 16) / 255 : 1;
  return { red: r / 255, green: g / 255, blue: b / 255, alpha };
}

function component(token, scale) {
  const t = token.trim();
  if (!t) return NaN;
  if (t.endsWith('%')) return clamp01(parseFloat(t) / 100);
  const n = parseFloat(t);
  return Number.isNaN(n) ? NaN : clamp01(n / scale);
}
function alphaComponent(token) {
  if (token === undefined) return 1;
  const t = token.trim();
  if (t.endsWith('%')) return clamp01(parseFloat(t) / 100);
  const n = parseFloat(t);
  return Number.isNaN(n) ? 1 : clamp01(n);
}
function angle(token) {
  const t = token.trim();
  const n = parseFloat(t);
  if (Number.isNaN(n)) return NaN;
  if (t.endsWith('turn')) return n * 360;
  if (t.endsWith('rad')) return (n * 180) / Math.PI;
  if (t.endsWith('grad')) return n * 0.9;
  return n;
}
function hslToRgb(h, s, l, alpha) {
  h = ((((h % 360) + 360) % 360) / 360);
  if (s === 0) return { red: l, green: l, blue: l, alpha };
  const q = l < 0.5 ? l * (1 + s) : l + s - l * s;
  const p = 2 * l - q;
  const hue = (t) => {
    if (t < 0) t += 1;
    if (t > 1) t -= 1;
    if (t < 1 / 6) return p + (q - p) * 6 * t;
    if (t < 1 / 2) return q;
    if (t < 2 / 3) return p + (q - p) * (2 / 3 - t) * 6;
    return p;
  };
  return { red: hue(h + 1 / 3), green: hue(h), blue: hue(h - 1 / 3), alpha };
}

function parseColor(input) {
  if (!input) return null;
  const v = String(input).trim().toLowerCase();
  if (!v) return null;
  if (v[0] === '#') return parseHex(v);
  const fn = /^(rgba?|hsla?)\(([\s\S]*)\)$/.exec(v);
  if (fn) {
    const args = fn[2].replace(/\//g, ' / ').replace(/,/g, ' ').split(/\s+/).filter(Boolean);
    if (args.length < 3) return null;
    const slash = args.indexOf('/');
    const alpha = alphaComponent(slash >= 0 ? args[slash + 1] : args[3]);
    if (fn[1] === 'rgb' || fn[1] === 'rgba') {
      const red = component(args[0], 255), green = component(args[1], 255), blue = component(args[2], 255);
      if (Number.isNaN(red) || Number.isNaN(green) || Number.isNaN(blue)) return null;
      return { red, green, blue, alpha };
    }
    const h = angle(args[0]), s = component(args[1], 100), l = component(args[2], 100);
    if (Number.isNaN(h) || Number.isNaN(s) || Number.isNaN(l)) return null;
    return hslToRgb(h, s, l, alpha);
  }
  const hex = NAMED[v];
  return hex ? parseHex(hex) : null;
}

function hexOf(color) {
  const byte = (n) => Math.round(clamp01(n) * 255).toString(16).padStart(2, '0');
  const alpha = color.alpha === undefined ? 1 : color.alpha;
  return '#' + byte(color.red) + byte(color.green) + byte(color.blue) + (alpha < 1 ? byte(alpha) : '');
}
function rgbOf(color) {
  const r = Math.round(clamp01(color.red) * 255);
  const g = Math.round(clamp01(color.green) * 255);
  const b = Math.round(clamp01(color.blue) * 255);
  const alpha = color.alpha === undefined ? 1 : color.alpha;
  return alpha < 1 ? 'rgba(' + r + ', ' + g + ', ' + b + ', ' + Number(alpha.toFixed(3)) + ')' : 'rgb(' + r + ', ' + g + ', ' + b + ')';
}

function parseVariables(text) {
  const masked = text.replace(/\/\*[\s\S]*?\*\//g, (m) => m.replace(/[^\n]/g, ' '));
  const vars = new Map();
  const blockRe = /([^{}]+)\{([^{}]*)\}/g;
  let b;
  while ((b = blockRe.exec(masked))) {
    const root = /:root|(^|[\s,])(html|\*)([\s,]|$)/.test(b[1]);
    const bodyStart = b.index + b[1].length + 1;
    const declRe = /(--[-\w]+)\s*:\s*([^;}]+)/g;
    let d;
    while ((d = declRe.exec(b[2]))) {
      const raw = d[2].trim();
      if (!raw) continue;
      const name = d[1];
      let valueStart = bodyStart + d.index + d[0].indexOf(':') + 1;
      while (valueStart < text.length && /\s/.test(text[valueStart])) valueStart++;
      const cur = vars.get(name);
      if (!cur || (root && !cur.root)) vars.set(name, { value: raw, root, valueStart, valueLength: raw.length });
    }
  }
  return vars;
}

function topLevelComma(inner) {
  let depth = 0;
  for (let i = 0; i < inner.length; i++) {
    const c = inner[i];
    if (c === '(') depth++;
    else if (c === ')') depth--;
    else if (c === ',' && depth === 0) return i;
  }
  return -1;
}

function findVarRefs(text) {
  const refs = [];
  let i = 0;
  while (i < text.length) {
    const idx = text.indexOf('var(', i);
    if (idx < 0) break;
    if (idx > 0 && /[-\w]/.test(text[idx - 1])) { i = idx + 4; continue; }
    let depth = 1, j = idx + 4;
    while (j < text.length && depth > 0) {
      const c = text[j];
      if (c === '(') depth++;
      else if (c === ')') depth--;
      j++;
    }
    const inner = text.slice(idx + 4, depth === 0 ? j - 1 : text.length);
    const comma = topLevelComma(inner);
    const name = (comma < 0 ? inner : inner.slice(0, comma)).trim();
    const fallback = comma < 0 ? null : inner.slice(comma + 1).trim();
    if (/^--[-\w]+$/.test(name)) refs.push({ name, fallback, start: idx, end: depth === 0 ? j : text.length });
    i = depth === 0 ? j : text.length;
  }
  return refs;
}

function resolveVar(name, vars, seen) {
  const entry = vars.get(name);
  if (!entry || seen.has(name) || seen.size >= MAX_DEPTH) return null;
  const next = new Set(seen);
  next.add(name);
  return substitute(entry.value, vars, next);
}

function substitute(value, vars, seen) {
  let out = '';
  let i = 0;
  while (i < value.length) {
    const idx = value.indexOf('var(', i);
    if (idx < 0) { out += value.slice(i); break; }
    if (idx > 0 && /[-\w]/.test(value[idx - 1])) { out += value.slice(i, idx + 4); i = idx + 4; continue; }
    out += value.slice(i, idx);
    let depth = 1, j = idx + 4;
    while (j < value.length && depth > 0) {
      const c = value[j];
      if (c === '(') depth++;
      else if (c === ')') depth--;
      j++;
    }
    const inner = value.slice(idx + 4, depth === 0 ? j - 1 : value.length);
    const comma = topLevelComma(inner);
    const name = (comma < 0 ? inner : inner.slice(0, comma)).trim();
    const fallback = comma < 0 ? null : inner.slice(comma + 1).trim();
    let resolved = /^--[-\w]+$/.test(name) ? resolveVar(name, vars, seen) : null;
    if (resolved === null && fallback) resolved = substitute(fallback, vars, seen);
    out += resolved === null ? value.slice(idx, depth === 0 ? j : value.length) : resolved;
    i = depth === 0 ? j : value.length;
  }
  return out;
}

function colorForRef(ref, vars) {
  let value = resolveVar(ref.name, vars, new Set());
  if ((value === null || value === '') && ref.fallback) value = substitute(ref.fallback, vars, new Set());
  return parseColor(value);
}

function variableColorInfos(text) {
  const vars = parseVariables(text);
  if (!vars.size) return [];
  const infos = [];
  for (const ref of findVarRefs(text)) {
    const color = colorForRef(ref, vars);
    if (color) infos.push({ range: rangeAt(text, ref.start, ref.end), color });
  }
  return infos;
}

function hoverForVar(text, offset) {
  const vars = parseVariables(text);
  if (!vars.size) return null;
  for (const ref of findVarRefs(text)) {
    if (offset < ref.start || offset > ref.end) continue;
    let value = resolveVar(ref.name, vars, new Set());
    if ((value === null || value === '') && ref.fallback) value = substitute(ref.fallback, vars, new Set());
    const lines = ['`var(' + ref.name + ')`'];
    if (value !== null && value !== '') lines.push('Resolved value: `' + value + '`');
    const color = parseColor(value);
    if (color) lines.push('Color: `' + hexOf(color) + '`');
    return { contents: { kind: 'markdown', value: lines.join('\n\n') }, range: rangeAt(text, ref.start, ref.end) };
  }
  return null;
}

function colorPresentations(text, range, color) {
  const snippet = textInRange(text, range);
  if (!/^\s*var\(/.test(snippet)) return null;
  const match = /var\(\s*(--[-\w]+)/.exec(snippet);
  const vars = parseVariables(text);
  const out = [{ label: snippet.trim(), textEdit: { range, newText: snippet } }];
  if (match) {
    const entry = vars.get(match[1]);
    if (entry) {
      const defRange = rangeAt(text, entry.valueStart, entry.valueStart + entry.valueLength);
      out.push({ label: match[1] + ': ' + hexOf(color), textEdit: { range: defRange, newText: hexOf(color) } });
      out.push({ label: match[1] + ': ' + rgbOf(color), textEdit: { range: defRange, newText: rgbOf(color) } });
    }
  }
  return out;
}

function mergeColors(base, extra) {
  const seen = new Set(base.map((c) => c.range.start.line + ':' + c.range.start.character));
  for (const c of extra) {
    const key = c.range.start.line + ':' + c.range.start.character;
    if (!seen.has(key)) { seen.add(key); base.push(c); }
  }
  base.sort(
    (a, b) =>
      a.range.start.line - b.range.start.line ||
      a.range.start.character - b.range.start.character ||
      a.range.end.character - b.range.end.character
  );
  return base;
}

function toMarkdown(contents) {
  if (!contents) return '';
  if (Array.isArray(contents)) return contents.map(toMarkdown).filter(Boolean).join('\n\n');
  if (typeof contents === 'string') return contents;
  if (contents.language) return '```' + contents.language + '\n' + contents.value + '\n```';
  return contents.value || '';
}

if (!CSS_SERVER) { log('missing --css-server <path> (or cssServer in config.json)'); process.exit(1); }

function spawnChild(name, entry, critical) {
  const viaNode = /\.(?:c|m)?js$/i.test(entry);
  const env = Object.assign({}, process.env, {
    PATH: path.dirname(process.execPath) + path.delimiter + (process.env.PATH || '/usr/local/bin:/usr/bin:/bin'),
  });
  const stdio = ['pipe', 'pipe', 'inherit'];
  log('starting ' + name + ' server: ' + entry);
  const proc = viaNode ? spawn(process.execPath, [entry, '--stdio'], { stdio, env }) : spawn(entry, ['--stdio'], { stdio, env });
  const child = {
    name,
    alive: true,
    send(m) { if (this.alive) { try { proc.stdin.write(encode(m)); } catch (e) { this.alive = false; } } },
  };
  proc.stdin.on('error', () => {});
  proc.on('error', (e) => { log(name + ' server cannot start: ' + e.message); gone(child, critical, 1); });
  proc.on('exit', (code) => { log(name + ' server exited with ' + code); gone(child, critical, code); });
  proc.stdout.on('data', makeReader((msg) => onChildMessage(child, msg)));
  child.proc = proc;
  return child;
}
function gone(child, critical, code) {
  if (!child.alive) return;
  child.alive = false;
  if (critical) process.exit(code === null || code === undefined ? 1 : code);
  for (const [id, p] of Array.from(pending)) { pending.delete(id); try { toClient(finish(p, { jsonrpc: '2.0', id })); } catch (e) { log('flush failed: ' + e.message); } }
}

const css = spawnChild('css', CSS_SERVER, true);
const toClient = (m) => process.stdout.write(encode(m));
const pending = new Map();
let initId = null;

process.stdin.on('data', makeReader((msg) => {
  try { track(msg); } catch (e) { log('client message handling failed: ' + e.stack); }
  route(msg);
}));
process.stdin.on('end', () => { css.proc.stdin.end(); });
process.on('SIGTERM', () => { css.proc.kill(); });

function track(msg) {
  switch (msg.method) {
    case 'initialize': {
      const p = msg.params || {};
      if (msg.id !== undefined) initId = msg.id;
      break;
    }
    case 'textDocument/didOpen':
      docs.set(msg.params.textDocument.uri, msg.params.textDocument.text);
      break;
    case 'textDocument/didChange': {
      const uri = msg.params.textDocument.uri;
      if (docs.has(uri)) docs.set(uri, applyChanges(docs.get(uri), msg.params.contentChanges));
      break;
    }
    case 'textDocument/didClose':
      docs.delete(msg.params.textDocument.uri);
      break;
    default:
  }
}

function route(msg) {
  if (msg.method === undefined) { css.send(msg); return; }
  if (msg.id === undefined) { css.send(msg); return; }
  switch (msg.method) {
    case 'textDocument/documentColor':
      pending.set(msg.id, { method: msg.method, uri: msg.params.textDocument.uri, range: msg.params.range });
      css.send(msg);
      break;
    case 'textDocument/hover':
      pending.set(msg.id, { method: msg.method, uri: msg.params.textDocument.uri, position: msg.params.position });
      css.send(msg);
      break;
    case 'textDocument/colorPresentation': {
      const text = docs.get(msg.params.textDocument.uri);
      const snippet = text === undefined ? '' : textInRange(text, msg.params.range);
      if (text !== undefined && /^\s*var\(/.test(snippet)) {
        const pres = colorPresentations(text, msg.params.range, msg.params.color);
        toClient({ jsonrpc: '2.0', id: msg.id, result: pres || [] });
        break;
      }
      css.send(msg);
      break;
    }
    default:
      css.send(msg);
  }
}

function onChildMessage(child, msg) {
  if (msg.method !== undefined) { toClient(msg); return; }
  if (msg.id !== undefined && msg.id === initId) {
    try { patchCapabilities(msg); } catch (e) { log('capability patch failed: ' + e.stack); }
    toClient(msg);
    return;
  }
  const p = pending.get(msg.id);
  if (p) { pending.delete(msg.id); toClient(finish(p, msg)); return; }
  toClient(msg);
}

function patchCapabilities(msg) {
  const caps = msg.result && msg.result.capabilities;
  if (!caps) return;
  const cp = caps.colorProvider;
  if (!cp || (typeof cp === 'object' && !cp.documentSelector)) caps.colorProvider = true;
}

function finish(p, msg) {
  if (p.method === 'textDocument/documentColor') {
    const text = docs.get(p.uri);
    let extra = text === undefined ? [] : variableColorInfos(text);
    if (text !== undefined && p.range) {
      const from = offsetAt(text, p.range.start);
      const to = offsetAt(text, p.range.end);
      extra = extra.filter((c) => {
        const at = offsetAt(text, c.range.start);
        return at >= from && at <= to;
      });
    }
    const base = !msg.error && Array.isArray(msg.result) ? msg.result.slice() : [];
    if (base.length || extra.length) {
      delete msg.error;
      msg.result = mergeColors(base, extra);
    }
    return msg;
  }
  if (p.method === 'textDocument/hover') {
    const text = docs.get(p.uri);
    if (text === undefined) return msg;
    const mine = hoverForVar(text, offsetAt(text, p.position));
    if (!mine) return msg;
    if (msg.error || !msg.result) {
      delete msg.error;
      msg.result = mine;
      return msg;
    }
    const merged = toMarkdown(msg.result.contents);
    msg.result = {
      contents: { kind: 'markdown', value: (merged ? merged + '\n\n---\n\n' : '') + mine.contents.value },
      range: msg.result.range || mine.range,
    };
    return msg;
  }
  return msg;
}
