// Servidor das partidas do Cyber Chase: cada partida é uma sala, e o servidor só repassa na hora as mensagens de um celular para os outros da mesma sala.
// Quem está em cada sala também fica aqui (presença). Contas, chaves e amigos continuam no Supabase.
//
// Mensagens (texto; a 1ª letra diz o que é):
//   celular -> servidor: j[cid,"sala","id","segredo",dados|null] entra · t<sala>|dados avisa os dados · l<sala> sai · b<sala>|evento|dados repassa · p<n> teste de ping
//   servidor -> celular: J[cid,sala,{id:dados}] entrou · P<sala>|["id",dados] · L<sala>|"id" · b<sala>|evento|dados · o<n> · X[cid,"motivo"]
'use strict';
const http = require('http');
const { WebSocketServer } = require('ws');

const PORTA = +process.env.PORT || 8080;
const TESTE = !!process.env.TESTE;
const MAX_CONEXOES = 600, MAX_NA_SALA = 40, MAX_SALAS_POR_CELULAR = 4, MAX_TAMANHO = 32 * 1024;
const VOLTA_MS = 4000;          // quem perdeu a rede tem este tempo para voltar antes de sair da sala
const POR_SEGUNDO = 70, RAJADA = 160; // mensagens por celular
const FILA_CHEIA = 48 * 1024;   // celular com a rede entupida: posição velha é descartada em vez de atrasar tudo
const REPETE = new Set(['st', 'bs', 'os', 'ob', 'gs', 'ws', 'cs']); // mensagens que se repetem o tempo todo
const ORIGENS = new Set(['https://brunomonstro346.github.io', 'https://localhost', 'capacitor://localhost']);

const salas = new Map(), porNumero = new Map();
let numero = 1, repassadas = 0, porSeg = 0, entregues = 0, entSeg = 0;

class Sala {
  constructor(nome) { this.nome = nome; this.n = numero++; this.g = new Map(); salas.set(nome, this); porNumero.set(this.n, this); }
  todos(txt, menos, repete) {
    for (const m of this.g.values()) {
      if (m === menos || !m.ws || m.ws.readyState !== 1) continue;
      if (repete && m.ws.bufferedAmount > FILA_CHEIA) continue;
      m.ws.send(txt); entregues++;
    }
  }
  sai(id, m) {
    if (this.g.get(id) !== m) return;
    clearTimeout(m.tm); this.g.delete(id); if (m.ws) m.ws.S.delete(this.n);
    if (this.g.size) this.todos('L' + this.n + '|' + JSON.stringify(id)); else { salas.delete(this.nome); porNumero.delete(this.n); }
  }
}

function entra(ws, txt) {
  const [cid, nome, id, seg, dados] = JSON.parse(txt), nao = q => ws.send('X' + JSON.stringify([cid, q]));
  if (typeof nome !== 'string' || !/^ilha-[\w-]{1,60}$/.test(nome) || typeof id !== 'string' || !/^[\w-]{1,40}$/.test(id) || typeof seg !== 'string' || seg.length < 8 || seg.length > 64) return nao('pedido');
  if (ws.S.size >= MAX_SALAS_POR_CELULAR) return nao('salas');
  const s = salas.get(nome) || new Sala(nome), a = s.g.get(id);
  if (a && a.seg !== seg) return nao('id');            // ninguém entra no lugar de outro jogador
  if (!a && s.g.size >= MAX_NA_SALA) return nao('cheia');
  if (a) { clearTimeout(a.tm); if (a.ws && a.ws !== ws) { a.ws.S.delete(s.n); if (a.ws.readyState === 1) a.ws.send('X' + JSON.stringify([a.cid, 'outro'])); } }
  const m = { ws, seg, cid, d: dados && typeof dados === 'object' ? dados : a ? a.d : null, tm: 0 };
  s.g.set(id, m); ws.S.set(s.n, { s, id, m });
  const p = {}; for (const [k, v] of s.g) if (v.d) p[k] = v.d;
  ws.send('J' + JSON.stringify([cid, s.n, p]));
  if (m.d) s.todos('P' + s.n + '|' + JSON.stringify([id, m.d]), m);
}

