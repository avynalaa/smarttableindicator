package com.smarttableindicator.app.ui.managers;

import android.content.Context;
import android.content.Intent;
import android.util.Log;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.drawerlayout.widget.DrawerLayout;

import com.smarttableindicator.app.R;
import com.smarttableindicator.app.activities.HelpActivity;
import com.smarttableindicator.app.activities.LoginActivity;
import com.smarttableindicator.app.activities.SettingsActivity;
import com.smarttableindicator.app.config.Constants;
import com.smarttableindicator.app.utils.storage.EncryptedPrefs;

public class NavigationManager {
    
    private static final String TAG = "NavigationManager";
    
    private final Context context;
    private final DrawerLayout drawerLayout;
    
    public NavigationManager(Context context, DrawerLayout drawerLayout) {
        this.context = context;
        this.drawerLayout = drawerLayout;
    }

    public boolean handleNavigationItemSelected(int itemId) {
        if (itemId == R.id.nav_dashboard) {
            Toast.makeText(context, context.getString(R.string.dashboard_selected), Toast.LENGTH_SHORT).show();
        } else if (itemId == R.id.nav_statistics) {
            Toast.makeText(context, context.getString(R.string.statistics_placeholder), Toast.LENGTH_SHORT).show();
        } else if (itemId == R.id.nav_help) {
            Log.d(TAG, "Help item selected. Launching HelpActivity.");
            Intent helpIntent = new Intent(context, HelpActivity.class);
            context.startActivity(helpIntent);
        } else if (itemId == R.id.nav_settings) {
            Log.d(TAG, "Settings item selected. Launching SettingsActivity.");
            Intent settingsIntent = new Intent(context, SettingsActivity.class);
            context.startActivity(settingsIntent);
        } else if (itemId == R.id.nav_logout) {
            showLogoutConfirmation();
            drawerLayout.closeDrawers();
            return true;
        }
        
        drawerLayout.closeDrawers();
        return true;
    }

    private void showLogoutConfirmation() {
        new AlertDialog.Builder(context)
                .setTitle(context.getString(R.string.menu_logout))
                .setMessage(context.getString(R.string.confirm_logout))
                .setPositiveButton(context.getString(R.string.yes), (dialog, which) -> performLogout())
                .setNegativeButton(context.getString(R.string.cancel), null)
                .show();
    }

    private void performLogout() {
        Log.d(TAG, "Logout initiated by user.");

        EncryptedPrefs.remove(context, Constants.KEY_STAFF_ID);
        EncryptedPrefs.remove(context, Constants.KEY_STAFF_NAME);
        EncryptedPrefs.remove(context, Constants.KEY_LOGGED_IN_FLAG);
        
        Log.d(TAG, "Selective encrypted prefs removed for logout.");

        Intent intent = new Intent(context, LoginActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        context.startActivity(intent);
        
        Log.d(TAG, "Starting LoginActivity. Finishing MainActivity.");

        if (context instanceof android.app.Activity) {
            ((android.app.Activity) context).finish();
        }
    }
}