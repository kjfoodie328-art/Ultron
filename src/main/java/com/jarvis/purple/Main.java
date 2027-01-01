package com.jarvis.purple;

import android.app.Activity;
import android.content.*;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.speech.*;
import android.speech.tts.*;
import android.webkit.*;
import org.json.JSONObject;
import java.util.*;

public class Main extends Activity {
  WebView web; SpeechRecognizer rec; TextToSpeech tts;

  public void onCreate(Bundle b) {
    super.onCreate(b);
    web = new WebView(this);
    web.getSettings().setJavaScriptEnabled(true);
    web.getSettings().setDomStorageEnabled(true);
    web.addJavascriptInterface(this, "Phone");
    setContentView(web);
    web.loadUrl("file:///android_asset/index.html");
    tts = new TextToSpeech(this, s -> {});
    tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
      public void onStart(String id) {}
      public void onDone(String id) { js("spoken", ""); }
      public void onError(String id) { js("spoken", ""); }
    });
    requestPermissions(new String[]{"android.permission.RECORD_AUDIO", "android.permission.READ_CONTACTS"}, 1);
  }

  protected void onDestroy() {
    if (rec != null) rec.destroy();
    tts.shutdown();
    super.onDestroy();
  }

  void js(String fn, String arg) {
    runOnUiThread(() -> web.evaluateJavascript(fn + "(" + JSONObject.quote(arg) + ")", null));
  }

  @JavascriptInterface public void listen(String lang) {
    runOnUiThread(() -> {
      if (rec != null) rec.destroy();
      rec = SpeechRecognizer.createSpeechRecognizer(this);
      rec.setRecognitionListener(new RecognitionListener() {
        public void onResults(Bundle r) {
          ArrayList<String> l = r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
          js("heard", l == null || l.isEmpty() ? "" : l.get(0));
        }
        public void onError(int e) { js("heard", ""); }
        public void onReadyForSpeech(Bundle p) {}
        public void onBeginningOfSpeech() {}
        public void onRmsChanged(float v) {}
        public void onBufferReceived(byte[] x) {}
        public void onEndOfSpeech() {}
        public void onPartialResults(Bundle p) {}
        public void onEvent(int t, Bundle p) {}
      });
      rec.startListening(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang));
    });
  }

  @JavascriptInterface public void stop() {
    runOnUiThread(() -> { if (rec != null) rec.cancel(); tts.stop(); });
  }

  @JavascriptInterface public void speak(String text, String lang) {
    tts.setLanguage(Locale.forLanguageTag(lang));
    tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "r");
  }

  @JavascriptInterface public String openApp(String name) {
    Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
    for (ResolveInfo r : getPackageManager().queryIntentActivities(q, 0)) {
      if (r.loadLabel(getPackageManager()).toString().toLowerCase().contains(name.toLowerCase())) {
        startActivity(getPackageManager().getLaunchIntentForPackage(r.activityInfo.packageName));
        return "ok";
      }
    }
    return "App not found: " + name;
  }

  @JavascriptInterface public String call(String who) {
    String num = who;
    if (!who.matches("[+0-9 ]+")) {
      if (checkSelfPermission("android.permission.READ_CONTACTS") != 0) return "Contacts permission is off";
      try (Cursor c = getContentResolver().query(Phone.CONTENT_URI, new String[]{Phone.NUMBER},
          Phone.DISPLAY_NAME + " LIKE ?", new String[]{"%" + who + "%"}, null)) {
        if (c == null || !c.moveToFirst()) return "Contact not found: " + who;
        num = c.getString(0);
      }
    }
    startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(num))));
    return "ok";
  }
}
