package com.brunomonstro346.cyberchase;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Display;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.view.WindowManager;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import com.getcapacitor.BridgeActivity;
import org.json.JSONObject;

// Tela cheia de verdade (sem barra de status e sem botões do Android) e tela sempre acesa durante o jogo.
public class MainActivity extends BridgeActivity {
  @Override
  public void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    hideBars();
    if (getBridge() != null) getBridge().getWebView().addJavascriptInterface(new Tela(), "CCTela");
    voltaLogin(getIntent());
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
