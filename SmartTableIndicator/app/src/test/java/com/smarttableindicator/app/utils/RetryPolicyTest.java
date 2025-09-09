package com.smarttableindicator.app.utils;

import static org.junit.Assert.*;

import com.smarttableindicator.app.core.AppError;

import org.junit.Test;

/**
 * Unit tests untuk RetryPolicy
 */
public class RetryPolicyTest {

    @Test
    public void testForNetwork_DefaultConfiguration() {
        RetryPolicy policy = RetryPolicy.forNetwork();
        
        assertEquals(3, policy.getMaxAttempts());
        assertEquals(1, policy.getCurrentAttempt());
        assertEquals(1000, policy.getBaseDelayMs());
        assertEquals(2.0, policy.getBackoffMultiplier(), 0.01);
        assertEquals(10000, policy.getMaxDelayMs());
    }

    @Test
    public void testForCritical_DefaultConfiguration() {
        RetryPolicy policy = RetryPolicy.forCritical();
        
        assertEquals(5, policy.getMaxAttempts());
        assertEquals(1, policy.getCurrentAttempt());
        assertEquals(2000, policy.getBaseDelayMs());
        assertEquals(2.0, policy.getBackoffMultiplier(), 0.01);
        assertEquals(30000, policy.getMaxDelayMs());
    }

    @Test
    public void testForFirebase_DefaultConfiguration() {
        RetryPolicy policy = RetryPolicy.forFirebase();
        
        assertEquals(3, policy.getMaxAttempts());
        assertEquals(1, policy.getCurrentAttempt());
        assertEquals(1500, policy.getBaseDelayMs());
        assertEquals(1.5, policy.getBackoffMultiplier(), 0.01);
        assertEquals(15000, policy.getMaxDelayMs());
    }

    @Test
    public void testCustomConfiguration() {
        RetryPolicy policy = new RetryPolicy.Builder()
                .maxAttempts(4)
                .baseDelay(500)
                .backoffMultiplier(3.0)
                .maxDelay(20000)
                .build();
        
        assertEquals(4, policy.getMaxAttempts());
        assertEquals(1, policy.getCurrentAttempt());
        assertEquals(500, policy.getBaseDelayMs());
        assertEquals(3.0, policy.getBackoffMultiplier(), 0.01);
        assertEquals(20000, policy.getMaxDelayMs());
    }

    @Test
    public void testShouldRetry_NetworkError() {
        RetryPolicy policy = RetryPolicy.forNetwork();
        AppError networkError = new AppError(AppError.ErrorType.NETWORK, "Koneksi terputus", null);
        
        assertTrue(policy.shouldRetry(networkError));
    }

    @Test
    public void testShouldRetry_TimeoutError() {
        RetryPolicy policy = RetryPolicy.forNetwork();
        AppError timeoutError = new AppError(AppError.ErrorType.TIMEOUT, "Timeout", null);
        
        assertTrue(policy.shouldRetry(timeoutError));
    }

    @Test
    public void testShouldRetry_ValidationError() {
        RetryPolicy policy = RetryPolicy.forNetwork();
        AppError validationError = new AppError(AppError.ErrorType.VALIDATION, "Data tidak valid", null);
        
        assertFalse(policy.shouldRetry(validationError));
    }

    @Test
    public void testShouldRetry_AuthenticationError() {
        RetryPolicy policy = RetryPolicy.forNetwork();
        AppError authError = new AppError(AppError.ErrorType.AUTHENTICATION, "Tidak terautentikasi", null);
        
        assertFalse(policy.shouldRetry(authError));
    }

    @Test
    public void testShouldRetry_PermissionError() {
        RetryPolicy policy = RetryPolicy.forNetwork();
        AppError permissionError = new AppError(AppError.ErrorType.PERMISSION, "Tidak ada izin", null);
        
        assertFalse(policy.shouldRetry(permissionError));
    }

