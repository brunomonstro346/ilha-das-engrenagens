mkdir -p out; P=com.brunomonstro346.cyberchase
(cd ../srv && python3 -m http.server 8099 > $OLDPWD/out/srv.log 2>&1) & 
adb install -r t.apk; adb logcat -c; adb logcat -v time > out/log.txt &
f(){ adb exec-out screencap -p > out/$1.png; echo "== $1 $(date +%T)"; }
toca(){ for i in $(seq 25); do adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb shell cat /sdcard/u.xml > out/u.xml 2>/dev/null; l=$(grep -o "text=\"$1\"[^>]*bounds=\"[^\"]*\"" out/u.xml | head -1 | grep -o '\[[0-9,]*\]\[[0-9,]*\]' | tr '[],' '   '); if [ -n "$l" ]; then set -- $l; adb shell input tap $((($1+$3)/2)) $((($2+$4)/2)); echo "tocou"; return; fi; sleep 3; done; echo "nao achou $1"; }
adb shell am start -W -n $P/.MainActivity; sleep 40; f 1_abriu
toca "ATUALIZAR AGORA"; sleep 1; f 2_baixando; for i in $(seq 40); do grep -q "atualizado para" out/log.txt && break; sleep 1; done; sleep 20; f 3_nova; sleep 60; f 4_nova_carregada
adb shell am force-stop $P; pkill -f "http.server 8099"; sleep 2; adb shell am start -W -n $P/.MainActivity; sleep 60; f 5_reaberta_sem_servidor
toca "Convidado"; sleep 45; f 6_convidado
adb root; sleep 4; adb shell "ls -la /data/data/$P/files/atual /data/data/$P/files/atual/arquivos; cat /data/data/$P/files/atual/estado" > out/dados.txt 2>&1
adb shell run-as $P ls files/atual 2>&1 | head; grep -i "CCAtual\|FATAL\|chromium.*rror" out/log.txt | head -60 > out/resumo.txt; cat out/resumo.txt
true
