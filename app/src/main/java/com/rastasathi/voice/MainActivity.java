package com.rastasathi.voice;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.text.InputType;
import android.view.KeyEvent;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.Locale;

public class MainActivity extends AppCompatActivity implements TextToSpeech.OnInitListener {

    private static final String PREFS_NAME = "RastaSathiPrefs";
    private static final String KEY_USER_NAME = "user_name";
    private static final String KEY_IS_ACTIVE = "is_active";
    private static final int REQ_SPEECH = 101;
    private static final int REQ_MIC_PERM = 202;

    private SharedPreferences prefs;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private Vibrator vibrator;

    private String userName = "";
    private boolean isActive = false;

    private TextView tvUserStatus, tvNetStatus, tvLiveAlert;
    private Button btnVoiceCmd, btnTestVoiceVib, btnChangeName;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        tts = new TextToSpeech(this, this);

        buildHighContrastUI();
        checkAudioPermission();

        userName = prefs.getString(KEY_USER_NAME, "");
        isActive = prefs.getBoolean(KEY_IS_ACTIVE, false);

        if (userName.isEmpty()) {
            showNameDialog(false);
        } else {
            refreshUI();
            speakIfOnline("Assalam-o-Alaikum " + userName + ", RastaSathi Voice tayar hai.");
        }
    }

    private void buildHighContrastUI() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#070D1D"));
        root.setPadding(36, 48, 36, 36);

        tvUserStatus = new TextView(this);
        tvUserStatus.setTextColor(Color.parseColor("#FFD166"));
        tvUserStatus.setTextSize(20f);
        tvUserStatus.setPadding(20, 20, 20, 12);

        tvNetStatus = new TextView(this);
        tvNetStatus.setTextColor(Color.parseColor("#06D6A0"));
        tvNetStatus.setTextSize(16f);
        tvNetStatus.setPadding(20, 0, 20, 24);

        tvLiveAlert = new TextView(this);
        tvLiveAlert.setTextColor(Color.WHITE);
        tvLiveAlert.setBackgroundColor(Color.parseColor("#132242"));
        tvLiveAlert.setTextSize(18f);
        tvLiveAlert.setPadding(28, 36, 28, 36);
        tvLiveAlert.setMinHeight(220);

        btnVoiceCmd = createActionButton("Bol Kar Command Dein", "#118AB2");
        btnTestVoiceVib = createActionButton("Test Voice & Vibrate", "#06D6A0");
        btnChangeName = createActionButton("Naam Badlein", "#EF476F");

        btnVoiceCmd.setOnClickListener(v -> startVoiceRecognition());
        btnTestVoiceVib.setOnClickListener(v -> {
            vibratePattern(new long[]{0, 200, 100, 200});
            speakIfOnline("Ji haan " + safeName() + ", voice aur vibration bilkul sahi kaam kar rahe hain.");
            setAlertText("Test: Voice aur vibration check kiya gaya.");
        });
        btnChangeName.setOnClickListener(v -> showNameDialog(true));

        LinearLayout.LayoutParams btnParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        btnParams.setMargins(0, 24, 0, 0);

        root.addView(tvUserStatus);
        root.addView(tvNetStatus);
        root.addView(tvLiveAlert);
        root.addView(btnVoiceCmd, btnParams);
        root.addView(btnTestVoiceVib, btnParams);
        root.addView(btnChangeName, btnParams);

        setContentView(root);
    }

    private Button createActionButton(String text, String hexColor) {
        Button btn = new Button(this);
        btn.setText(text);
        btn.setTextColor(Color.parseColor("#070D1D"));
        btn.setBackgroundColor(Color.parseColor(hexColor));
        btn.setTextSize(17f);
        btn.setPadding(24, 34, 24, 34);
        return btn;
    }

    private void showNameDialog(boolean isEditing) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(isEditing ? "Apna Naam Badlein" : "Pehli Baar Setup: Apna Naam Likhein");
        builder.setCancelable(isEditing);

        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        input.setHint("Maslan: Usman, Ali, Ayesha");
        if (!userName.isEmpty()) {
            input.setText(userName);
        }
        builder.setView(input);

        builder.setPositiveButton("Save", (dialog, which) -> {
            String entered = input.getText().toString().trim();
            if (entered.isEmpty()) {
                entered = "Dost";
            }
            userName = entered;
            prefs.edit().putString(KEY_USER_NAME, userName).apply();
            refreshUI();
            String msg = "Ji haan " + userName + ", aapka naam save ho gaya hai.";
            setAlertText(msg);
            speakIfOnline(msg);
        });

        if (isEditing) {
            builder.setNegativeButton("Cancel", null);
        }
        builder.show();
    }

    private void setActiveMode(boolean active) {
        isActive = active;
        prefs.edit().putBoolean(KEY_IS_ACTIVE, isActive).apply();
        refreshUI();

        if (active) {
            vibratePattern(new long[]{0, 250, 120, 250});
            String msg = "Ji haan " + safeName() + ", main active ho gayi hoon, chalein safar shuru karein.";
            setAlertText(msg);
            speakIfOnline(msg);
        } else {
            vibratePattern(new long[]{0, 300});
            String msg = safeName() + ", app off ho gayi hai.";
            setAlertText(msg);
            speakIfOnline(msg);
        }
    }

    private void startVoiceRecognition() {
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ur-PK");
        intent.putExtra(RecognizerIntent.EXTRA_PROMPT, safeName() + ", command bolein (Active ya Off)");
        try {
            startActivityForResult(intent, REQ_SPEECH);
        } catch (Exception e) {
            Toast.makeText(this, "Voice recognizer available nahi hai", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_SPEECH && resultCode == RESULT_OK && data != null) {
            ArrayList<String> matches = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (matches != null && !matches.isEmpty()) {
                String spoken = matches.get(0).toLowerCase(Locale.ROOT).trim();
                setAlertText("Suni gayi command: " + spoken);

                if (spoken.contains("active") || spoken.contains("start") || spoken.contains("shuru") || spoken.contains("on")) {
                    setActiveMode(true);
                } else if (spoken.contains("off") || spoken.contains("band") || spoken.contains("roko") || spoken.contains("stop")) {
                    setActiveMode(false);
                } else {
                    vibratePattern(new long[]{0, 180});
                    String reply = safeName() + ", command samajh aayi: " + spoken;
                    speakIfOnline(reply);
                }
            }
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        boolean online = isInternetConnected();

        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
            setActiveMode(true);
            return true;
        } else if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            if (!online) {
                vibratePattern(new long[]{0, 350, 150, 350});
                setAlertText("Offline Mode: Volume - par sirf vibration chali.");
            } else {
                setActiveMode(false);
            }
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    private void speakIfOnline(String text) {
        if (!isInternetConnected()) {
            return;
        }
        if (ttsReady && tts != null) {
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "RASTASATHI_UTTERANCE");
        }
    }

    private void vibratePattern(long[] pattern) {
        if (vibrator == null || !vibrator.hasVibrator()) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1));
        } else {
            vibrator.vibrate(pattern, -1);
        }
    }

    private boolean isInternetConnected() {
        ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return false;
        NetworkInfo activeNetwork = cm.getActiveNetworkInfo();
        return activeNetwork != null && activeNetwork.isConnected();
    }

    private String safeName() {
        return userName == null || userName.isEmpty() ? "Dost" : userName;
    }

    private void setAlertText(String text) {
        tvLiveAlert.setText(text);
    }

    private void refreshUI() {
        String stateLabel = isActive ? "ACTIVE" : "STANDBY";
        tvUserStatus.setText("USER: " + safeName() + "  |  MODE: " + stateLabel);
        tvNetStatus.setText(isInternetConnected() ? "INTERNET: ONLINE (Voice + Vibration)" : "INTERNET: OFFLINE (Vibration Only)");
    }

    private void checkAudioPermission() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC_PERM);
        }
    }

    @Override
    public void onInit(int status) {
        if (status == TextToSpeech.SUCCESS) {
            int res = tts.setLanguage(new Locale("ur", "PK"));
            if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts.setLanguage(new Locale("ur"));
            }
            ttsReady = true;
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshUI();
    }

    @Override
    protected void onDestroy() {
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
        super.onDestroy();
    }
}
