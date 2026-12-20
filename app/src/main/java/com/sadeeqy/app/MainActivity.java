package com.sadeeqy.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.TimePickerDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int REQUEST_SPEECH = 101;
    private static final int REQUEST_IMAGE = 102;
    private static final int REQUEST_NOTIFICATIONS = 103;

    private TextToSpeech tts;
    private boolean ttsReady = false;
    private EditText messageInput;
    private EditText reminderInput;
    private EditText minutesInput;
    private TextView assistantReply;
    private TextView infoText;
    private ImageView avatar;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildScreen();
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                int result = tts.setLanguage(new Locale("ar", "EG"));
                ttsReady = result != TextToSpeech.LANG_MISSING_DATA
                        && result != TextToSpeech.LANG_NOT_SUPPORTED;
                tts.setSpeechRate(0.95f);
            }
        });
        askNotificationPermission();
        loadLiveInformation();
    }

    private void buildScreen() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(20), dp(22), dp(20), dp(28));
        page.setBackgroundColor(0xFFF5F7FB);
        scroll.addView(page);

        TextView title = text("صديقي", 30, 0xFF17365D, true);
        title.setGravity(Gravity.CENTER);
        page.addView(title, matchWrap());

        TextView subtitle = text("مساعدك الشخصي.. اتكلم معايا وأنا أساعدك", 16, 0xFF526477, false);
        subtitle.setGravity(Gravity.CENTER);
        page.addView(subtitle, matchWrap());

        avatar = new ImageView(this);
        avatar.setImageResource(android.R.drawable.sym_def_app_icon);
        avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
        LinearLayout.LayoutParams avatarParams = new LinearLayout.LayoutParams(dp(112), dp(112));
        avatarParams.gravity = Gravity.CENTER;
        avatarParams.topMargin = dp(14);
        page.addView(avatar, avatarParams);

        Button changeAvatar = button("اختار صورة لصديقي");
        changeAvatar.setOnClickListener(v -> chooseImage());
        page.addView(changeAvatar, matchWrap());

        section(page, "اتكلم مع صديقي");
        messageInput = new EditText(this);
        messageInput.setSingleLine(false);
        messageInput.setMinLines(2);
        messageInput.setHint("اكتب رسالتك هنا...");
        page.addView(messageInput, matchWrap());

        LinearLayout voiceRow = row();
        Button speakButton = button("🎙 اتكلم");
        speakButton.setOnClickListener(v -> startSpeech());
        Button sendButton = button("إرسال");
        sendButton.setOnClickListener(v -> answerMessage());
        voiceRow.addView(speakButton, weighted());
        voiceRow.addView(sendButton, weighted());
        page.addView(voiceRow, matchWrap());

        assistantReply = text("أهلاً بيك! أنا صديقي، قولّي محتاج إيه؟", 17, 0xFF17365D, true);
        assistantReply.setPadding(dp(14), dp(14), dp(14), dp(14));
        assistantReply.setBackgroundColor(0xFFFFFFFF);
        page.addView(assistantReply, matchWrap());

        section(page, "التذكير");
        reminderInput = new EditText(this);
        reminderInput.setHint("اكتب الحاجة اللي أفكرك بيها");
        page.addView(reminderInput, matchWrap());
        minutesInput = new EditText(this);
        minutesInput.setHint("بعد كام دقيقة؟ مثال: 30");
        minutesInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        page.addView(minutesInput, matchWrap());
        Button reminderButton = button("اضبط التذكير");
        reminderButton.setOnClickListener(v -> scheduleReminder());
        page.addView(reminderButton, matchWrap());

        section(page, "معلومات اليوم");
        infoText = text("جاري تحميل الطقس ومواقيت الصلاة وسعر الدولار...", 15, 0xFF263746, false);
        infoText.setPadding(dp(14), dp(14), dp(14), dp(14));
        infoText.setBackgroundColor(0xFFFFFFFF);
        page.addView(infoText, matchWrap());
        Button refresh = button("تحديث المعلومات");
        refresh.setOnClickListener(v -> loadLiveInformation());
        page.addView(refresh, matchWrap());

        section(page, "فتح التطبيقات");
        LinearLayout appRow = row();
        Button phoneButton = button("الهاتف");
        phoneButton.setOnClickListener(v -> openApp("com.google.android.dialer"));
        Button mapsButton = button("الخرائط");
        mapsButton.setOnClickListener(v -> openApp("com.google.android.apps.maps"));
        Button cameraButton = button("الكاميرا");
        cameraButton.setOnClickListener(v -> openApp("com.android.camera"));
        appRow.addView(phoneButton, weighted());
        appRow.addView(mapsButton, weighted());
        appRow.addView(cameraButton, weighted());
        page.addView(appRow, matchWrap());

        setContentView(scroll);
    }

    private void answerMessage() {
        String message = messageInput.getText().toString().trim();
        if (message.isEmpty()) {
            toast("اكتب رسالة الأول");
            return;
        }
        String reply;
        String lower = message.toLowerCase(Locale.ROOT);
        if (lower.contains("السلام") || lower.contains("صباح") || lower.contains("مساء")) {
            reply = "وعليكم السلام ورحمة الله، نورتني! أقدر أساعدك في إيه؟";
        } else if (lower.contains("اسمك") || lower.contains("انت مين") || lower.contains("أنت مين")) {
            reply = "أنا صديقي، مساعدك الشخصي على الموبايل.";
        } else if (lower.contains("طقس") || lower.contains("الجو")) {
            reply = "هتلاقي حالة الطقس الحالية في قسم معلومات اليوم. اضغط تحديث المعلومات لو محتاج تحديث.";
        } else if (lower.contains("تذكير")) {
            reply = "اكتب التذكير والمدة بالدقائق في قسم التذكير، وأنا هبعتلك إشعار في معاده.";
        } else {
            reply = "وصلتني رسالتك: " + message + ". النسخة الحالية بتنفذ الأوامر الأساسية، وتقدر تطور المحادثة الذكية لاحقاً بربط خدمة ذكاء اصطناعي.";
        }
        assistantReply.setText(reply);
        speak(reply);
    }

    private void startSpeech() {
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-EG");
        intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "اتكلم يا صديقي");
        try {
            startActivityForResult(intent, REQUEST_SPEECH);
        } catch (ActivityNotFoundException e) {
            toast("خدمة التعرف على الصوت غير متاحة على الجهاز");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null) return;
        if (requestCode == REQUEST_SPEECH) {
            ArrayList<String> results = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (results != null && !results.isEmpty()) {
                messageInput.setText(results.get(0));
                answerMessage();
            }
        } else if (requestCode == REQUEST_IMAGE) {
            Uri uri = data.getData();
            if (uri != null) {
                try (InputStream stream = getContentResolver().openInputStream(uri)) {
                    Bitmap bitmap = BitmapFactory.decodeStream(stream);
                    if (bitmap != null) avatar.setImageBitmap(bitmap);
                } catch (Exception e) {
                    toast("ماقدرتش أفتح الصورة");
                }
            }
        }
    }

    private void chooseImage() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT, MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
        intent.setType("image/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(intent, REQUEST_IMAGE);
    }

    private void scheduleReminder() {
        String note = reminderInput.getText().toString().trim();
        String minutesText = minutesInput.getText().toString().trim();
        if (note.isEmpty() || minutesText.isEmpty()) {
            toast("اكتب التذكير وعدد الدقائق");
            return;
        }
        int minutes;
        try {
            minutes = Integer.parseInt(minutesText);
        } catch (NumberFormatException e) {
            toast("اكتب عدد دقائق صحيح");
            return;
        }
        if (minutes < 1) {
            toast("المدة لازم تكون دقيقة أو أكثر");
            return;
        }
        Intent intent = new Intent(this, ReminderReceiver.class);
        intent.putExtra(ReminderReceiver.EXTRA_MESSAGE, note);
        PendingIntent pending = PendingIntent.getBroadcast(
                this, (int) (System.currentTimeMillis() & 0x0fffffff), intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        AlarmManager alarm = (AlarmManager) getSystemService(ALARM_SERVICE);
        if (alarm != null) {
            long triggerAt = System.currentTimeMillis() + minutes * 60_000L;
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending);
            toast("تمام، هفكرك بعد " + minutes + " دقيقة");
        }
    }

    private void loadLiveInformation() {
        infoText.setText("جاري تحميل المعلومات...");
        executor.execute(() -> {
            String weather = fetchWeather();
            String prayer = fetchPrayerTimes();
            String currency = fetchCurrency();
            String output = "الطقس في ميت غمر:\n" + weather + "\n\nمواقيت الصلاة:\n" + prayer
                    + "\n\nسعر الدولار مقابل الجنيه:\n" + currency;
            runOnUiThread(() -> infoText.setText(output));
        });
    }

    private String fetchWeather() {
        try {
            JSONObject json = getJson("https://api.open-meteo.com/v1/forecast?latitude=30.72&longitude=31.26&current=temperature_2m,relative_humidity_2m,wind_speed_10m&timezone=Africa%2FCairo");
            JSONObject current = json.getJSONObject("current");
            return "الحرارة: " + current.optDouble("temperature_2m") + "°C"
                    + " | الرطوبة: " + current.optInt("relative_humidity_2m") + "%"
                    + " | الرياح: " + current.optDouble("wind_speed_10m") + " كم/س";
        } catch (Exception e) {
            return "تعذر تحميل الطقس حالياً. تأكد من الإنترنت.";
        }
    }

    private String fetchPrayerTimes() {
        try {
            JSONObject json = getJson("https://api.aladhan.com/v1/timingsByCity?city=Mit%20Ghamr&country=Egypt&method=5");
            JSONObject timings = json.getJSONObject("data").getJSONObject("timings");
            return "الفجر " + timings.optString("Fajr") + " | الظهر " + timings.optString("Dhuhr")
                    + "\nالعصر " + timings.optString("Asr") + " | المغرب " + timings.optString("Maghrib")
                    + " | العشاء " + timings.optString("Isha");
        } catch (Exception e) {
            return "تعذر تحميل المواقيت حالياً. تأكد من الإنترنت.";
        }
    }

    private String fetchCurrency() {
        try {
            JSONObject json = getJson("https://api.frankfurter.app/latest?from=USD&to=EGP");
            JSONObject rates = json.getJSONObject("rates");
            return "1 دولار ≈ " + rates.optDouble("EGP") + " جنيه (سعر مرجعي من الإنترنت)";
        } catch (Exception e) {
            return "تعذر تحميل سعر الصرف حالياً.";
        }
    }

    private JSONObject getJson(String address) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();
        connection.setRequestMethod("GET");
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(10000);
        connection.setRequestProperty("User-Agent", "SadeeqyAndroid/1.0");
        try {
            int code = connection.getResponseCode();
            InputStream stream = code >= 200 && code < 300
                    ? connection.getInputStream() : connection.getErrorStream();
            BufferedReader reader = new BufferedReader(new InputStreamReader(stream));
            StringBuilder body = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) body.append(line);
            reader.close();
            if (code < 200 || code >= 300) throw new Exception("HTTP " + code);
            return new JSONObject(body.toString());
        } finally {
            connection.disconnect();
        }
    }

    private void openApp(String packageName) {
        Intent launch = getPackageManager().getLaunchIntentForPackage(packageName);
        if (launch != null) startActivity(launch);
        else toast("التطبيق مش موجود على الموبايل");
    }

    private void speak(String message) {
        if (ttsReady && tts != null) tts.speak(message, TextToSpeech.QUEUE_FLUSH, null, "sadeeqy_reply");
    }

    private void askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQUEST_NOTIFICATIONS);
        }
    }

    private void section(LinearLayout parent, String value) {
        TextView heading = text(value, 20, 0xFF17365D, true);
        heading.setPadding(0, dp(20), 0, dp(8));
        parent.addView(heading, matchWrap());
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(null, android.graphics.Typeface.BOLD);
        return view;
    }

    private Button button(String value) {
        Button b = new Button(this);
        b.setText(value);
        return b;
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        return row;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams weighted() {
        return new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void toast(String value) {
        Toast.makeText(this, value, Toast.LENGTH_LONG).show();
    }

    @Override
    protected void onDestroy() {
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
        executor.shutdownNow();
        super.onDestroy();
    }
}
