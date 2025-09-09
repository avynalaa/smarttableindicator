package com.smarttableindicator.app.repository;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.google.android.gms.tasks.Task;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.smarttableindicator.app.core.AppError;
import com.smarttableindicator.app.core.AppResult;
import com.smarttableindicator.app.core.ErrorMapper;
import com.smarttableindicator.app.utils.network.NetworkManager;
import com.smarttableindicator.app.utils.RetryPolicy;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public abstract class BaseFirebaseRepository {
    
    private static final String TAG = "BaseFirebaseRepository";
    private static final long DEFAULT_TIMEOUT_MS = 10000; 
    
    protected final NetworkManager networkManager;
    private final Handler mainHandler;
    
    public BaseFirebaseRepository(NetworkManager networkManager) {
        this.networkManager = networkManager;
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    protected <T> CompletableFuture<AppResult<T>> executeWithRetry(
            FirebaseOperation<T> operation,
            RetryPolicy retryPolicy,
            long timeoutMs) {
        
        CompletableFuture<AppResult<T>> future = new CompletableFuture<>();
        
        if (!networkManager.isNetworkAvailable()) {
            AppError networkError = ErrorMapper.mapNetworkError(false);
            future.complete(AppResult.error(networkError));
            return future;
        }
        
        executeAttempt(operation, retryPolicy, timeoutMs, future);
        return future;
    }

    protected <T> CompletableFuture<AppResult<T>> execute(FirebaseOperation<T> operation) {
        return executeWithRetry(operation, RetryPolicy.forFirebase(), DEFAULT_TIMEOUT_MS);
    }

    private <T> void executeAttempt(
            FirebaseOperation<T> operation,
            RetryPolicy retryPolicy,
            long timeoutMs,
            CompletableFuture<AppResult<T>> future) {
        
        Log.d(TAG, "executeAttempt: attempt " + retryPolicy.getCurrentAttempt() + "/" + retryPolicy.getMaxAttempts());
        
        try {
            Task<T> task = operation.execute();

            Handler timeoutHandler = new Handler(Looper.getMainLooper());
            Runnable timeoutRunnable = () -> {
                if (!future.isDone()) {
                    Log.w(TAG, "Operation timed out after " + timeoutMs + "ms");
                    AppError timeoutError = new AppError(
                        AppError.ErrorType.NETWORK,
                        "Operasi timeout. Silakan coba lagi.",
                        new TimeoutException("Operation timed out after " + timeoutMs + "ms")
                    );
                    
                    if (retryPolicy.shouldRetry(timeoutError)) {
                        long delay = retryPolicy.nextAttempt();
                        scheduleRetry(operation, retryPolicy, timeoutMs, future, delay);
                    } else {
                        future.complete(AppResult.error(timeoutError));
                    }
                }
            };
            
            timeoutHandler.postDelayed(timeoutRunnable, timeoutMs);

            task.addOnSuccessListener(result -> {
                timeoutHandler.removeCallbacks(timeoutRunnable);
                if (!future.isDone()) {
                    Log.d(TAG, "Operation succeeded on attempt " + retryPolicy.getCurrentAttempt());
                    future.complete(AppResult.success(result));
                }
            }).addOnFailureListener(exception -> {
                timeoutHandler.removeCallbacks(timeoutRunnable);
                if (!future.isDone()) {
                    handleFailure(exception, operation, retryPolicy, timeoutMs, future);
                }
            });
            
        } catch (Exception e) {
            Log.e(TAG, "Exception during operation execution", e);
            handleFailure(e, operation, retryPolicy, timeoutMs, future);
        }
    }

    private <T> void handleFailure(
            Exception exception,
            FirebaseOperation<T> operation,
            RetryPolicy retryPolicy,
            long timeoutMs,
            CompletableFuture<AppResult<T>> future) {
        
        Log.w(TAG, "Operation failed on attempt " + retryPolicy.getCurrentAttempt(), exception);
        
        AppError appError = ErrorMapper.mapException(exception);

        if (retryPolicy.shouldRetry(appError) && networkManager.isNetworkAvailable()) {
            long delay = retryPolicy.nextAttempt();
            Log.d(TAG, "Scheduling retry in " + delay + "ms");
            scheduleRetry(operation, retryPolicy, timeoutMs, future, delay);
        } else {
            Log.d(TAG, "Not retrying - exhausted attempts or non-retryable error");
            future.complete(AppResult.error(appError));
        }
    }

    private <T> void scheduleRetry(
            FirebaseOperation<T> operation,
            RetryPolicy retryPolicy,
            long timeoutMs,
            CompletableFuture<AppResult<T>> future,
            long delayMs) {
        
        mainHandler.postDelayed(() -> {
            if (!future.isDone()) {
                
                if (networkManager.isNetworkAvailable()) {
                    executeAttempt(operation, retryPolicy, timeoutMs, future);
                } else {
                    AppError networkError = ErrorMapper.mapNetworkError(false);
                    future.complete(AppResult.error(networkError));
                }
            }
        }, delayMs);
    }

    protected <T> CompletableFuture<AppResult<T>> executeWrite(FirebaseOperation<T> operation) {
        return executeWithRetry(operation, RetryPolicy.forCritical(), DEFAULT_TIMEOUT_MS);
    }

    protected <T> CompletableFuture<AppResult<T>> executeRead(FirebaseOperation<T> operation) {
        return executeWithRetry(operation, RetryPolicy.forNetwork(), DEFAULT_TIMEOUT_MS);
    }

    protected AppError handleDatabaseError(DatabaseError databaseError) {
        return ErrorMapper.mapDatabaseError(databaseError);
    }

    @FunctionalInterface
    protected interface FirebaseOperation<T> {
        Task<T> execute() throws Exception;
    }

    protected FirebaseOperation<Void> writeOperation(DatabaseReference reference, Object value) {
        return () -> reference.setValue(value);
    }

    protected FirebaseOperation<Void> updateOperation(DatabaseReference reference, java.util.Map<String, Object> updates) {
        return () -> reference.updateChildren(updates);
    }

    protected FirebaseOperation<Void> removeOperation(DatabaseReference reference) {
        return () -> reference.removeValue();
    }
}