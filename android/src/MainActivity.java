package top.alphaazure.tutor;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.webkit.*;
import android.widget.Button;
import static android.Manifest.permission.RECORD_AUDIO;

public final class MainActivity extends Activity {
    private WebView web;
    private PermissionRequest pending;
    private ValueCallback<Uri[]> file;
    private boolean talking;

    private static boolean trusted(Uri u) {
        return u != null && "https".equals(u.getScheme()) && "alphaazure.top".equals(u.getHost())
            && (u.getPort() == -1 || u.getPort() == 443);
    }
    private void fullscreen() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
    }
    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) fullscreen();
    }
    private void voice(boolean on) {
        if (on == talking) return;
        Intent s = new Intent(this, VoiceService.class);
        if (on) {
            if (checkSelfPermission(RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return;
            try { startForegroundService(s); } catch (RuntimeException e) { return; }
        } else stopService(s);
        talking = on;
    }
    private void failed() {
        voice(false);
        Button retry = new Button(this);
        retry.setBackgroundColor(Color.WHITE);
        retry.setText("暂时无法连接白板，点此重试");
        retry.setOnClickListener(v -> { setContentView(web); web.loadUrl(Room.URL); });
        setContentView(retry);
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        fullscreen();
        web = new WebView(this);
        setContentView(web);
        // Keep handwriting in the canvas. Leave ordinary touch and pinch scrolling buffered.
        if (android.os.Build.VERSION.SDK_INT >= 33) web.setAutoHandwritingEnabled(false);
        web.setOnTouchListener((view, event) -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
                int tool = event.getToolType(event.getActionIndex());
                if (tool == MotionEvent.TOOL_TYPE_STYLUS || tool == MotionEvent.TOOL_TYPE_ERASER)
                    view.requestUnbufferedDispatch(event);
            }
            return false;
        });
        WebSettings settings = web.getSettings();
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView w, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (!trusted(u)) return true;
                if ("/tutor/voice-on".equals(u.getPath()) || "/tutor/voice-off".equals(u.getPath())) {
                    if (r.isForMainFrame() && w.getUrl() != null && w.getUrl().equals(Room.URL))
                        voice(u.getPath().endsWith("-on"));
                    return true;
                }
                return !Room.URL.equals(u.toString());
            }
            @Override public void onPageStarted(WebView w, String url, android.graphics.Bitmap icon) {
                voice(false);
            }
            @Override public void onReceivedError(WebView w, WebResourceRequest r, WebResourceError e) {
                if (r.isForMainFrame()) failed();
            }
            @Override public void onReceivedHttpError(WebView w, WebResourceRequest r, WebResourceResponse e) {
                if (r.isForMainFrame()) failed();
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onPermissionRequest(PermissionRequest p) {
                if (!trusted(p.getOrigin()) || !Room.URL.equals(web.getUrl()) || pending != null ||
                    !java.util.Arrays.asList(p.getResources()).contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)) {
                    p.deny(); return;
                }
                if (checkSelfPermission(RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
                    p.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
                else {
                    pending = p;
                    requestPermissions(new String[]{RECORD_AUDIO}, 1);
                }
            }
            @Override public void onPermissionRequestCanceled(PermissionRequest p) {
                if (pending == p) pending = null;
            }
            @Override public boolean onShowFileChooser(WebView w, ValueCallback<Uri[]> cb, FileChooserParams params) {
                if (!Room.URL.equals(w.getUrl())) return false;
                if (file != null) file.onReceiveValue(null);
                file = cb;
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/*","application/pdf"})
                    .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                try { startActivityForResult(i, 2); }
                catch (RuntimeException e) { file.onReceiveValue(null); file = null; }
                return true;
            }
        });
        settings.setUserAgentString(settings.getUserAgentString() + " TutorBoard/1");
        web.loadUrl(Room.URL);
    }
    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        if (pending == null) return;
        if (request == 1 && results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED && Room.URL.equals(web.getUrl()))
            pending.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
        else pending.deny();
        pending = null;
    }
    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code != 2 || file == null) return;
        java.util.ArrayList<Uri> files = new java.util.ArrayList<>();
        if (result == RESULT_OK && data != null) {
            if (data.getClipData() != null) {
                for (int i=0; i<data.getClipData().getItemCount(); i++) files.add(data.getClipData().getItemAt(i).getUri());
            } else if (data.getData() != null) files.add(data.getData());
        }
        files.removeIf(u -> u == null || !"content".equals(u.getScheme()));
        file.onReceiveValue(files.isEmpty() ? null : files.toArray(new Uri[0]));
        file = null;
    }
    @Override public void onBackPressed() {
        web.evaluateJavascript("(function(){const d=document.querySelector('dialog[open]');if(d){d.close();return true}return false})()",
            closed -> { if (!"true".equals(closed)) moveTaskToBack(true); });
    }
    @Override protected void onDestroy() {
        voice(false);
        web.destroy();
        super.onDestroy();
    }
}
