package it.registroolio.app;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.pm.PackageManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.media.AudioAttributes;
import android.os.VibrationAttributes;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.provider.MediaStore;
import android.util.Base64;
import android.view.WindowInsets;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.speech.RecognizerIntent;
import org.json.JSONObject;
import java.util.ArrayList;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import java.io.OutputStream;

/**
 * Registro Olio: un'unica finestra che mostra l'interfaccia HTML inclusa in assets/index.html.
 * I dati restano sul telefono (localStorage della WebView). Il codice nativo serve solo a:
 *  - salvare i file esportati in Download/RegistroOlio e aprire "Condividi" (window.AndroidBridge.saveFile)
 *  - aprire il selettore file per importare la configurazione dal PC
 *  - gestire il tasto Indietro
 */
public class MainActivity extends Activity {

    private static final int REQ_FILE = 1;
    private static final int REQ_NOTIFICHE = 2;
    private static final int REQ_FOTO = 3;
    private static final int REQ_VOCE = 4;
    private Uri fotoUri;
    private static final String CANALE = "avvisi";
    private WebView web;
    private ValueCallback<Uri[]> fileCb;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF2F3C12);
        // Android 15+: l'app disegna sotto barra di stato e di navigazione; lasciamo lo spazio giusto.
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
                v.setPadding(i.left, i.top, i.right, i.bottom);
            } else {
                v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                        insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            }
            return insets;
        });

        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setTextZoom(100);
        web.setWebViewClient(new WebViewClient() {
            // I collegamenti a siti esterni (es. portale SIAN) si aprono nel browser del telefono, non dentro l'app.
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                String u = req.getUrl().toString();
                if (u.startsWith("https://") || u.startsWith("http://")) { apriEsterno(u); return true; }
                return false;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (fileCb != null) fileCb.onReceiveValue(null);
                fileCb = callback;
                // <input capture>: si apre direttamente la fotocamera; la foto è salvata in Immagini/RegistroOlio
                if (params.isCaptureEnabled()) {
                    try {
                        ContentValues v = new ContentValues();
                        v.put(MediaStore.MediaColumns.DISPLAY_NAME, "RegistroOlio_" + System.currentTimeMillis() + ".jpg");
                        v.put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg");
                        v.put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/RegistroOlio");
                        fotoUri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
                        Intent cam = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
                        cam.putExtra(MediaStore.EXTRA_OUTPUT, fotoUri);
                        cam.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                        startActivityForResult(cam, REQ_FOTO);
                        return true;
                    } catch (Exception e) {
                        // nessuna fotocamera disponibile: si passa alla scelta del file
                    }
                }
                try {
                    Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType("*/*");
                    startActivityForResult(i, REQ_FILE);
                    return true;
                } catch (Exception e) {
                    fileCb = null;
                    return false;
                }
            }
        });
        web.addJavascriptInterface(new Bridge(), "AndroidBridge");

        // Notifiche degli avvisi: canale e permesso (Android 13+ chiede il consenso all'utente)
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.createNotificationChannel(new NotificationChannel(CANALE, "Avvisi e scadenze", NotificationManager.IMPORTANCE_DEFAULT));
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_NOTIFICHE);
        web.loadUrl("file:///android_asset/index.html");

        root.addView(web, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(root);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        // La pagina torna alla schermata precedente; dalla home chiude l'app.
        web.evaluateJavascript("window.androidBack?window.androidBack():AndroidBridge.exitApp()", null);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_FILE && fileCb != null) {
            fileCb.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultCode, data));
            fileCb = null;
        }
        if (requestCode == REQ_FOTO && fileCb != null) {
            if (resultCode == RESULT_OK && fotoUri != null) fileCb.onReceiveValue(new Uri[]{fotoUri});
            else {
                if (fotoUri != null) try { getContentResolver().delete(fotoUri, null, null); } catch (Exception ignored) { }
                fileCb.onReceiveValue(null);
            }
            fileCb = null; fotoUri = null;
        }
        if (requestCode == REQ_VOCE) {
            String testo = null;
            if (resultCode == RESULT_OK && data != null) {
                ArrayList<String> r = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                if (r != null && !r.isEmpty()) testo = r.get(0);
            }
            web.evaluateJavascript("window.onVoce && window.onVoce(" + (testo == null ? "null" : JSONObject.quote(testo)) + ")", null);
        }
    }

    private void apriEsterno(String url) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); } catch (Exception ignored) { }
    }

    /** Funzioni chiamabili dalla pagina come window.AndroidBridge.* */
    public class Bridge {

        /** Apre un indirizzo https nel browser del telefono (es. il portale SIAN). */
        @JavascriptInterface
        public void openUrl(String url) {
            if (url != null && url.startsWith("https://")) runOnUiThread(() -> apriEsterno(url));
        }

        /** Condivide un testo con l'app scelta dall'utente (WhatsApp, SMS, email...). */
        @JavascriptInterface
        public void condividi(String testo) {
            runOnUiThread(() -> {
                try {
                    Intent i = new Intent(Intent.ACTION_SEND);
                    i.setType("text/plain");
                    i.putExtra(Intent.EXTRA_TEXT, testo);
                    startActivity(Intent.createChooser(i, "Invia con"));
                } catch (Exception ignored) { }
            });
        }

        /** Mostra una notifica di sistema (avvisi e scadenze). Toccandola si apre l'app. Ritorna "ok" o il motivo. */
        @JavascriptInterface
        public String notifica(String id, String titolo, String testo) {
            try {
                if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) return "permesso negato";
                Intent apri = new Intent(MainActivity.this, MainActivity.class);
                apri.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                PendingIntent pi = PendingIntent.getActivity(MainActivity.this, 0, apri, PendingIntent.FLAG_IMMUTABLE);
                Notification n = new Notification.Builder(MainActivity.this, CANALE)
                        .setSmallIcon(android.R.drawable.ic_popup_reminder)
                        .setContentTitle(titolo)
                        .setContentText(testo)
                        .setStyle(new Notification.BigTextStyle().bigText(testo))
                        .setContentIntent(pi)
                        .setAutoCancel(true)
                        .build();
                NotificationManager nm = getSystemService(NotificationManager.class);
                if (nm == null) return "servizio non disponibile";
                nm.notify(id.hashCode(), n);
                return "ok";
            } catch (Exception e) {
                return e.toString();
            }
        }

        /** Avvia il riconoscimento vocale in italiano; il testo arriva a window.onVoce(testo). Ritorna "ok" o il motivo. */
        @JavascriptInterface
        public String ascolta(String suggerimento) {
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "it-IT");
            i.putExtra(RecognizerIntent.EXTRA_PROMPT, suggerimento == null ? "Dimmi il movimento" : suggerimento);
            if (i.resolveActivity(getPackageManager()) == null) return "riconoscimento vocale non disponibile su questo telefono";
            runOnUiThread(() -> startActivityForResult(i, REQ_VOCE));
            return "ok";
        }

        /** Copia un testo negli appunti del telefono. Ritorna "ok" o l'errore. */
        @JavascriptInterface
        public String copy(String text) {
            try {
                ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("Registro Olio", text));
                return "ok";
            } catch (Exception e) {
                return e.toString();
            }
        }

        /** Vibrazione di errore: due colpi brevi. Ritorna "ok" o il motivo. */
        @JavascriptInterface
        public String vibra() {
            try {
                Vibrator v;
                if (Build.VERSION.SDK_INT >= 31) {
                    VibratorManager vm = (VibratorManager) getSystemService(VIBRATOR_MANAGER_SERVICE);
                    v = vm == null ? null : vm.getDefaultVibrator();
                } else {
                    v = (Vibrator) getSystemService(VIBRATOR_SERVICE);
                }
                if (v == null || !v.hasVibrator()) return "questo telefono non ha il vibratore";
                VibrationEffect ef = VibrationEffect.createWaveform(new long[]{0, 90, 70, 90}, -1);
                // come una notifica: Android la lascia passare anche quando la vibrazione "multimediale" è spenta
                if (Build.VERSION.SDK_INT >= 33) v.vibrate(ef, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_NOTIFICATION));
                else v.vibrate(ef, new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build());
                return "ok";
            } catch (Exception e) {
                return e.toString();
            }
        }

        @JavascriptInterface
        public void exitApp() {
            runOnUiThread(MainActivity.this::finish);
        }

        /** Salva il file (contenuto in base64) in Download/RegistroOlio e apre "Condividi". Ritorna "ok" o l'errore. */
        @JavascriptInterface
        public String saveFile(String name, String mime, String base64) {
            try {
                byte[] bytes = Base64.decode(base64, Base64.DEFAULT);
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                cv.put(MediaStore.MediaColumns.MIME_TYPE, mime);
                cv.put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/RegistroOlio");
                ContentResolver cr = getContentResolver();
                Uri uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                if (uri == null) return "impossibile creare il file";
                try (OutputStream os = cr.openOutputStream(uri)) {
                    if (os == null) return "impossibile scrivere il file";
                    os.write(bytes);
                }
                Intent send = new Intent(Intent.ACTION_SEND);
                send.setType(mime);
                send.putExtra(Intent.EXTRA_STREAM, uri);
                send.putExtra(Intent.EXTRA_SUBJECT, name);
                send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                Intent chooser = Intent.createChooser(send, "Invia il file");
                runOnUiThread(() -> startActivity(chooser));
                return "ok";
            } catch (Exception e) {
                return e.toString();
            }
        }
    }
}
