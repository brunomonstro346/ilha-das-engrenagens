package com.brunomonstro346.cyberchase;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.Signature;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.zip.GZIPInputStream;

// Atualização do jogo dentro do app: baixa só os arquivos que mudaram, confere a assinatura e o
// conteúdo de cada um e só troca de versão quando tudo está completo. Sem nada do Android aqui (dá para testar no PC).
public class Atual {
  static final int MAX_FALHAS = 4;                 // aberturas seguidas sem o jogo carregar = volta para a versão do APK
  static final long ESPERA_RUIM = 24L * 3600 * 1000;

  // lista de uma versão: número, versão do app Android exigida, novidades e arquivos
  static class Lista {
    int ver, nativo;
    String apk = "";
    final List<String[]> notas = new ArrayList<>();        // {versão, texto}
    final Map<String, Arq> arqs = new LinkedHashMap<>();   // caminho -> arquivo
    byte[] cru;
  }
  static class Arq { String sha; long tam, gz; }
  interface Aviso { void anda(long feito, long total); }

  private final File dir, obj;
  private final PublicKey chave;
  private final String urlLista, urlArqs;
  private final int nativo;
  private final Lista base;
  private volatile Lista ativa, nova;
  private final Properties est = new Properties();

  Atual(File dir, byte[] listaBase, PublicKey chave, String urlLista, String urlArqs, int nativo) throws IOException {
    this.dir = dir; this.obj = new File(dir, "arquivos"); this.chave = chave;
    this.urlLista = urlLista; this.urlArqs = urlArqs; this.nativo = nativo;
    obj.mkdirs();
    base = ler(listaBase);
    try (InputStream i = new FileInputStream(new File(dir, "estado"))) { est.load(i); } catch (Exception e) { /* primeira vez */ }
    ativa = base;
    File f = new File(dir, "ativa.txt");
    if (!f.exists()) return;
    try {
      Lista a = verificada(tudo(new FileInputStream(f)));
      if (a.ver <= base.ver || a.nativo > nativo || !completa(a)) throw new IOException("não serve mais");
      int falhas = num("falhas");
      if (falhas >= MAX_FALHAS) { // não abriu várias vezes seguidas: volta para a versão que veio no APK
        est.setProperty("ruim", "" + a.ver); est.setProperty("ruimT", "" + System.currentTimeMillis());
        throw new IOException("versão com problema");
      }
      est.setProperty("falhas", "" + (falhas + 1)); salva();
      ativa = a;
    } catch (Exception e) {
      f.delete(); est.setProperty("falhas", "0"); salva(); limpa(null);
    }
  }

  int versao() { return ativa.ver; }
  Lista novaLista() { return nova; }
  boolean pedeApk() { return nova != null && nova.nativo > nativo; }

  // o jogo carregou até o lobby: esta versão está boa
  synchronized void confirma() { if (num("falhas") != 0) { est.setProperty("falhas", "0"); salva(); } }

  // arquivo baixado para este caminho; null = usar o que está dentro do APK
  File arquivo(String caminho) {
    Lista a = ativa;
    if (a == base) return null;
    Arq q = a.arqs.get(caminho), b = base.arqs.get(caminho);
    if (q == null || (b != null && b.sha.equals(q.sha))) return null;
    return new File(obj, q.sha);
  }

  // procura versão nova; true = tem atualização
  synchronized boolean confere() throws Exception {
    Lista l = verificada(baixaBytes(urlLista, 2 << 20));
    boolean ruim = l.ver == num("ruim") && System.currentTimeMillis() - longo("ruimT") < ESPERA_RUIM;
    nova = l.ver > ativa.ver && !ruim ? l : null;
    return nova != null;
  }

  long faltaBaixar() { Lista l = nova; long t = 0; if (l != null) for (Arq a : faltando(l).values()) t += a.gz; return t; }

  // baixa o que falta e troca de versão. Se cair no meio, os arquivos prontos ficam e a próxima tentativa continua dali
  synchronized void baixa(Aviso av) throws Exception {
    Lista l = nova;
    if (l == null) throw new IOException("sem versão nova");
    if (l.nativo > nativo) throw new IOException("precisa do APK novo");
    Map<String, Arq> falta = faltando(l);
    long total = 0, feito = 0;
    for (Arq a : falta.values()) total += a.gz;
    if (dir.getUsableSpace() < somaTam(falta) + (20L << 20)) throw new IOException("sem espaço");
    av.anda(0, total);
    for (Arq a : falta.values()) {
      File parte = new File(obj, a.sha + ".parte");
      Exception erro = null;
      for (int n = 0; n < 3; n++) {
        try { umArquivo(a, parte, feito, total, av); erro = null; break; }
        catch (Exception e) { erro = e; parte.delete(); Thread.sleep(600L * (n + 1)); }
      }
      if (erro != null) throw erro;
      if (!parte.renameTo(new File(obj, a.sha))) throw new IOException("não gravou");
      feito += a.gz; av.anda(feito, total);
    }
    if (!completa(l)) throw new IOException("faltou arquivo");
    File t = new File(dir, "ativa.novo");
    try (FileOutputStream o = new FileOutputStream(t)) { o.write(l.cru); o.getFD().sync(); }
    if (!t.renameTo(new File(dir, "ativa.txt"))) throw new IOException("não trocou");
    est.setProperty("falhas", "1"); est.remove("ruim"); salva();
    ativa = l; nova = null; limpa(l);
  }

