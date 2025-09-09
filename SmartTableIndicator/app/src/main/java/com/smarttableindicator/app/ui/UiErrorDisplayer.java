package com.smarttableindicator.app.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.util.Log;
import android.widget.Toast;

import com.smarttableindicator.app.core.AppError;

public class UiErrorDisplayer {
    
    private static final String TAG = "UiErrorDisplayer";

    public static void showToast(Context context, AppError appError) {
        if (context == null || appError == null) {
            Log.w(TAG, "Cannot show toast: context or appError is null");
            return;
        }
        
        Toast.makeText(context, appError.getMessage(), Toast.LENGTH_LONG).show();
        logError(appError);
    }

    public static void showShortToast(Context context, AppError appError) {
        if (context == null || appError == null) {
            Log.w(TAG, "Cannot show short toast: context or appError is null");
            return;
        }
        
        Toast.makeText(context, appError.getMessage(), Toast.LENGTH_SHORT).show();
        logError(appError);
    }

    public static void showDialog(Context context, AppError appError, String title, Runnable onDismiss) {
        if (context == null || appError == null) {
            Log.w(TAG, "Cannot show dialog: context or appError is null");
            return;
        }
        
        String dialogTitle = title != null ? title : getDefaultTitle(appError.getType());
        
        new AlertDialog.Builder(context)
                .setTitle(dialogTitle)
                .setMessage(appError.getMessage())
                .setPositiveButton("OK", (dialog, which) -> {
                    if (onDismiss != null) {
                        onDismiss.run();
                    }
                })
                .setCancelable(false)
                .show();
                
        logError(appError);
    }

    public static void showDialog(Context context, AppError appError) {
        showDialog(context, appError, null, null);
    }

    public static void showRetryDialog(Context context, AppError appError, Runnable onRetry, Runnable onCancel) {
        if (context == null || appError == null || onRetry == null) {
            Log.w(TAG, "Cannot show retry dialog: missing required parameters");
            return;
        }
        
        String title = getDefaultTitle(appError.getType());
        
        new AlertDialog.Builder(context)
                .setTitle(title)
                .setMessage(appError.getMessage())
                .setPositiveButton("Coba Lagi", (dialog, which) -> onRetry.run())
                .setNegativeButton("Batal", (dialog, which) -> {
                    if (onCancel != null) {
                        onCancel.run();
                    }
                })
                .setCancelable(false)
                .show();
                
        logError(appError);
    }

    public static void showError(Context context, AppError appError) {
        if (context == null || appError == null) {
            Log.w(TAG, "Cannot show error: context or appError is null");
            return;
        }
        
        switch (appError.getType()) {
            case NETWORK:
            case FIREBASE_DATABASE:
                
                showDialog(context, appError);
                break;
            case FIREBASE_AUTH:
                
                showDialog(context, appError, "Autentikasi Diperlukan", null);
                break;
            case VALIDATION:
                
                showToast(context, appError);
                break;
            case UNKNOWN:
            default:
                
                showToast(context, appError);
                break;
        }
    }

    private static String getDefaultTitle(AppError.ErrorType errorType) {
        switch (errorType) {
            case NETWORK:
                return "Masalah Koneksi";
            case FIREBASE_DATABASE:
                return "Masalah Server";
            case FIREBASE_AUTH:
                return "Masalah Autentikasi";
            case VALIDATION:
                return "Input Tidak Valid";
            case UNKNOWN:
            default:
                return "Terjadi Kesalahan";
        }
    }

    private static void logError(AppError appError) {
        Log.e(TAG, "Error displayed to user - Type: " + appError.getType() + 
              ", Message: " + appError.getMessage());
        
        if (appError.getCause() != null) {
            Log.e(TAG, "Error cause: ", appError.getCause());
        }
    }
}