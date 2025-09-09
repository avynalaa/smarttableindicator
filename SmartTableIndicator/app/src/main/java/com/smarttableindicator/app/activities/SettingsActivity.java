package com.smarttableindicator.app.activities;

import androidx.annotation.NonNull;
import android.content.Context;
import android.content.Intent;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import android.content.SharedPreferences;
import android.content.res.Configuration;

import android.os.Bundle;
import android.util.Log;
import android.view.MenuItem;
import android.widget.Button;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.util.Log;
import android.os.Handler;
import android.widget.TextView;
import android.widget.Toast;

import com.google.firebase.FirebaseApp;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import com.smarttableindicator.app.R;
import com.smarttableindicator.app.utils.LocaleManager;
import com.smarttableindicator.app.config.Constants;

public class SettingsActivity extends AppCompatActivity {

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(com.smarttableindicator.app.utils.LocaleManager.setLocale(newBase));
    }

    private TextView textViewFirebaseProjectId;
    private Button buttonTestFirebase;
    private TextView textViewFirebaseTestStatus;

    private RadioGroup radioGroupTheme;
    private RadioButton radioButtonLight;
    private RadioButton radioButtonDark;
    private RadioButton radioButtonSystem;

    private static final String TAG = Constants.TAG_SETTINGS_ACTIVITY;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle(getString(R.string.menu_settings));
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        textViewFirebaseProjectId = findViewById(R.id.textViewFirebaseProjectId);
        buttonTestFirebase = findViewById(R.id.buttonTestFirebase);
        textViewFirebaseTestStatus = findViewById(R.id.textViewFirebaseTestStatus);

        try {
            String projectId = FirebaseApp.getInstance().getOptions().getProjectId();
            if (projectId != null && !projectId.isEmpty()) {
                textViewFirebaseProjectId.setText(projectId);
            } else {
                textViewFirebaseProjectId.setText("Not configured or unavailable");
            }
        } catch (IllegalStateException e) {
            textViewFirebaseProjectId.setText("Firebase not initialized properly.");
            Log.e(TAG, "FirebaseApp not initialized: " + e.getMessage());
        }

        buttonTestFirebase.setOnClickListener(v -> testFirebaseConnection());

        radioGroupTheme = findViewById(R.id.radioGroupTheme);
        radioButtonLight = findViewById(R.id.radioButtonLight);
        radioButtonDark = findViewById(R.id.radioButtonDark);
        radioButtonSystem = findViewById(R.id.radioButtonSystem);

        loadAndSetCurrentThemeRadioSelection();

        radioGroupTheme.setOnCheckedChangeListener((group, checkedId) -> {
            int newThemeMode = AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;

            if (checkedId == R.id.radioButtonLight) {
                newThemeMode = AppCompatDelegate.MODE_NIGHT_NO;
                Log.d(TAG, "Theme changed to: Light Mode");
            } else if (checkedId == R.id.radioButtonDark) {
                newThemeMode = AppCompatDelegate.MODE_NIGHT_YES;
                Log.d(TAG, "Theme changed to: Dark Mode");
            } else if (checkedId == R.id.radioButtonSystem) {
                newThemeMode = AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
                Log.d(TAG, "Theme changed to: Follow System");
            }

            SharedPreferences prefs = getSharedPreferences(Constants.THEME_PREF_NAME, MODE_PRIVATE);
            prefs.edit().putInt(Constants.KEY_THEME, newThemeMode).apply();

            AppCompatDelegate.setDefaultNightMode(newThemeMode);
        });

        // Language selector setup
        RadioGroup radioGroupLanguage = findViewById(R.id.radioGroupLanguage);
        RadioButton radioButtonEnglish = findViewById(R.id.radioButtonEnglish);
        RadioButton radioButtonIndonesian = findViewById(R.id.radioButtonIndonesian);

        String currentLang = LocaleManager.getLanguage(this);
        Log.d("SettingsActivity", "Current language: " + currentLang);

        if ("id".equals(currentLang)) {
            radioButtonIndonesian.setChecked(true);
        } else {
            radioButtonEnglish.setChecked(true);
        }

        radioGroupLanguage.setOnCheckedChangeListener((group, checkedId) -> {
            String newLang = (checkedId == R.id.radioButtonIndonesian) ? "id" : "en";
            Log.d("SettingsActivity", "Language selected: " + newLang);

            if (!newLang.equals(LocaleManager.getLanguage(this))) {
                LocaleManager.setLocale(this, newLang);
                new Handler().postDelayed(() -> {
                    Intent intent = getBaseContext().getPackageManager()
                        .getLaunchIntentForPackage(getBaseContext().getPackageName());
                    intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(intent);
                    android.os.Process.killProcess(android.os.Process.myPid());
                }, 100);
            }
        });
    }

    private void testFirebaseConnection() {
        textViewFirebaseTestStatus.setText("Testing connection...");
        try {
            FirebaseDatabase database = FirebaseDatabase.getInstance();
            DatabaseReference testRef = database.getReference(Constants.FIREBASE_CONNECTION_TEST_PATH);
            long timestamp = System.currentTimeMillis();

            testRef.setValue(timestamp)
                    .addOnSuccessListener(aVoid -> {
                        Log.d(TAG, "Successfully wrote to Firebase: " + timestamp);
                        testRef.addListenerForSingleValueEvent(new ValueEventListener() {
                            @Override
                            public void onDataChange(@NonNull DataSnapshot dataSnapshot) {
                                Long value = dataSnapshot.getValue(Long.class);
                                if (value != null && value == timestamp) {
                                    String successMsg = "Test successful! Wrote & Read: " + value;
                                    textViewFirebaseTestStatus.setText(successMsg);
                                    Toast.makeText(SettingsActivity.this, getString(R.string.firebase_test_success_toast), Toast.LENGTH_SHORT).show();
                                    Log.d(TAG, successMsg);
                                } else {
                                    String errorMsg = "Test failed: Value mismatch or null. Read: " + value;
                                    textViewFirebaseTestStatus.setText(errorMsg);
                                    Toast.makeText(SettingsActivity.this, getString(R.string.firebase_value_mismatch), Toast.LENGTH_LONG).show();
                                    Log.e(TAG, errorMsg);
                                }
                            }
                            @Override
                            public void onCancelled(@NonNull DatabaseError databaseError) {
                                String errorMsg = "Test failed: Read cancelled. " + databaseError.getMessage();
                                textViewFirebaseTestStatus.setText(errorMsg);
                                Toast.makeText(SettingsActivity.this, getString(R.string.firebase_read_cancelled), Toast.LENGTH_LONG).show();
                                Log.e(TAG, "Firebase read cancelled: " + databaseError.getMessage());
                            }
                        });
                    })
                    .addOnFailureListener(e -> {
                        String errorMsg = "Test failed: Write error. " + e.getMessage();
                        textViewFirebaseTestStatus.setText(errorMsg);
                        Toast.makeText(SettingsActivity.this, getString(R.string.firebase_write_error), Toast.LENGTH_LONG).show();
                        Log.e(TAG, "Firebase write error: " + e.getMessage());
                    });
        } catch (Exception e) {
            String errorMsg = "Test failed: Exception during Firebase init/operation. " + e.getMessage();
            textViewFirebaseTestStatus.setText(errorMsg);
            Toast.makeText(SettingsActivity.this, getString(R.string.firebase_operation_error), Toast.LENGTH_LONG).show();
            Log.e(TAG, "Exception during Firebase test: " + e.getMessage(), e);
        }
    }

    private void loadAndSetCurrentThemeRadioSelection() {
        SharedPreferences prefs = getSharedPreferences(Constants.THEME_PREF_NAME, MODE_PRIVATE);
        int savedNightMode = prefs.getInt(Constants.KEY_THEME, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);

        if (savedNightMode == AppCompatDelegate.MODE_NIGHT_NO) {
            radioButtonLight.setChecked(true);
        } else if (savedNightMode == AppCompatDelegate.MODE_NIGHT_YES) {
            radioButtonDark.setChecked(true);
        } else {
            radioButtonSystem.setChecked(true);
        }
        Log.d(TAG, "Loaded theme preference and set radio button: " + savedNightMode);
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
