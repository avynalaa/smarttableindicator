package com.smarttableindicator.app.utils;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.security.crypto.EncryptedSharedPreferences;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

/**
 * Unit tests untuk EncryptedPrefs
 */
@RunWith(RobolectricTestRunner.class)
public class EncryptedPrefsTest {

    @Mock
    private SharedPreferences mockSharedPrefs;
    
    @Mock
    private SharedPreferences.Editor mockEditor;

    private Context context;
    private EncryptedPrefs encryptedPrefs;

    @Before
    public void setUp() {
        MockitoAnnotations.openMocks(this);
        context = RuntimeEnvironment.getApplication();
        
        // Mock SharedPreferences behavior
        when(mockSharedPrefs.edit()).thenReturn(mockEditor);
        when(mockEditor.putString(anyString(), anyString())).thenReturn(mockEditor);
        when(mockEditor.putBoolean(anyString(), anyBoolean())).thenReturn(mockEditor);
        when(mockEditor.remove(anyString())).thenReturn(mockEditor);
        when(mockEditor.clear()).thenReturn(mockEditor);
        when(mockEditor.commit()).thenReturn(true);
        doNothing().when(mockEditor).apply();
        
        // Create EncryptedPrefs instance for testing
        encryptedPrefs = new EncryptedPrefs(context);
        
        // Use reflection to inject mock SharedPreferences for testing
        try {
            java.lang.reflect.Field field = EncryptedPrefs.class.getDeclaredField("sharedPrefs");
            field.setAccessible(true);
            field.set(encryptedPrefs, mockSharedPrefs);
        } catch (Exception e) {
            fail("Failed to inject mock SharedPreferences: " + e.getMessage());
        }
    }

    @Test
    public void testGetInstance_Singleton() {
        EncryptedPrefs instance1 = EncryptedPrefs.getInstance(context);
        EncryptedPrefs instance2 = EncryptedPrefs.getInstance(context);
        
        assertSame("getInstance should return same instance", instance1, instance2);
    }

    @Test
    public void testStoreStaffCredentials() {
        String staffId = "STAFF001";
        String password = "password123";
        
        encryptedPrefs.storeStaffCredentials(staffId, password);
        
        verify(mockEditor).putString("encrypted_staff_id", staffId);
        verify(mockEditor).putString("encrypted_staff_password", password);
        verify(mockEditor).apply();
    }

    @Test
    public void testGetStaffId() {
        String expectedStaffId = "STAFF001";
        when(mockSharedPrefs.getString("encrypted_staff_id", null)).thenReturn(expectedStaffId);
        
        String actualStaffId = encryptedPrefs.getStaffId();
        
        assertEquals(expectedStaffId, actualStaffId);
        verify(mockSharedPrefs).getString("encrypted_staff_id", null);
    }

    @Test
    public void testGetStaffId_NotFound() {
        when(mockSharedPrefs.getString("encrypted_staff_id", null)).thenReturn(null);
        
        String staffId = encryptedPrefs.getStaffId();
        
        assertNull(staffId);
    }

    @Test
    public void testGetStaffPassword() {
        String expectedPassword = "password123";
        when(mockSharedPrefs.getString("encrypted_staff_password", null)).thenReturn(expectedPassword);
        
        String actualPassword = encryptedPrefs.getStaffPassword();
        
        assertEquals(expectedPassword, actualPassword);
        verify(mockSharedPrefs).getString("encrypted_staff_password", null);
    }

    @Test
    public void testGetStaffPassword_NotFound() {
        when(mockSharedPrefs.getString("encrypted_staff_password", null)).thenReturn(null);
        
        String password = encryptedPrefs.getStaffPassword();
        
        assertNull(password);
    }

    @Test
    public void testHasStaffCredentials_BothExist() {
        when(mockSharedPrefs.getString("encrypted_staff_id", null)).thenReturn("STAFF001");
        when(mockSharedPrefs.getString("encrypted_staff_password", null)).thenReturn("password123");
        
        boolean hasCredentials = encryptedPrefs.hasStaffCredentials();
        
        assertTrue(hasCredentials);
    }

