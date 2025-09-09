package com.smarttableindicator.app.core;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import com.google.firebase.database.DatabaseError;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;

import java.net.UnknownHostException;
import java.util.concurrent.TimeoutException;

/**
 * Unit tests untuk ErrorMapper
 */
@RunWith(MockitoJUnitRunner.class)
public class ErrorMapperTest {

    @Mock
    private DatabaseError mockDatabaseError;

    @Test
    public void testMapNetworkError_NoConnection() {
        AppError error = ErrorMapper.mapNetworkError(false);
        
        assertEquals(AppError.ErrorType.NETWORK, error.getType());
        assertEquals("Tidak ada koneksi internet. Periksa koneksi Anda.", error.getMessage());
        assertNull(error.getCause());
    }

    @Test
    public void testMapNetworkError_WithConnection() {
        AppError error = ErrorMapper.mapNetworkError(true);
        
        assertEquals(AppError.ErrorType.NETWORK, error.getType());
        assertEquals("Masalah jaringan terdeteksi. Silakan coba lagi.", error.getMessage());
        assertNull(error.getCause());
    }

    @Test
    public void testMapDatabaseError_NetworkUnavailable() {
        when(mockDatabaseError.getCode()).thenReturn(DatabaseError.NETWORK_ERROR);
        when(mockDatabaseError.getMessage()).thenReturn("Network error");
        when(mockDatabaseError.toException()).thenReturn(new RuntimeException("Network error"));

        AppError error = ErrorMapper.mapDatabaseError(mockDatabaseError);
        
        assertEquals(AppError.ErrorType.NETWORK, error.getType());
        assertEquals("Koneksi ke server terputus. Periksa koneksi internet.", error.getMessage());
        assertNotNull(error.getCause());
    }

    @Test
    public void testMapDatabaseError_PermissionDenied() {
        when(mockDatabaseError.getCode()).thenReturn(DatabaseError.PERMISSION_DENIED);
        when(mockDatabaseError.getMessage()).thenReturn("Permission denied");
        when(mockDatabaseError.toException()).thenReturn(new RuntimeException("Permission denied"));

        AppError error = ErrorMapper.mapDatabaseError(mockDatabaseError);
        
        assertEquals(AppError.ErrorType.PERMISSION, error.getType());
        assertEquals("Anda tidak memiliki izin untuk mengakses data ini.", error.getMessage());
        assertNotNull(error.getCause());
    }

    @Test
    public void testMapDatabaseError_UserCodeException() {
        when(mockDatabaseError.getCode()).thenReturn(DatabaseError.USER_CODE_EXCEPTION);
        when(mockDatabaseError.getMessage()).thenReturn("User code exception");
        when(mockDatabaseError.toException()).thenReturn(new RuntimeException("User code exception"));

        AppError error = ErrorMapper.mapDatabaseError(mockDatabaseError);
        
        assertEquals(AppError.ErrorType.FIREBASE, error.getType());
        assertEquals("Kesalahan dalam pemrosesan data: User code exception", error.getMessage());
        assertNotNull(error.getCause());
    }

    @Test
    public void testMapDatabaseError_UnknownError() {
        when(mockDatabaseError.getCode()).thenReturn(-999); // Unknown error code
        when(mockDatabaseError.getMessage()).thenReturn("Unknown error");
        when(mockDatabaseError.toException()).thenReturn(new RuntimeException("Unknown error"));

        AppError error = ErrorMapper.mapDatabaseError(mockDatabaseError);
        
        assertEquals(AppError.ErrorType.FIREBASE, error.getType());
        assertEquals("Terjadi kesalahan database: Unknown error", error.getMessage());
        assertNotNull(error.getCause());
    }

    @Test
    public void testMapException_UnknownHostException() {
        UnknownHostException exception = new UnknownHostException("Unable to resolve host");
        
        AppError error = ErrorMapper.mapException(exception);
        
        assertEquals(AppError.ErrorType.NETWORK, error.getType());
        assertEquals("Tidak dapat terhubung ke server. Periksa koneksi internet.", error.getMessage());
        assertEquals(exception, error.getCause());
    }

    @Test
    public void testMapException_TimeoutException() {
        TimeoutException exception = new TimeoutException("Operation timed out");
        
        AppError error = ErrorMapper.mapException(exception);
        
        assertEquals(AppError.ErrorType.TIMEOUT, error.getType());
        assertEquals("Operasi timeout. Silakan coba lagi.", error.getMessage());
        assertEquals(exception, error.getCause());
    }

    @Test
    public void testMapException_SecurityException() {
        SecurityException exception = new SecurityException("Access denied");
        
        AppError error = ErrorMapper.mapException(exception);
        
        assertEquals(AppError.ErrorType.PERMISSION, error.getType());
        assertEquals("Akses ditolak. Periksa izin aplikasi.", error.getMessage());
        assertEquals(exception, error.getCause());
    }

    @Test
    public void testMapException_IllegalArgumentException() {
        IllegalArgumentException exception = new IllegalArgumentException("Invalid argument");
        
        AppError error = ErrorMapper.mapException(exception);
        
        assertEquals(AppError.ErrorType.VALIDATION, error.getType());
        assertEquals("Data tidak valid: Invalid argument", error.getMessage());
        assertEquals(exception, error.getCause());
    }

    @Test
    public void testMapException_GenericException() {
        RuntimeException exception = new RuntimeException("Something went wrong");
        
        AppError error = ErrorMapper.mapException(exception);
        
        assertEquals(AppError.ErrorType.UNKNOWN, error.getType());
        assertEquals("Terjadi kesalahan yang tidak terduga: Something went wrong", error.getMessage());
        assertEquals(exception, error.getCause());
    }

    @Test
    public void testMapException_NullException() {
        AppError error = ErrorMapper.mapException(null);
        
        assertEquals(AppError.ErrorType.UNKNOWN, error.getType());
        assertEquals("Terjadi kesalahan yang tidak diketahui.", error.getMessage());
        assertNull(error.getCause());
    }

    @Test
    public void testMapDatabaseError_NullError() {
        AppError error = ErrorMapper.mapDatabaseError(null);
        
        assertEquals(AppError.ErrorType.FIREBASE, error.getType());
        assertEquals("Kesalahan database yang tidak diketahui.", error.getMessage());
        assertNull(error.getCause());
    }
}