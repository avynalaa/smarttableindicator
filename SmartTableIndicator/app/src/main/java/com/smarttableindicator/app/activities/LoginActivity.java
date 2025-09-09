package com.smarttableindicator.app.activities;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.smarttableindicator.app.R;
import com.smarttableindicator.app.config.Constants;
import com.smarttableindicator.app.utils.ValidationUtils;

public class LoginActivity extends AppCompatActivity {

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(com.smarttableindicator.app.utils.LocaleManager.setLocale(newBase));
    }

    private EditText editTextStaffId, editTextPassword;
    private Button buttonLogin;

    private static final String TAG = Constants.TAG_LOGIN_ACTIVITY;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        editTextStaffId = findViewById(R.id.editTextStaffId);
        editTextPassword = findViewById(R.id.editTextPassword);
        buttonLogin = findViewById(R.id.buttonLogin);


        SharedPreferences prefs = getSharedPreferences(Constants.PREFS_NAME, MODE_PRIVATE);
        boolean loggedIn = prefs.getBoolean(Constants.KEY_LOGGED_IN_FLAG, false);
        if (loggedIn) {
            Log.d(TAG, "User already logged in, redirecting to MainActivity");
            goToMain();
            finish();
            return;
        }
        
        Log.d(TAG, "User not logged in, showing login screen");

        buttonLogin.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                performLogin();
            }
        });
    }

    private void performLogin() {
        Log.d(TAG, "Login attempt initiated");
        
        String staffId = editTextStaffId.getText().toString();
        String password = editTextPassword.getText().toString();
        
        buttonLogin.setEnabled(false);
        buttonLogin.setText(getString(R.string.processing));
        
        ValidationUtils.ValidationResult staffIdValidation = ValidationUtils.validateStaffId(staffId);
        if (!staffIdValidation.isValid()) {
            showValidationError(staffIdValidation.getErrorMessage());
            resetLoginButton();
            editTextStaffId.requestFocus();
            return;
        }
        
        ValidationUtils.ValidationResult passwordValidation = ValidationUtils.validatePassword(password);
        if (!passwordValidation.isValid()) {
            showValidationError(passwordValidation.getErrorMessage());
            resetLoginButton();
            editTextPassword.requestFocus();
            return;
        }
        
        staffId = ValidationUtils.sanitizeInput(staffId.trim());
        password = password.trim();
        
        Log.d(TAG, "Input validation passed for staff ID: " + staffId);
        authenticateUser(staffId, password);
    }
    
    private void authenticateUser(String staffId, String password) {
        Log.d(TAG, "Authenticating user: " + staffId);
        
        try {
            if (staffId.equals(Constants.DEMO_STAFF_ID) && password.equals(Constants.DEMO_PASSWORD)) {
                Log.d(TAG, "Authentication successful for staff ID: " + staffId);
                onLoginSuccess(staffId);
            } else {
                Log.w(TAG, "Authentication failed for staff ID: " + staffId);
                onLoginFailure(getString(R.string.login_error_incorrect));
            }
        } catch (Exception e) {
            Log.e(TAG, "Unexpected error during authentication", e);
            onLoginFailure(getString(R.string.login_error_system));
        }
    }
    
    private void onLoginSuccess(String staffId) {
        Log.d(TAG, "Processing successful login for: " + staffId);
        
        try {
            SharedPreferences prefs = getSharedPreferences(Constants.PREFS_NAME, MODE_PRIVATE);
            SharedPreferences.Editor editor = prefs.edit();
            
            editor.putBoolean(Constants.KEY_LOGGED_IN_FLAG, true);
            editor.putString(Constants.KEY_STAFF_ID, staffId);
            editor.putString(Constants.KEY_STAFF_NAME, "Staff " + staffId);
            
            editor.apply();
            
            Log.d(TAG, "Login state saved successfully");
            Toast.makeText(this, getString(R.string.login_success, staffId), Toast.LENGTH_SHORT).show();
            
            // Add a small delay to ensure UI updates are processed
            new android.os.Handler(getMainLooper()).postDelayed(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    goToMain();
                    finish();
                }
            }, 100);
            
        } catch (Exception e) {
            Log.e(TAG, "Error saving login state", e);
            onLoginFailure("Terjadi kesalahan saat menyimpan data. Silakan coba lagi.");
        }
    }
    
    private void onLoginFailure(String errorMessage) {
        Log.w(TAG, "Login failed: " + errorMessage);
        
        showValidationError(errorMessage);
        resetLoginButton();
        
        editTextPassword.setText("");
        editTextPassword.requestFocus();
    }
    
    private void showValidationError(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        Log.w(TAG, "Validation error: " + message);
    }
    
    private void resetLoginButton() {
        buttonLogin.setEnabled(true);
        buttonLogin.setText(getString(R.string.login_button_text));
    }

    private void goToMain() {
        Intent intent = new Intent(LoginActivity.this, MainActivity.class);
        startActivity(intent);
    }
}