    @Test
    public void testHasStaffCredentials_OnlyStaffIdExists() {
        when(mockSharedPrefs.getString("encrypted_staff_id", null)).thenReturn("STAFF001");
        when(mockSharedPrefs.getString("encrypted_staff_password", null)).thenReturn(null);
        
        boolean hasCredentials = encryptedPrefs.hasStaffCredentials();
        
        assertFalse(hasCredentials);
    }

    @Test
    public void testHasStaffCredentials_OnlyPasswordExists() {
        when(mockSharedPrefs.getString("encrypted_staff_id", null)).thenReturn(null);
        when(mockSharedPrefs.getString("encrypted_staff_password", null)).thenReturn("password123");
        
        boolean hasCredentials = encryptedPrefs.hasStaffCredentials();
        
        assertFalse(hasCredentials);
    }

    @Test
    public void testHasStaffCredentials_NeitherExists() {
        when(mockSharedPrefs.getString("encrypted_staff_id", null)).thenReturn(null);
        when(mockSharedPrefs.getString("encrypted_staff_password", null)).thenReturn(null);
        
        boolean hasCredentials = encryptedPrefs.hasStaffCredentials();
        
        assertFalse(hasCredentials);
    }

    @Test
    public void testClearStaffCredentials() {
        encryptedPrefs.clearStaffCredentials();
        
        verify(mockEditor).remove("encrypted_staff_id");
        verify(mockEditor).remove("encrypted_staff_password");
        verify(mockEditor).apply();
    }

    @Test
    public void testStoreProfilePictureUri() {
        String uri = "content://media/external/images/media/12345";
        
        encryptedPrefs.storeProfilePictureUri(uri);
        
        verify(mockEditor).putString("encrypted_profile_picture_uri", uri);
        verify(mockEditor).apply();
    }

    @Test
    public void testStoreProfilePictureUri_Null() {
        encryptedPrefs.storeProfilePictureUri(null);
        
        verify(mockEditor).remove("encrypted_profile_picture_uri");
        verify(mockEditor).apply();
    }

    @Test
    public void testGetProfilePictureUri() {
        String expectedUri = "content://media/external/images/media/12345";
        when(mockSharedPrefs.getString("encrypted_profile_picture_uri", null)).thenReturn(expectedUri);
        
        String actualUri = encryptedPrefs.getProfilePictureUri();
        
        assertEquals(expectedUri, actualUri);
        verify(mockSharedPrefs).getString("encrypted_profile_picture_uri", null);
    }

    @Test
    public void testGetProfilePictureUri_NotFound() {
        when(mockSharedPrefs.getString("encrypted_profile_picture_uri", null)).thenReturn(null);
        
        String uri = encryptedPrefs.getProfilePictureUri();
        
        assertNull(uri);
    }

    @Test
    public void testStoreBiometricEnabled() {
        encryptedPrefs.storeBiometricEnabled(true);
        
        verify(mockEditor).putBoolean("encrypted_biometric_enabled", true);
        verify(mockEditor).apply();
    }

    @Test
    public void testIsBiometricEnabled_True() {
        when(mockSharedPrefs.getBoolean("encrypted_biometric_enabled", false)).thenReturn(true);
        
        boolean isEnabled = encryptedPrefs.isBiometricEnabled();
        
        assertTrue(isEnabled);
        verify(mockSharedPrefs).getBoolean("encrypted_biometric_enabled", false);
    }

    @Test
    public void testIsBiometricEnabled_False() {
        when(mockSharedPrefs.getBoolean("encrypted_biometric_enabled", false)).thenReturn(false);
        
        boolean isEnabled = encryptedPrefs.isBiometricEnabled();
        
        assertFalse(isEnabled);
    }

    @Test
    public void testIsBiometricEnabled_DefaultValue() {
        // When no value is stored, should return default false
        when(mockSharedPrefs.getBoolean("encrypted_biometric_enabled", false)).thenReturn(false);
        
        boolean isEnabled = encryptedPrefs.isBiometricEnabled();
        
        assertFalse(isEnabled);
    }