    @Test
    public void testNextAttempt_ExponentialBackoff() {
        RetryPolicy policy = new RetryPolicy.Builder()
                .maxAttempts(4)
                .baseDelay(1000)
                .backoffMultiplier(2.0)
                .maxDelay(10000)
                .build();
        
        // First attempt - should return base delay
        long delay1 = policy.nextAttempt();
        assertEquals(1000, delay1);
        assertEquals(2, policy.getCurrentAttempt());
        
        // Second attempt - should be baseDelay * backoffMultiplier
        long delay2 = policy.nextAttempt();
        assertEquals(2000, delay2);
        assertEquals(3, policy.getCurrentAttempt());
        
        // Third attempt - should be baseDelay * backoffMultiplier^2
        long delay3 = policy.nextAttempt();
        assertEquals(4000, delay3);
        assertEquals(4, policy.getCurrentAttempt());
    }

    @Test
    public void testNextAttempt_MaxDelayLimit() {
        RetryPolicy policy = new RetryPolicy.Builder()
                .maxAttempts(5)
                .baseDelay(5000)
                .backoffMultiplier(3.0)
                .maxDelay(10000) // Max delay is 10 seconds
                .build();
        
        // First attempt - base delay
        long delay1 = policy.nextAttempt();
        assertEquals(5000, delay1);
        
        // Second attempt - would be 15000 but capped at maxDelay
        long delay2 = policy.nextAttempt();
        assertEquals(10000, delay2);
        
        // Third attempt - still capped at maxDelay
        long delay3 = policy.nextAttempt();
        assertEquals(10000, delay3);
    }

    @Test
    public void testShouldRetry_ExceedsMaxAttempts() {
        RetryPolicy policy = new RetryPolicy.Builder()
                .maxAttempts(2)
                .build();
        
        AppError networkError = new AppError(AppError.ErrorType.NETWORK, "Network error", null);
        
        // First retry - should be allowed
        assertTrue(policy.shouldRetry(networkError));
        policy.nextAttempt();
        
        // Second retry - should be allowed (we're at attempt 2, max is 2)
        assertTrue(policy.shouldRetry(networkError));
        policy.nextAttempt();
        
        // Third retry - should not be allowed (we're at attempt 3, max is 2)
        assertFalse(policy.shouldRetry(networkError));
    }

    @Test
    public void testReset() {
        RetryPolicy policy = RetryPolicy.forNetwork();
        
        // Make some attempts
        policy.nextAttempt();
        policy.nextAttempt();
        assertEquals(3, policy.getCurrentAttempt());
        
        // Reset should bring back to attempt 1
        policy.reset();
        assertEquals(1, policy.getCurrentAttempt());
    }

    @Test
    public void testBuilderValidation_InvalidMaxAttempts() {
        try {
            new RetryPolicy.Builder().maxAttempts(0).build();
            fail("Should throw IllegalArgumentException for invalid maxAttempts");
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains("maxAttempts"));
        }
    }

    @Test
    public void testBuilderValidation_InvalidBaseDelay() {
        try {
            new RetryPolicy.Builder().baseDelay(-1).build();
            fail("Should throw IllegalArgumentException for invalid baseDelay");
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains("baseDelayMs"));
        }
    }

    @Test
    public void testBuilderValidation_InvalidBackoffMultiplier() {
        try {
            new RetryPolicy.Builder().backoffMultiplier(0.5).build();
            fail("Should throw IllegalArgumentException for invalid backoffMultiplier");
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains("backoffMultiplier"));
        }
    }

    @Test
    public void testBuilderValidation_InvalidMaxDelay() {
        try {
            new RetryPolicy.Builder().maxDelay(500).baseDelay(1000).build();
            fail("Should throw IllegalArgumentException when maxDelay < baseDelay");
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains("maxDelayMs"));
        }
    }

    @Test
    public void testShouldRetry_NullError() {
        RetryPolicy policy = RetryPolicy.forNetwork();
        assertFalse(policy.shouldRetry(null));
    }

    @Test
    public void testFirebasePolicy_SpecialHandling() {
        RetryPolicy policy = RetryPolicy.forFirebase();
        
        // Firebase errors should be retryable
        AppError firebaseError = new AppError(AppError.ErrorType.FIREBASE, "Firebase error", null);
        assertTrue(policy.shouldRetry(firebaseError));
        
        // But not all Firebase errors
        AppError validationError = new AppError(AppError.ErrorType.VALIDATION, "Invalid data", null);
        assertFalse(policy.shouldRetry(validationError));
    }
}