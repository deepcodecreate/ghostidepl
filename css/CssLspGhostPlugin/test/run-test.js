const { spawn } = require('child_process');
const path = require('path');
const assert = require('assert');
const srv = spawn(process.execPath, [path.join(__dirname, '../app/src/main/assets/css-lsp.js'), '--css-server', path.join(__dirname, 'mock-css-server.js'), '--stdio'], { stdio: ['pipe', 'pipe', 'inherit'] });
const frame = (m) => { const b = Buffer.from(JSON.stringify(m)); return Buffer.concat([Buffer.from('Content-Length: ' + b.length + '\r\n\r\n'), b]); };
let buf = Buffer.alloc(0); const waiters = new Map();
srv.stdout.on('data', (c) => { buf = Buffer.concat([buf, c]); for (;;) { const s = buf.indexOf('\r\n\r\n'); if (s < 0) return; const len = Number(/content-length:\s*(\d+)/i.exec(buf.subarray(0, s).toString())[1]); if (buf.length < s + 4 + len) return; const m = JSON.parse(buf.subarray(s + 4, s + 4 + len).toString()); buf = buf.subarray(s + 4 + len); if (m.method) { srv.stdin.write(frame({ jsonrpc: '2.0', id: m.id, result: null })); continue; } if (waiters.has(m.id)) { waiters.get(m.id)(m); waiters.delete(m.id); } } });
let id = 0;
const req = (method, params) => new Promise((res) => { const i = ++id; waiters.set(i, res); srv.stdin.write(frame({ jsonrpc: '2.0', id: i, method, params })); });
const note = (method, params) => srv.stdin.write(frame({ jsonrpc: '2.0', method, params }));
const uri = 'file:///x/style.css';
const TEXT = [
  ':root{--mycolor:gold;--brand:#1e90ff;--alias:var(--brand)}',
  '.a{color:var(--mycolor)}',
  '.b{background:var(--alias)}',
  '.c{border-color:var(--missing,#ff0000)}',
  '.d{color:#00ff00}',
  '',
].join('\n');
const near = (a, b) => Math.abs(a - b) < 0.01;
const colorAt = (r, line, character) => (r.result || []).find((c) => c.range.start.line === line && c.range.start.character === character);
(async () => {
  const init = await req('initialize', { rootUri: 'file:///x', capabilities: {} });
  assert.strictEqual(init.result.capabilities.colorProvider, true, 'colorProvider must be advertised');
  note('initialized', {});
  note('textDocument/didOpen', { textDocument: { uri, languageId: 'css', version: 1, text: TEXT } });

  const colors = await req('textDocument/documentColor', { textDocument: { uri } });
  console.log('documentColor ->', colors.result.map((c) => c.range.start.line + ':' + c.range.start.character));

  const gold = colorAt(colors, 1, 9);
  assert(gold, 'var(--mycolor) usage must be colored');
  assert(near(gold.color.red, 1) && near(gold.color.green, 0.843) && near(gold.color.blue, 0) && near(gold.color.alpha, 1), 'gold #ffd700 expected');

  const blue = colorAt(colors, 2, 14);
  assert(blue && near(blue.color.red, 0.118) && near(blue.color.green, 0.565) && near(blue.color.blue, 1), 'nested var(--alias) -> #1e90ff expected');

  const fallback = colorAt(colors, 3, 16);
  assert(fallback && near(fallback.color.red, 1) && near(fallback.color.green, 0) && near(fallback.color.blue, 0), 'fallback color expected');

  const literal = colorAt(colors, 4, 9);
  assert(literal && near(literal.color.green, 1), 'stock server color must be preserved');
  assert.strictEqual(colors.result.length, 5, 'four var() refs + one stock color expected');

  const h = await req('textDocument/hover', { textDocument: { uri }, position: { line: 1, character: 12 } });
  console.log('hover ->', JSON.stringify(h.result.contents.value));
  assert(h.result.contents.value.includes('css hover') && h.result.contents.value.includes('#ffd700'));

  const pres = await req('textDocument/colorPresentation', { textDocument: { uri }, range: { start: { line: 1, character: 9 }, end: { line: 1, character: 24 } }, color: { red: 1, green: 0.843, blue: 0, alpha: 1 } });
  console.log('colorPresentation(var) ->', pres.result.map((p) => p.label));
  const def = pres.result.find((p) => p.textEdit.range.start.line === 0 && p.textEdit.range.start.character === 16);
  assert(def && def.textEdit.newText === '#ffd700', 'editing the swatch must rewrite the :root definition');

  const pass = await req('textDocument/colorPresentation', { textDocument: { uri }, range: { start: { line: 4, character: 9 }, end: { line: 4, character: 16 } }, color: { red: 0, green: 1, blue: 0, alpha: 1 } });
  assert.deepStrictEqual(pass.result.map((p) => p.label), ['css-hex'], 'literal ranges pass through');

  const echo = await req('custom/echo', { a: 1 });
  assert.deepStrictEqual(echo.result, { echoed: { a: 1 } });

  note('exit');
  console.log('MAIN SCENARIO PASSED');
  setTimeout(() => process.exit(0), 100);
})().catch((e) => { console.error('FAIL', e); process.exit(1); });
