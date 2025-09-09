package com.smarttableindicator.app.utils;

import android.util.Log;

import com.smarttableindicator.app.core.AppError;

public class RetryPolicy {
    
    private static final String TAG = "RetryPolicy";
    
    private final int maxAttempts;
    private final long baseDelayMs;
    private final long maxDelayMs;
    private final double backoffMultiplier;
    
    private int currentAttempt = 0;

    public RetryPolicy() {
        this(3, 1000, 30000, 2.0);
    }

    public RetryPolicy(int maxAttempts, long baseDelayMs, long maxDelayMs, double backoffMultiplier) {
        this.maxAttempts = Math.max(1, maxAttempts);
        this.baseDelayMs = Math.max(100, baseDelayMs);
        this.maxDelayMs = Math.max(this.baseDelayMs, maxDelayMs);
        this.backoffMultiplier = Math.max(1.0, backoffMultiplier);
        
        Log.d(TAG, "RetryPolicy created: maxAttempts=" + this.maxAttempts + 
              ", baseDelayMs=" + this.baseDelayMs + 
              ", maxDelayMs=" + this.maxDelayMs + 
              ", backoffMultiplier=" + this.backoffMultiplier);
    }

    public boolean shouldRetry() {
        boolean canRetry = currentAttempt < maxAttempts;
        Log.d(TAG, "shouldRetry: attempt " + currentAttempt + "/" + maxAttempts + " = " + canRetry);
        return canRetry;
    }

    public boolean shouldRetry(AppError appError) {
        if (!shouldRetry()) {
            return false;
        }
        
        if (appError == null) {
            Log.w(TAG, "shouldRetry: appError is null, allowing retry");
            return true;
        }

        switch (appError.getType()) {
            case FIREBASE_AUTH:
            case VALIDATION:
                Log.d(TAG, "shouldRetry: Not retrying " + appError.getType() + " error");
                return false;
            case NETWORK:
            case FIREBASE_DATABASE:
            case UNKNOWN:
            default:
                Log.d(TAG, "shouldRetry: Allowing retry for " + appError.getType() + " error");
                return true;
        }
    }

    public long getRetryDelay() {
        long delay = calculateRetryDelay(currentAttempt, baseDelayMs);
        Log.d(TAG, "getRetryDelay: attempt " + currentAttempt + " delay=" + delay + "ms");
        return delay;
    }

    public long nextAttempt() {
        long delay = getRetryDelay();
        currentAttempt++;
        Log.d(TAG, "nextAttempt: incremented to " + currentAttempt + ", delay was " + delay + "ms");
        return delay;
    }

    public void reset() {
        Log.d(TAG, "reset: resetting attempt counter from " + currentAttempt + " to 0");
        currentAttempt = 0;
    }

    public int getCurrentAttempt() {
        return currentAttempt;
    }

    public int getMaxAttempts() {
        return maxAttempts;
    }

    public boolean isExhausted() {
        boolean exhausted = currentAttempt >= maxAttempts;
        Log.d(TAG, "isExhausted: " + exhausted + " (attempt " + currentAttempt + "/" + maxAttempts + ")");
        return exhausted;
    }

    public long calculateRetryDelay(int attemptCount, long baseDelayMs) {
        if (attemptCount < 0) {
            return baseDelayMs;
        }

        int safeExponent = Math.min(attemptCount, 10);
        double multiplier = Math.pow(backoffMultiplier, safeExponent);
        long delay = Math.round(baseDelayMs * multiplier);

        delay = Math.min(delay, maxDelayMs);
        
        Log.v(TAG, "calculateRetryDelay: attempt=" + attemptCount + 
              ", baseDelay=" + baseDelayMs + 
              ", multiplier=" + multiplier + 
              ", calculatedDelay=" + delay);
        
        return delay;
    }

    public static RetryPolicy forNetwork() {
        return new RetryPolicy(3, 2000, 30000, 2.0);
    }

    public static RetryPolicy forFirebase() {
        return new RetryPolicy(4, 1000, 15000, 1.5);
    }

    public static RetryPolicy forCritical() {
        return new RetryPolicy(5, 500, 10000, 1.8);
    }
    
    @Override
    public String toString() {
        return "RetryPolicy{" +
                "maxAttempts=" + maxAttempts +
                ", baseDelayMs=" + baseDelayMs +
                ", maxDelayMs=" + maxDelayMs +
                ", backoffMultiplier=" + backoffMultiplier +
                ", currentAttempt=" + currentAttempt +
                '}';
    }
}