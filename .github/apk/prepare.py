# Ajusta o projeto Android gerado pelo Capacitor: paisagem, tela cheia, microfone, ícone e versão.
import os, re, shutil, sys

app = sys.argv[1]          # pasta do projeto Capacitor (contém android/)
ver = sys.argv[2]          # número da versão do jogo (ex.: 106)
build = sys.argv[3]        # número da montagem (sobe sempre)
src = os.path.join(os.path.dirname(__file__))
A = os.path.join(app, 'android', 'app', 'src', 'main')

# manifesto: paisagem, microfone
mf = os.path.join(A, 'AndroidManifest.xml')
s = open(mf).read()
s = s.replace('<activity', '<activity android:screenOrientation="sensorLandscape" android:resizeableActivity="false"', 1)
perms = ['android.permission.RECORD_AUDIO', 'android.permission.MODIFY_AUDIO_SETTINGS', 'android.permission.VIBRATE']
for p in perms:
    if p not in s:
        s = s.replace('</manifest>', '    <uses-permission android:name="%s" />\n</manifest>' % p)
# volta do login com Google: o navegador abre com.brunomonstro346.cyberchase://login e o Android devolve para o jogo
if 'android:host="login"' not in s:
    s = s.replace('</activity>', '''    <intent-filter>
                <action android:name="android.intent.action.VIEW" />
                <category android:name="android.intent.category.DEFAULT" />
                <category android:name="android.intent.category.BROWSABLE" />
                <data android:scheme="com.brunomonstro346.cyberchase" android:host="login" />
            </intent-filter>
        </activity>''', 1)
open(mf, 'w').write(s)

# tela cheia também no tema (antes do jogo abrir) e usando a área do entalhe da câmera
st = os.path.join(A, 'res', 'values', 'styles.xml')
s = open(st).read()
extra = ('<item name="android:windowFullscreen">true</item>'
         '<item name="android:windowLayoutInDisplayCutoutMode">shortEdges</item>')
s = re.sub(r'(<style name="AppTheme.NoActionBar"[^>]*>)', r'\1' + extra, s)
s = re.sub(r'(<style name="AppTheme.NoActionBarLaunch"[^>]*>)', r'\1' + extra, s)
open(st, 'w').write(s)

# MainActivity com tela cheia de verdade
for root, _, files in os.walk(os.path.join(A, 'java')):
    for f in files:
        if f == 'MainActivity.java':
            shutil.copy(os.path.join(src, 'MainActivity.java'), os.path.join(root, f))
            shutil.copy(os.path.join(src, 'Atual.java'), os.path.join(root, 'Atual.java'))

# ícone do jogo em todos os tamanhos (tira o ícone adaptativo padrão do Capacitor)
res = os.path.join(A, 'res')
shutil.rmtree(os.path.join(res, 'mipmap-anydpi-v26'), ignore_errors=True)
icon = os.path.join(app, 'www', 'icon-512.png')
try:
    from PIL import Image
    im = Image.open(icon).convert('RGBA')
    for d, px in {'mdpi': 48, 'hdpi': 72, 'xhdpi': 96, 'xxhdpi': 144, 'xxxhdpi': 192}.items():
        folder = os.path.join(res, 'mipmap-' + d)
        os.makedirs(folder, exist_ok=True)
        r = im.resize((px, px), Image.LANCZOS)
        for n in ('ic_launcher.png', 'ic_launcher_round.png', 'ic_launcher_foreground.png'):
            r.save(os.path.join(folder, n))
except Exception as e:
    print('ícone padrão mantido:', e)

# versão que aparece no Android
g = os.path.join(app, 'android', 'app', 'build.gradle')
s = open(g).read()
s = re.sub(r'versionCode \d+', 'versionCode ' + build, s)
s = re.sub(r'versionName "[^"]*"', 'versionName "%s"' % ver, s)
open(g, 'w').write(s)
print('projeto Android ajustado: versão', ver, 'montagem', build)
