#!/usr/bin/env python3
# Injeta os dados da montagem oficial no index.html (versão, token secreto, data) e
# mistura iscas (tokens falsos) para dificultar a leitura por quem copiar.
import sys, re, random, string, datetime
path, ver, token = sys.argv[1], sys.argv[2], (sys.argv[3] if len(sys.argv) > 3 else '')
s = open(path, encoding='utf-8').read()
at = datetime.datetime.utcnow().strftime('%Y-%m-%d %H:%M')
if not token:
    token = ''.join(random.choice(string.ascii_letters + string.digits) for _ in range(40))
s = s.replace('__CC_VER__', ver).replace('__CC_TOKEN__', token).replace('__CC_AT__', at)
# iscas: constantes com cara de token, só uma é a verdadeira (acima)
def fake():
    return ''.join(random.choice(string.ascii_letters + string.digits) for _ in range(40))
decoys = ''.join("const _b%d={ver:'%s',token:'%s',at:'%s'};" % (i, ver, fake(), at) for i in range(1, 5))
s = s.replace('const CC_BUILD=', decoys + '\nconst CC_BUILD=', 1)
open(path, 'w', encoding='utf-8').write(s)
print('secinject: ver=%s token=%d chars, %d iscas' % (ver, len(token), 4))
