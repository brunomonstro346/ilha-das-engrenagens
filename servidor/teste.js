// confere o servidor publicado: dois celulares de mentira entram numa sala e trocam mensagens
const W = require('ws'), U = process.argv[2], O = { origin: 'https://brunomonstro346.github.io' }, sala = 'ilha-teste-' + Date.now().toString(36);
const entra = id => new Promise((ok, no) => { const w = new W(U, O); w.on('error', no); w.on('open', () => w.send('j' + JSON.stringify([1, sala, id, 'segredo-' + id + '-123', { name: id }]))); w.on('message', d => { d = d.toString(); if (d[0] === 'J') ok({ w, n: JSON.parse(d.slice(1))[1] }); if (d[0] === 'X') no(new Error(d)); }); });
(async () => {
  const a = await entra('a'), b = await entra('b'), L = [];
  b.w.on('message', d => { d = d.toString(); if (d[0] === 'b') L.push(performance.now() - JSON.parse(d.split('|')[2]).t); });
  for (let i = 0; i < 20; i++) { a.w.send('b' + a.n + '|st|' + JSON.stringify({ t: performance.now() })); await new Promise(r => setTimeout(r, 100)); }
  await new Promise(r => setTimeout(r, 800)); L.sort((x, y) => x - y); console.log('recebidas ' + L.length + '/20 · ida de um celular ao outro: ' + (L[10] || 0).toFixed(0) + ' ms (medido da máquina do GitHub, longe do Brasil)');
  process.exit(L.length >= 19 ? 0 : 1);
})().catch(e => { console.error('falhou', e.message); process.exit(1); });
setTimeout(() => process.exit(1), 30000);
