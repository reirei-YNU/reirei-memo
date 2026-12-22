package jp.reirei.memo;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.AtomicFile;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/** 画面は assets/index.html。ここは保存・共有・ファイルの橋渡しをする。 */
public class MainActivity extends Activity {
    private static final int PICK = 1, SAVE = 2;
    private WebView web;
    private ValueCallback<Uri[]> picked;
    private String pendingSave;

    @SuppressLint("SetJavaScriptEnabled")
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        web = new WebView(this);
        web.setBackgroundColor(getColor(R.color.bg));
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setTextZoom(100);
        web.setWebViewClient(new WebViewClient() {
            // 同梱の画面以外は、外のブラウザで開く
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if ("https".equals(u.getScheme())) try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception ignored) {}
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            // 「ファイルから読込」
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (picked != null) picked.onReceiveValue(null);
                picked = cb;
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                try { startActivityForResult(i, PICK); } catch (Exception e) { picked = null; return false; }
                return true;
            }
        });
        web.addJavascriptInterface(new Bridge(), "Native");
        setContentView(web);
        web.loadUrl("file:///android_asset/index.html");
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() {
        web.evaluateJavascript("window.goBack&&goBack()", r -> { if (!"true".equals(r)) moveTaskToBack(true); });
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == PICK) {
            if (picked != null) picked.onReceiveValue(res == RESULT_OK && data != null && data.getData() != null ? new Uri[]{data.getData()} : null);
            picked = null;
        } else if (req == SAVE) {
            boolean ok = false;
            if (res == RESULT_OK && data != null && data.getData() != null && pendingSave != null) {
                try (OutputStream o = getContentResolver().openOutputStream(data.getData(), "wt")) {
                    o.write(pendingSave.getBytes(StandardCharsets.UTF_8));
                    ok = true;
                } catch (Exception ignored) {}
            }
            pendingSave = null;
            web.evaluateJavascript("window.onSaved&&onSaved(" + ok + ")", null);
        }
    }

    @Override protected void onDestroy() { web.destroy(); super.onDestroy(); }

    private AtomicFile file() { return new AtomicFile(new File(getFilesDir(), "memos.json")); }

    private final class Bridge {
        @JavascriptInterface public String load() {
            try { return new String(file().readFully(), StandardCharsets.UTF_8); } catch (IOException e) { return "{}"; }
        }

        @JavascriptInterface public synchronized boolean store(String s) {
            AtomicFile f = file();
            FileOutputStream o = null;
            try {
                o = f.startWrite();
                o.write(s.getBytes(StandardCharsets.UTF_8));
                f.finishWrite(o);
                return true;
            } catch (IOException e) {
                if (o != null) f.failWrite(o);
                return false;
            }
        }

        @JavascriptInterface public void copy(String s) {
            runOnUiThread(() -> getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("reirei memo", s)));
        }

        /** 共有画面を開く（Claude アプリなどに送る）。 */
        @JavascriptInterface public void share(String s) {
            runOnUiThread(() -> {
                Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, s).putExtra(Intent.EXTRA_SUBJECT, "reirei memo のバックアップ");
                try { startActivity(Intent.createChooser(i, "送り先を選ぶ")); } catch (Exception ignored) {}
            });
        }

        /** 保存先を選んでファイルに書き出す。 */
        @JavascriptInterface public void saveFile(String name, String s) {
            runOnUiThread(() -> {
                pendingSave = s;
                Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json").putExtra(Intent.EXTRA_TITLE, name);
                try { startActivityForResult(i, SAVE); } catch (Exception e) { pendingSave = null; web.evaluateJavascript("window.onSaved&&onSaved(false)", null); }
            });
        }
    }
}
