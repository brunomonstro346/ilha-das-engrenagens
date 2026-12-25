package com.brunomonstro346.cyberchase;

import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.Display;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.view.WindowManager;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import com.getcapacitor.Bridge;
import com.getcapacitor.BridgeActivity;
import com.getcapacitor.BridgeWebViewClient;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.PublicKey;
import java.security.cert.CertificateFactory;
import java.util.HashMap;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

// Tela cheia de verdade (sem barra de status e sem botões do Android) e tela sempre acesa durante o jogo.
public class MainActivity extends BridgeActivity {
  // Número da parte Android do app. SUBA +1 quando mudar algo aqui, no prepare.py ou nas permissões de que o jogo
  // precise: aí quem tem o app antigo é avisado para instalar o APK novo. Mudança só no jogo não mexe neste número.
  static final int NATIVO = 1;
  static final String REPO = "https://github.com/brunomonstro346/ilha-das-engrenagens/releases/";
  static final String URL_LISTA = REPO + "latest/download/atual.txt";
  static final String URL_ARQS = REPO + "download/app-arquivos/";
  private static Atual atual; // um só por abertura do app (o Android pode recriar a tela ao girar)
  private volatile boolean ocupado;

  @Override
  public void onCreate(Bundle savedInstanceState) {
    try {
      if (atual == null) atual = new Atual(new File(getFilesDir(), "atual"), Atual.tudo(getAssets().open("public/atual.txt")), minhaChave(), URL_LISTA, URL_ARQS, NATIVO);
      Log.i("CCAtual", "abrindo versão " + atual.versao());
    } catch (Exception e) {
      Log.w("CCAtual", "sem atualização automática", e);
    }
    super.onCreate(savedInstanceState);
    if (getBridge() != null && atual != null) {
      getBridge().setWebViewClient(new Cliente(getBridge()));
      getBridge().getWebView().addJavascriptInterface(new Ponte(), "CCAtual");
    }
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    hideBars();
    if (getBridge() != null) getBridge().getWebView().addJavascriptInterface(new Tela(), "CCTela");
    voltaLogin(getIntent());
  }

  // chave pública que assinou este APK: só ela vale para as atualizações
  @SuppressWarnings("deprecation")
  private PublicKey minhaChave() throws Exception {
    PackageManager pm = getPackageManager();
    byte[] c;
    if (Build.VERSION.SDK_INT >= 28) {
      PackageInfo i = pm.getPackageInfo(getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
      c = i.signingInfo.getApkContentsSigners()[0].toByteArray();
    } else {
      c = pm.getPackageInfo(getPackageName(), PackageManager.GET_SIGNATURES).signatures[0].toByteArray();
    }
    return CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(c)).getPublicKey();
  }

  // entrega ao jogo os arquivos da versão baixada; o que não mudou continua vindo de dentro do APK
  private class Cliente extends BridgeWebViewClient {
    Cliente(Bridge b) { super(b); }

