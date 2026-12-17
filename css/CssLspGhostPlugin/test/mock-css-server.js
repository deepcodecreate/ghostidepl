const frame = (m) => { const b = Buffer.from(JSON.stringify(m)); return Buffer.concat([Buffer.from('Content-Length: ' + b.length + '\r\n\r\n'), b]); };
let buf = Buffer.alloc(0);
process.stdin.on('data', (c) => {
  buf = Buffer.concat([buf, c]);
  for (;;) {
    const s = buf.indexOf('\r\n\r\n'); if (s < 0) return;
    const len = Number(/content-length:\s*(\d+)/i.exec(buf.subarray(0, s).toString())[1]);
    if (buf.length < s + 4 + len) return;
    const m = JSON.parse(buf.subarray(s + 4, s + 4 + len).toString()); buf = buf.subarray(s + 4 + len);
    process.stderr.write('[mock-css] got ' + (m.method || 'response') + '\n');
    if (m.method === 'initialize') process.stdout.write(frame({ jsonrpc: '2.0', id: m.id, result: { capabilities: { hoverProvider: true } } }));
    else if (m.method === 'textDocument/documentColor') process.stdout.write(frame({ jsonrpc: '2.0', id: m.id, result: [{ range: { start: { line: 4, character: 9 }, end: { line: 4, character: 16 } }, color: { red: 0, green: 1, blue: 0, alpha: 1 } }] }));
    else if (m.method === 'textDocument/hover') process.stdout.write(frame({ jsonrpc: '2.0', id: m.id, result: { contents: { kind: 'markdown', value: 'css hover' }, range: { start: { line: 0, character: 0 }, end: { line: 0, character: 1 } } } }));
    else if (m.method === 'textDocument/colorPresentation') process.stdout.write(frame({ jsonrpc: '2.0', id: m.id, result: [{ label: 'css-hex', textEdit: { range: m.params.range, newText: '#123456' } }] }));
    else if (m.method === 'custom/echo') process.stdout.write(frame({ jsonrpc: '2.0', id: m.id, result: { echoed: m.params } }));
    else if (m.method === 'exit') process.exit(0);
  }
});