    @Test
    public void testStoreLastSyncTimestamp() {
        long timestamp = System.currentTimeMillis();
        
        encryptedPrefs.storeLastSyncTimestamp(timestamp);
        
        verify(mockEditor).putString("encrypted_last_sync_timestamp", String.valueOf(timestamp));
        verify(mockEditor).apply();
    }

    @Test
    public void testGetLastSyncTimestamp() {
        long expectedTimestamp = 1692024000000L;
        when(mockSharedPrefs.getString("encrypted_last_sync_timestamp", "0"))
                .thenReturn(String.valueOf(expectedTimestamp));
        
        long actualTimestamp = encryptedPrefs.getLastSyncTimestamp();
        
        assertEquals(expectedTimestamp, actualTimestamp);
    }

    @Test
    public void testGetLastSyncTimestamp_NotFound() {
        when(mockSharedPrefs.getString("encrypted_last_sync_timestamp", "0")).thenReturn("0");
        
        long timestamp = encryptedPrefs.getLastSyncTimestamp();
        
        assertEquals(0L, timestamp);
    }

    @Test
    public void testGetLastSyncTimestamp_InvalidFormat() {
        when(mockSharedPrefs.getString("encrypted_last_sync_timestamp", "0")).thenReturn("invalid");
        
        long timestamp = encryptedPrefs.getLastSyncTimestamp();
        
        assertEquals(0L, timestamp);
    }

    @Test
    public void testClearAll() {
        encryptedPrefs.clearAll();
        
        verify(mockEditor).clear();
        verify(mockEditor).apply();
    }

    @Test
    public void testStoreString() {
        String key = "test_key";
        String value = "test_value";
        
        encryptedPrefs.storeString(key, value);
        
        verify(mockEditor).putString(key, value);
        verify(mockEditor).apply();
    }

    @Test
    public void testGetString() {
        String key = "test_key";
        String expectedValue = "test_value";
        String defaultValue = "default";
        
        when(mockSharedPrefs.getString(key, defaultValue)).thenReturn(expectedValue);
        
        String actualValue = encryptedPrefs.getString(key, defaultValue);
        
        assertEquals(expectedValue, actualValue);
        verify(mockSharedPrefs).getString(key, defaultValue);
    }

    @Test
    public void testStoreBoolean() {
        String key = "test_boolean_key";
        boolean value = true;
        
        encryptedPrefs.storeBoolean(key, value);
        
        verify(mockEditor).putBoolean(key, value);
        verify(mockEditor).apply();
    }

    @Test
    public void testGetBoolean() {
        String key = "test_boolean_key";
        boolean expectedValue = true;
        boolean defaultValue = false;
        
        when(mockSharedPrefs.getBoolean(key, defaultValue)).thenReturn(expectedValue);
        
        boolean actualValue = encryptedPrefs.getBoolean(key, defaultValue);
        
        assertEquals(expectedValue, actualValue);
        verify(mockSharedPrefs).getBoolean(key, defaultValue);
    }

    @Test
    public void testRemove() {
        String key = "test_key";
        
        encryptedPrefs.remove(key);
        
        verify(mockEditor).remove(key);
        verify(mockEditor).apply();
    }

    @Test
    public void testCompleteWorkflow() {
        // Test complete workflow: store credentials, check, clear
        String staffId = "STAFF001";
        String password = "password123";
        
        // Store credentials
        encryptedPrefs.storeStaffCredentials(staffId, password);
        verify(mockEditor).putString("encrypted_staff_id", staffId);
        verify(mockEditor).putString("encrypted_staff_password", password);
        
        // Setup mock to return stored values
        when(mockSharedPrefs.getString("encrypted_staff_id", null)).thenReturn(staffId);
        when(mockSharedPrefs.getString("encrypted_staff_password", null)).thenReturn(password);
        
        // Check credentials exist
        assertTrue(encryptedPrefs.hasStaffCredentials());
        assertEquals(staffId, encryptedPrefs.getStaffId());
        assertEquals(password, encryptedPrefs.getStaffPassword());
        
        // Clear credentials
        encryptedPrefs.clearStaffCredentials();
        verify(mockEditor).remove("encrypted_staff_id");
        verify(mockEditor).remove("encrypted_staff_password");
    }
}
