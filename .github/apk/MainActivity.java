package com.brunomonstro346.cyberchase;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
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
    voltaLogin(getIntent());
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