function recebe(ws, txt) {
  // limite por celular (balde que enche com o tempo)
  const t = Date.now(); ws.balde = Math.min(RAJADA, ws.balde + (t - ws.bt) * POR_SEGUNDO / 1000); ws.bt = t; if (ws.balde < 1) return; ws.balde--;
  const c = txt[0];
  if (c === 'b') {
    const i = txt.indexOf('|'), q = ws.S.get(+txt.slice(1, i)); if (i < 0 || !q) return;
    const j = txt.indexOf('|', i + 1); if (j < 0 || j - i > 12) return;
    repassadas++; q.s.todos(txt, q.m, REPETE.has(txt.slice(i + 1, j)));
  } else if (c === 'p') ws.send('o' + txt.slice(1, 20));
  else if (c === 'j') entra(ws, txt.slice(1));
  else if (c === 't') {
    const i = txt.indexOf('|'), q = ws.S.get(+txt.slice(1, i)); if (!q || txt.length > 4096) return;
    q.m.d = JSON.parse(txt.slice(i + 1)); q.s.todos('P' + q.s.n + '|' + JSON.stringify([q.id, q.m.d]));
  } else if (c === 'l') { const q = ws.S.get(+txt.slice(1)); if (q) q.s.sai(q.id, q.m); }
}

const srv = http.createServer((q, r) => {
  const m = process.memoryUsage();
  r.writeHead(q.url === '/' || q.url === '/saude' ? 200 : 404, { 'content-type': 'application/json', 'access-control-allow-origin': '*', 'cache-control': 'no-store' });
  r.end(JSON.stringify({ ok: true, jogo: 'Cyber Chase', regiao: process.env.REGIAO || process.env.FLY_REGION || 'local', celulares: wss.clients.size, salas: salas.size, repassadas_s: porSeg, entregues_s: entSeg, memoria_mb: Math.round(m.rss / 1048576), ligado_min: Math.round(process.uptime() / 60) }));
});
const wss = new WebSocketServer({ noServer: true, maxPayload: MAX_TAMANHO, perMessageDeflate: false, clientTracking: true });
srv.on('upgrade', (q, so, h) => {
  const o = q.headers.origin || '';
  if (q.url.split('?')[0] !== '/ws' || !(ORIGENS.has(o) || TESTE) || wss.clients.size >= MAX_CONEXOES) { so.end('HTTP/1.1 403 Forbidden\r\nConnection: close\r\n\r\n'); return; }
  wss.handleUpgrade(q, so, h, ws => {
    ws.S = new Map(); ws.balde = RAJADA; ws.bt = Date.now(); ws.vivo = true;
    ws.on('pong', () => { ws.vivo = true; });
    ws.on('message', (d, bin) => { ws.vivo = true; if (bin) return; try { recebe(ws, d.toString()); } catch (e) { /* mensagem quebrada: ignora */ } });
    ws.on('error', () => {});
    ws.on('close', () => { for (const q of ws.S.values()) { q.m.ws = null; q.m.tm = setTimeout(() => q.s.sai(q.id, q.m), VOLTA_MS); } ws.S.clear(); });
  });
});
setInterval(() => { for (const ws of wss.clients) { if (!ws.vivo) { ws.terminate(); continue; } ws.vivo = false; ws.ping(); } }, 9000);
setInterval(() => { porSeg = repassadas; entSeg = entregues; repassadas = entregues = 0; }, 1000);
process.on('uncaughtException', e => console.error('erro', e));
// atualização do servidor: avisa os celulares, que voltam sozinhos para a mesma sala
for (const s of ['SIGINT', 'SIGTERM']) process.on(s, () => { for (const ws of wss.clients) ws.close(1012, 'atualizando'); setTimeout(() => process.exit(0), 400); });
srv.listen(PORTA, '0.0.0.0', () => console.log('salas do Cyber Chase na porta ' + PORTA));