    @Override
    public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest q) {
      try {
        Uri u = q.getUrl();
        if ("https".equals(u.getScheme()) && "localhost".equals(u.getHost())) {
          String c = u.getPath() == null ? "" : u.getPath().replaceFirst("^/+", "");
          if (c.isEmpty()) c = "index.html";
          File f = atual.arquivo(c);
          if (f != null) return resposta(c, f, q.getRequestHeaders());
        }
      } catch (Exception e) {
        Log.w("CCAtual", "arquivo", e);
      }
      return super.shouldInterceptRequest(v, q);
    }
  }

  private static WebResourceResponse resposta(String c, File f, Map<String, String> pedido) throws IOException {
    Map<String, String> h = new HashMap<>();
    h.put("Cache-Control", "no-cache");
    if (c.equals("index.html")) {
      // em WebView antigo o Capacitor só se anuncia nas páginas do APK; o jogo usa isso para saber que está no app
      String s = new String(Atual.tudo(new FileInputStream(f)), StandardCharsets.UTF_8);
      int i = s.indexOf("<head>");
      if (i >= 0) s = s.substring(0, i + 6) + "<script>window.Capacitor=window.Capacitor||{}</script>" + s.substring(i + 6);
      return new WebResourceResponse("text/html", "utf-8", 200, "OK", h, new ByteArrayInputStream(s.getBytes(StandardCharsets.UTF_8)));
    }
    long n = f.length(), a = 0, b = n - 1;
    String faixa = null;
    if (pedido != null) for (Map.Entry<String, String> e : pedido.entrySet()) if ("range".equalsIgnoreCase(e.getKey())) faixa = e.getValue();
    FileInputStream in = new FileInputStream(f);
    h.put("Accept-Ranges", "bytes");
    if (faixa != null && faixa.startsWith("bytes=") && !faixa.contains(",")) {
      String[] p = faixa.substring(6).split("-", 2);
      if (p[0].isEmpty()) a = Math.max(0, n - Long.parseLong(p[1].trim()));
      else {
        a = Long.parseLong(p[0].trim());
        if (p.length > 1 && !p[1].trim().isEmpty()) b = Math.min(b, Long.parseLong(p[1].trim()));
      }
      if (a <= b) {
        in.getChannel().position(a);
        h.put("Content-Range", "bytes " + a + "-" + b + "/" + n);
        h.put("Content-Length", "" + (b - a + 1));
        return new WebResourceResponse(tipo(c), null, 206, "Partial Content", h, new Ate(in, b - a + 1));
      }
      in.getChannel().position(0);
    }
    h.put("Content-Length", "" + n);
    return new WebResourceResponse(tipo(c), texto(c) ? "utf-8" : null, 200, "OK", h, in);
  }

  // lê só até o fim da faixa pedida (vídeo e música)
  private static class Ate extends FilterInputStream {
    long r;
    Ate(InputStream i, long n) { super(i); r = n; }
    @Override public int read() throws IOException { if (r <= 0) return -1; int x = super.read(); if (x >= 0) r--; return x; }
    @Override public int read(byte[] b, int o, int l) throws IOException { if (r <= 0) return -1; int x = super.read(b, o, (int) Math.min(l, r)); if (x > 0) r -= x; return x; }
    @Override public int available() throws IOException { return (int) Math.min(r, super.available()); }
  }

  private static boolean texto(String c) { return c.endsWith(".js") || c.endsWith(".json") || c.endsWith(".css") || c.endsWith(".svg") || c.endsWith(".txt"); }

  private static String tipo(String c) {
    String[][] t = {{".js", "text/javascript"}, {".json", "application/json"}, {".css", "text/css"}, {".svg", "image/svg+xml"}, {".jpg", "image/jpeg"}, {".png", "image/png"}, {".webp", "image/webp"},
      {".mp3", "audio/mpeg"}, {".mp4", "video/mp4"}, {".glb", "model/gltf-binary"}, {".txt", "text/plain"}, {".woff2", "font/woff2"}, {".wasm", "application/wasm"}};
    for (String[] x : t) if (c.endsWith(x[0])) return x[1];
    return "application/octet-stream";
  }

  // conversa com a tela de atualização do jogo (window.__ccAtual recebe os avisos)
  public class Ponte {
    @JavascriptInterface
    public int versao() { return atual.versao(); }

    @JavascriptInterface
    public void pronto() { atual.confirma(); }

    @JavascriptInterface
    public void conferir() {
      fundo(() -> {
        JSONObject o = new JSONObject();
        if (!atual.confere()) { avisa(o.put("t", "ok")); return; }
        Atual.Lista l = atual.novaLista();
        JSONArray n = new JSONArray();
        for (String[] x : l.notas) if (x.length > 1 && Integer.parseInt(x[0]) > atual.versao()) n.put(x[1]);
        avisa(o.put("t", "nova").put("de", atual.versao()).put("ver", l.ver).put("notas", n).put("apk", atual.pedeApk()).put("bytes", atual.faltaBaixar()));
      });
    }

    @JavascriptInterface
    public void baixar() {
      fundo(() -> {
        final long[] ult = {0};
        atual.baixa((f, t) -> {
          long agora = System.currentTimeMillis();
          if (f < t && agora - ult[0] < 120) return;
          ult[0] = agora;
          try { avisa(new JSONObject().put("t", "anda").put("f", f).put("n", t)); } catch (Exception e) { /* só o desenho da barra */ }
        });
        Log.i("CCAtual", "atualizado para " + atual.versao());
        avisa(new JSONObject().put("t", "fim").put("ver", atual.versao()));
      });
    }

    @JavascriptInterface
    public void aplicar() {
      runOnUiThread(() -> {
        getBridge().getWebView().clearCache(true);
        getBridge().reload();
      });
    }

    // só abre o APK oficial, no navegador do celular
    @JavascriptInterface
    public void abrirApk() {
      Atual.Lista l = atual.novaLista();
      final String u = l != null && l.apk.startsWith(REPO) ? l.apk : REPO + "latest";
      runOnUiThread(() -> {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(u))); } catch (Exception e) { Log.w("CCAtual", "navegador", e); }
      });
    }
  }

  private interface Tarefa { void faz() throws Exception; }

  private void fundo(final Tarefa t) {
    synchronized (this) { if (ocupado) return; ocupado = true; }
    new Thread(() -> {
      String erro = null;
      try { t.faz(); } catch (Exception e) { Log.w("CCAtual", "atualização", e); erro = String.valueOf(e.getMessage()); }
      ocupado = false;
      if (erro != null) try { avisa(new JSONObject().put("t", "erro").put("m", erro)); } catch (Exception e) { /* nada */ }
    }).start();
  }

  private void avisa(final JSONObject o) {
    runOnUiThread(() -> { if (getBridge() != null) getBridge().getWebView().evaluateJavascript("window.__ccAtual&&window.__ccAtual(" + o + ")", null); });
  }

  // taxa da tela que combina com o limite de FPS do jogo (o jogo chama CCTela.fps(limite) e recebe os Hz escolhidos)
  public class Tela {
    @JavascriptInterface
    public int fps(int limite) {
      try {
        Display d = getWindowManager().getDefaultDisplay();
        Display.Mode atual = d.getMode(), melhor = null;
        for (Display.Mode m : d.getSupportedModes()) {
          if (m.getPhysicalWidth() != atual.getPhysicalWidth() || m.getPhysicalHeight() != atual.getPhysicalHeight()) continue;
          float hz = m.getRefreshRate();
          if (limite > 0) {
            float vezes = hz / limite;
            int n = Math.round(vezes);
            if (n < 1 || Math.abs(vezes - n) > 0.03f * n) continue;
          }
          if (melhor == null || hz > melhor.getRefreshRate()) melhor = m;
        }
        if (limite > 0 && melhor == null) return 0;
        final int id = limite > 0 ? melhor.getModeId() : 0;
        runOnUiThread(() -> {
          WindowManager.LayoutParams p = getWindow().getAttributes();
          p.preferredDisplayModeId = id;
          getWindow().setAttributes(p);
        });
        return limite > 0 ? Math.round(melhor.getRefreshRate()) : 0;
      } catch (Exception e) {
        return 0;
      }
    }
  }

  // volta do login com Google: entrega o endereço para o jogo (tenta de novo até o jogo ter carregado)
  @Override
  protected void onNewIntent(Intent intent) {
    super.onNewIntent(intent);
    setIntent(intent);
    voltaLogin(intent);
  }

  private void voltaLogin(Intent intent) {
    Uri u = intent == null ? null : intent.getData();
    if (u == null || !"com.brunomonstro346.cyberchase".equals(u.getScheme())) return;
    intent.setData(null);
    entrega("window.__ccVolta?window.__ccVolta(" + JSONObject.quote(u.toString()) + "):false", 60);
  }

  private void entrega(final String js, final int vezes) {
    if (vezes <= 0 || getBridge() == null) return;
    final WebView w = getBridge().getWebView();
    w.postDelayed(() -> w.evaluateJavascript(js, r -> { if (!"true".equals(r)) entrega(js, vezes - 1); }), 500);
  }

  @Override
  public void onResume() {
    super.onResume();
    hideBars();
  }

  @Override
  public void onWindowFocusChanged(boolean hasFocus) {
    super.onWindowFocusChanged(hasFocus);
    if (hasFocus) hideBars();
  }

  private void hideBars() {
    WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
    WindowInsetsControllerCompat c = new WindowInsetsControllerCompat(getWindow(), getWindow().getDecorView());
    c.hide(WindowInsetsCompat.Type.systemBars());
    c.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
  }
}
