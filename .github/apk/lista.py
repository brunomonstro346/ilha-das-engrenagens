# Lista da versão (atual.txt): número, novidades e o resumo (sha256) de cada arquivo do jogo.
# Vai dentro do APK e, assinada, na Release: o app compara as duas e baixa só o que mudou.
# uso: lista.py <pasta www> <versão> <link do APK> <pasta de saída dos .gz>
import gzip, hashlib, os, re, sys
www, ver, apk, out = sys.argv[1:5]
aqui = os.path.dirname(os.path.abspath(__file__))
nativo = re.search(r'NATIVO = (\d+)', open(os.path.join(aqui, 'MainActivity.java'), encoding='utf-8').read()).group(1)
L = ['ver ' + ver, 'nativo ' + nativo, 'apk ' + apk]
# novidades.txt: "# versão" e embaixo uma novidade por linha (as mais novas em cima)
v, n = None, 0
for l in open(os.path.join(aqui, 'novidades.txt'), encoding='utf-8'):
    l = l.strip()
    if l.startswith('#'): v = l[1:].strip()
    elif l and v and v.isdigit() and int(v) <= int(ver) and n < 40: L.append('nota %s %s' % (v, l)); n += 1
os.makedirs(out, exist_ok=True)
for r, d, fs in os.walk(www):
    d.sort()
    for f in sorted(fs):
        p = os.path.join(r, f); c = os.path.relpath(p, www).replace(os.sep, '/')
        if c == 'atual.txt': continue
        b = open(p, 'rb').read(); h = hashlib.sha256(b).hexdigest(); g = os.path.join(out, h + '.gz')
        if not os.path.exists(g):
            with open(g, 'wb') as o: o.write(gzip.compress(b, 9, mtime=0))
        L.append('f %s %d %d %s' % (h, len(b), os.path.getsize(g), c))
open(os.path.join(www, 'atual.txt'), 'w', encoding='utf-8', newline='\n').write('\n'.join(L) + '\n')
print('lista da versão', ver, '- app', nativo, '-', sum(l.startswith('f ') for l in L), 'arquivos,', n, 'novidades')