  private void umArquivo(Arq a, File parte, long feito, long total, Aviso av) throws Exception {
    HttpURLConnection c = abre(urlArqs + a.sha + ".gz");
    try {
      MessageDigest md = MessageDigest.getInstance("SHA-256");
      Conta conta = new Conta(new BufferedInputStream(c.getInputStream(), 65536));
      long n = 0, ult = 0;
      try (InputStream in = new GZIPInputStream(conta, 65536); FileOutputStream o = new FileOutputStream(parte)) {
        byte[] b = new byte[65536]; int k;
        while ((k = in.read(b)) > 0) {
          n += k; if (n > a.tam) throw new IOException("tamanho errado");
          md.update(b, 0, k); o.write(b, 0, k);
          if (conta.n - ult > 60000) { ult = conta.n; av.anda(feito + Math.min(conta.n, a.gz), total); }
        }
        o.getFD().sync();
      }
      if (n != a.tam || !hex(md.digest()).equals(a.sha)) throw new IOException("arquivo diferente do oficial");
    } finally { c.disconnect(); }
  }

  private Map<String, Arq> faltando(Lista l) {
    Map<String, Arq> r = new LinkedHashMap<>();
    for (Map.Entry<String, Arq> e : l.arqs.entrySet()) {
      Arq q = e.getValue(), b = base.arqs.get(e.getKey());
      if (b != null && b.sha.equals(q.sha)) continue;
      File f = new File(obj, q.sha);
      if (!f.exists() || f.length() != q.tam) r.put(q.sha, q);
    }
    return r;
  }
  private boolean completa(Lista l) { return faltando(l).isEmpty(); }
  private static long somaTam(Map<String, Arq> m) { long t = 0; for (Arq a : m.values()) t += a.tam; return t; }

  // apaga o que não é mais usado
  private void limpa(Lista l) {
    Set<String> usa = new HashSet<>();
    if (l != null) for (Arq a : l.arqs.values()) usa.add(a.sha);
    File[] fs = obj.listFiles();
    if (fs != null) for (File f : fs) if (!usa.contains(f.getName())) f.delete();
  }

  // primeira linha = assinatura do resto; só vale com a mesma chave que assinou este APK
  private Lista verificada(byte[] b) throws Exception {
    int i = 0; while (i < b.length && b[i] != '\n') i++;
    String l = new String(b, 0, i, StandardCharsets.UTF_8).trim();
    if (!l.startsWith("assina ") || i >= b.length) throw new IOException("sem assinatura");
    Signature s = Signature.getInstance("SHA256withRSA");
    s.initVerify(chave); s.update(b, i + 1, b.length - i - 1);
    if (!s.verify(deHex(l.substring(7)))) throw new IOException("assinatura inválida");
    byte[] r = new byte[b.length - i - 1]; System.arraycopy(b, i + 1, r, 0, r.length);
    Lista x = ler(r); x.cru = b; return x;
  }

  static Lista ler(byte[] b) throws IOException {
    Lista l = new Lista();
    for (String s : new String(b, StandardCharsets.UTF_8).split("\n")) {
      String[] p = s.split(" ", 2);
      if (p.length < 2) continue;
      if (p[0].equals("ver")) l.ver = Integer.parseInt(p[1].trim());
      else if (p[0].equals("nativo")) l.nativo = Integer.parseInt(p[1].trim());
      else if (p[0].equals("apk")) l.apk = p[1].trim();
      else if (p[0].equals("nota")) l.notas.add(p[1].split(" ", 2));
      else if (p[0].equals("f")) {
        String[] q = p[1].split(" ", 4); Arq a = new Arq();
        a.sha = q[0]; a.tam = Long.parseLong(q[1]); a.gz = Long.parseLong(q[2]);
        if (!a.sha.matches("[0-9a-f]{64}") || q[3].contains("..")) throw new IOException("lista errada");
        l.arqs.put(q[3], a);
      }
    }
    if (l.ver <= 0 || l.arqs.isEmpty()) throw new IOException("lista vazia");
    return l;
  }

  private static HttpURLConnection abre(String u) throws IOException {
    HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
    c.setConnectTimeout(12000); c.setReadTimeout(20000); c.setUseCaches(false);
    c.setRequestProperty("Accept-Encoding", "identity"); c.setRequestProperty("Cache-Control", "no-cache");
    int r = c.getResponseCode();
    if (r != 200) { c.disconnect(); throw new IOException("resposta " + r); }
    return c;
  }
  private static byte[] baixaBytes(String u, int max) throws IOException {
    HttpURLConnection c = abre(u);
    try (InputStream i = c.getInputStream()) {
      ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[16384]; int k;
      while ((k = i.read(b)) > 0) { o.write(b, 0, k); if (o.size() > max) throw new IOException("lista grande demais"); }
      return o.toByteArray();
    } finally { c.disconnect(); }
  }
  static byte[] tudo(InputStream i) throws IOException {
    try (InputStream x = i) { ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[16384]; int k; while ((k = x.read(b)) > 0) o.write(b, 0, k); return o.toByteArray(); }
  }
  static class Conta extends java.io.FilterInputStream {
    long n; Conta(InputStream i) { super(i); }
    @Override public int read() throws IOException { int r = super.read(); if (r >= 0) n++; return r; }
    @Override public int read(byte[] b, int o, int l) throws IOException { int r = super.read(b, o, l); if (r > 0) n += r; return r; }
  }
  private int num(String k) { return (int) longo(k); }
  private long longo(String k) { try { return Long.parseLong(est.getProperty(k, "0")); } catch (Exception e) { return 0; } }
  private void salva() { try (OutputStream o = new FileOutputStream(new File(dir, "estado"))) { est.store(o, null); } catch (Exception e) { /* segue */ } }
  static String hex(byte[] b) { StringBuilder s = new StringBuilder(); for (byte x : b) s.append(String.format("%02x", x)); return s.toString(); }
  static byte[] deHex(String s) { byte[] r = new byte[s.length() / 2]; for (int i = 0; i < r.length; i++) r[i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16); return r; }
}
