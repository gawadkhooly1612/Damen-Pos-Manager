package com.damenpos.manager;

import android.app.Activity;
import android.os.Bundle;
import android.print.PrintAttributes;
import android.print.PrintManager;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.content.Intent;
import android.net.Uri;
import android.util.Base64;
import android.widget.Toast;
import android.webkit.WebResourceRequest;

import java.io.OutputStream;

public class MainActivity extends Activity {
    private WebView webView;
    private ValueCallback<Uri[]> fileCallback;
    private static final int FILE_CHOOSER_REQUEST = 1001;
    private static final int SAVE_FILE_REQUEST = 1002;
    private byte[] pendingSaveBytes;
    private String pendingMimeType = "application/octet-stream";

    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        webView = new WebView(this);
        setContentView(webView);
        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setLoadsImagesAutomatically(true);
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        webView.addJavascriptInterface(new NativeBridge(), "AndroidApp");
        webView.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri u = request.getUrl();
                if ("file".equals(u.getScheme()) || "about".equals(u.getScheme())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); }
                catch (Exception e) { Toast.makeText(MainActivity.this, "تعذر فتح الرابط", Toast.LENGTH_SHORT).show(); }
                return true;
            }
            @Override public void onPageFinished(WebView view, String url) {
                // Keep print/PDF behavior unchanged and route browser-generated downloads
                // through Android's native "Save to" document picker.
                view.evaluateJavascript(
                    "(function(){" +
                    "window.print=function(){if(window.AndroidApp){AndroidApp.printPage();}};" +
                    "var st=document.getElementById('android-report-toolbar-fix');if(!st){st=document.createElement('style');st.id='android-report-toolbar-fix';st.textContent='.fsv>.tb{gap:8px;flex-wrap:wrap}.fsv>.tb>button{min-height:42px;min-width:104px;padding:9px 13px;display:inline-flex;align-items:center;justify-content:center;text-align:center;white-space:normal;line-height:1.35;font-size:13px;font-weight:700;flex:0 1 132px}.fsv>.tb>h2{min-width:0;flex:1 1 180px}@media(max-width:520px){.fsv>.tb{padding:10px 12px;gap:7px}.fsv>.tb>button{flex:1 1 calc(50% - 7px);min-width:0;max-width:none;min-height:44px;padding:8px 6px;font-size:12px}.fsv>.tb>h2{flex:1 1 100%;font-size:17px}}';document.head.appendChild(st);}" +
                    "if(window.__damenSavePickerInstalled)return;window.__damenSavePickerInstalled=true;" +
                    "document.addEventListener('click',function(ev){" +
                    "var a=ev.target&&ev.target.closest?ev.target.closest('a[download]'):null;" +
                    "if(!a)return;var href=a.href||'';" +
                    "if(!href.startsWith('blob:')&&!href.startsWith('data:'))return;" +
                    "ev.preventDefault();ev.stopImmediatePropagation();" +
                    "var name=a.getAttribute('download')||'Damen-Export';" +
                    "fetch(href).then(function(r){return r.blob();}).then(function(blob){" +
                    "var reader=new FileReader();reader.onloadend=function(){" +
                    "var data=String(reader.result||'');var comma=data.indexOf(',');" +
                    "if(comma<0){alert('تعذر تجهيز الملف للحفظ');return;}" +
                    "if(window.AndroidApp){window.AndroidApp.saveFile(data.substring(comma+1),name,blob.type||'application/octet-stream');}" +
                    "else{alert('ميزة الحفظ متاحة داخل تطبيق أندرويد فقط');}" +
                    "};reader.readAsDataURL(blob);" +
                    "}).catch(function(){alert('تعذر تجهيز الملف للحفظ، حاول مرة أخرى');});" +
                    "},true);" +
                    "})();", null);
            }
        });
        webView.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = callback;
                Intent intent = params.createIntent();
                try { startActivityForResult(intent, FILE_CHOOSER_REQUEST); }
                catch (Exception e) { fileCallback = null; callback.onReceiveValue(null); return false; }
                return true;
            }
        });
        webView.loadUrl("file:///android_asset/index.html");
    }

    private class NativeBridge {
        @JavascriptInterface public void printPage() {
            runOnUiThread(() -> {
                try {
                    PrintManager pm = (PrintManager) getSystemService(PRINT_SERVICE);
                    pm.print("Damen POS Manager Pro", webView.createPrintDocumentAdapter("Damen POS Manager Pro"), new PrintAttributes.Builder().build());
                } catch (Exception e) {
                    Toast.makeText(MainActivity.this, "تعذر فتح إعدادات PDF والطباعة", Toast.LENGTH_LONG).show();
                }
            });
        }

        @JavascriptInterface public void saveFile(String base64Data, String fileName, String mimeType) {
            runOnUiThread(() -> {
                try {
                    pendingSaveBytes = Base64.decode(base64Data, Base64.DEFAULT);
                    pendingMimeType = (mimeType == null || mimeType.trim().isEmpty())
                        ? "application/octet-stream" : mimeType;
                    String safeName = (fileName == null || fileName.trim().isEmpty())
                        ? "Damen-Export" : fileName.replaceAll("[\\\\/:*?\\\"<>|]", "_");
                    Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType(pendingMimeType);
                    intent.putExtra(Intent.EXTRA_TITLE, safeName);
                    startActivityForResult(intent, SAVE_FILE_REQUEST);
                } catch (Exception e) {
                    pendingSaveBytes = null;
                    Toast.makeText(MainActivity.this, "تعذر فتح نافذة اختيار مكان الحفظ", Toast.LENGTH_LONG).show();
                }
            });
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == FILE_CHOOSER_REQUEST && fileCallback != null) {
            Uri[] result = WebChromeClient.FileChooserParams.parseResult(resultCode, data);
            fileCallback.onReceiveValue(result);
            fileCallback = null;
            return;
        }
        if (requestCode == SAVE_FILE_REQUEST) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null && pendingSaveBytes != null) {
                try (OutputStream out = getContentResolver().openOutputStream(data.getData())) {
                    if (out == null) throw new IllegalStateException("Unable to open destination");
                    out.write(pendingSaveBytes);
                    out.flush();
                    Toast.makeText(this, "تم حفظ الملف بنجاح", Toast.LENGTH_SHORT).show();
                } catch (Exception e) {
                    Toast.makeText(this, "تعذر حفظ الملف في المكان المحدد", Toast.LENGTH_LONG).show();
                }
            }
            pendingSaveBytes = null;
        }
    }

    @Override public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack();
        else super.onBackPressed();
    }

    @Override protected void onDestroy() {
        if (webView != null) { webView.destroy(); webView = null; }
        pendingSaveBytes = null;
        super.onDestroy();
    }
}