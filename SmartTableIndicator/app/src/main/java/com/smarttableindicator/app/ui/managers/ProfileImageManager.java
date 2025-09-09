package com.smarttableindicator.app.ui.managers;

import android.content.Context;
import android.content.Intent;
import android.content.UriPermission;
import android.net.Uri;
import android.util.Log;
import android.view.View;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.smarttableindicator.app.R;
import com.smarttableindicator.app.config.Constants;
import com.smarttableindicator.app.utils.storage.EncryptedPrefs;
import de.hdodenhof.circleimageview.CircleImageView;

import java.util.List;

public class ProfileImageManager {
    
    private static final String TAG = "ProfileImageManager";
    
    private final Context context;
    private final ActivityResultLauncher<Intent> pickImageLauncher;
    
    public ProfileImageManager(AppCompatActivity activity) {
        this.context = activity;
        this.pickImageLauncher = activity.registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == AppCompatActivity.RESULT_OK && result.getData() != null) {
                        Intent data = result.getData();
                        if (data.getData() != null) {
                            Uri imageUri = data.getData();
                            Log.d(TAG, "Image URI received: " + imageUri.toString());
                            handleImageSelection(imageUri);
                        } else {
                            Log.w(TAG, "data.getData() is null");
                        }
                    } else {
                        Log.d(TAG, "Image picking cancelled or failed. ResultCode: " + result.getResultCode());
                    }
                });
    }

    public View.OnClickListener setupProfileImageView(CircleImageView imageView, String staffName) {
        String currentStaffId = EncryptedPrefs.getString(context, Constants.KEY_STAFF_ID, null);
        
        if (currentStaffId != null) {
            loadProfileImage(imageView, currentStaffId);
        } else {
            Log.d(TAG, "setupProfileImageView: No staffId, showing default PFP.");
            imageView.setImageResource(R.drawable.ic_account_circle);
        }
        
        return v -> {
            String clickStaffId = EncryptedPrefs.getString(context, Constants.KEY_STAFF_ID, null);
            if (clickStaffId == null) {
                Toast.makeText(context, context.getString(R.string.login_to_set_profile), Toast.LENGTH_SHORT).show();
                return;
            }
            openImagePicker();
        };
    }

    private void loadProfileImage(CircleImageView imageView, String staffId) {
        String profilePicUriString = EncryptedPrefs.getString(context, Constants.KEY_PROFILE_PIC_URI_PREFIX + staffId, null);
        Log.d(TAG, "loadProfileImage: Loading PFP for staffId " + staffId + ". URI: " + profilePicUriString);
        
        if (profilePicUriString != null) {
            try {
                imageView.setImageURI(Uri.parse(profilePicUriString));
            } catch (Exception e) {
                Log.e(TAG, "Error setting profile image URI: " + profilePicUriString, e);
                imageView.setImageResource(R.drawable.ic_account_circle);
                EncryptedPrefs.remove(context, Constants.KEY_PROFILE_PIC_URI_PREFIX + staffId);
            }
        } else {
            imageView.setImageResource(R.drawable.ic_account_circle);
        }
    }

    private void openImagePicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        pickImageLauncher.launch(intent);
    }

    private void handleImageSelection(Uri imageUri) {
        try {
            final int takeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION;
            context.getContentResolver().takePersistableUriPermission(imageUri, takeFlags);
            Log.d(TAG, "Successfully took persistable URI permission for: " + imageUri.toString());

            String staffId = EncryptedPrefs.getString(context, Constants.KEY_STAFF_ID, null);

            if (staffId != null) {
                releaseOldUriPermission(staffId);
                saveNewProfileImage(staffId, imageUri);
            } else {
                Log.w(TAG, "handleImageSelection: StaffId is null, cannot save profile picture URI.");
                Toast.makeText(context, context.getString(R.string.profile_save_error), Toast.LENGTH_LONG).show();
            }
        } catch (SecurityException e) {
            Log.e(TAG, "SecurityException in handleImageSelection: " + e.getMessage(), e);
            Toast.makeText(context, context.getString(R.string.permission_error), Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Log.e(TAG, "Error processing image URI in handleImageSelection: " + e.getMessage(), e);
            Toast.makeText(context, context.getString(R.string.image_error), Toast.LENGTH_LONG).show();
        }
    }

    private void releaseOldUriPermission(String staffId) {
        String oldUriString = EncryptedPrefs.getString(context, Constants.KEY_PROFILE_PIC_URI_PREFIX + staffId, null);
        if (oldUriString != null) {
            try {
                Uri oldUri = Uri.parse(oldUriString);
                if ("content".equals(oldUri.getScheme())) {
                    List<UriPermission> persistedPermissions = context.getContentResolver().getPersistedUriPermissions();
                    for (UriPermission p : persistedPermissions) {
                        if (p.getUri().equals(oldUri) && p.isReadPermission()) {
                            context.getContentResolver().releasePersistableUriPermission(oldUri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                            Log.d(TAG, "Released permission for old URI: " + oldUriString);
                            break;
                        }
                    }
                }
            } catch (Exception e) {
                Log.e(TAG, "Error releasing old URI permission: " + oldUriString, e);
            }
        }
    }

    private void saveNewProfileImage(String staffId, Uri imageUri) {
        EncryptedPrefs.putString(context, Constants.KEY_PROFILE_PIC_URI_PREFIX + staffId, imageUri.toString());
        Log.d(TAG, "Saved new profile pic URI for staffId " + staffId + ": " + imageUri.toString());

        onProfileImageUpdated(imageUri);
    }

    public interface ProfileImageUpdateCallback {
        void onProfileImageUpdated(Uri newImageUri);
    }
    
    private ProfileImageUpdateCallback updateCallback;
    
    public void setProfileImageUpdateCallback(ProfileImageUpdateCallback callback) {
        this.updateCallback = callback;
    }

    protected void onProfileImageUpdated(Uri newImageUri) {
        Log.d(TAG, "Profile image updated: " + newImageUri);
        if (updateCallback != null) {
            updateCallback.onProfileImageUpdated(newImageUri);
        }
    }
}
