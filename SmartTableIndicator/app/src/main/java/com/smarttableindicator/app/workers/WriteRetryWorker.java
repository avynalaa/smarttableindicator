package com.smarttableindicator.app.workers;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.work.Data;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.smarttableindicator.app.core.AppError;
import com.smarttableindicator.app.core.AppResult;
import com.smarttableindicator.app.core.ErrorMapper;
import com.smarttableindicator.app.repository.BaseFirebaseRepository;
import com.smarttableindicator.app.utils.network.NetworkManager;
import com.smarttableindicator.app.utils.RetryPolicy;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public class WriteRetryWorker extends Worker {
    
    private static final String TAG = "WriteRetryWorker";
    private static final long OPERATION_TIMEOUT_MS = 30000; 

    public static final String KEY_DATABASE_PATH = "database_path";
    public static final String KEY_OPERATION_TYPE = "operation_type";
    public static final String KEY_DATA_JSON = "data_json";
    public static final String KEY_RETRY_ATTEMPT = "retry_attempt";
    public static final String KEY_MAX_RETRIES = "max_retries";

    public static final String OP_WRITE = "write";
    public static final String OP_UPDATE = "update";
    public static final String OP_DELETE = "delete";
    
    private final FirebaseRetryRepository repository;
    
    public WriteRetryWorker(@NonNull Context context, @NonNull WorkerParameters workerParams) {
        super(context, workerParams);
        NetworkManager networkManager = new NetworkManager(context);
        this.repository = new FirebaseRetryRepository(networkManager);
    }
    
    @NonNull
    @Override
    public Result doWork() {
        Log.d(TAG, "WriteRetryWorker started with attempt " + getRunAttemptCount());
        
        try {
            
            Data inputData = getInputData();
            String databasePath = inputData.getString(KEY_DATABASE_PATH);
            String operationType = inputData.getString(KEY_OPERATION_TYPE);
            String dataJson = inputData.getString(KEY_DATA_JSON);
            int retryAttempt = inputData.getInt(KEY_RETRY_ATTEMPT, 0);
            int maxRetries = inputData.getInt(KEY_MAX_RETRIES, 3);
            
            if (databasePath == null || operationType == null) {
                Log.e(TAG, "Missing required parameters: databasePath or operationType");
                return Result.failure();
            }
            
            Log.d(TAG, "Executing " + operationType + " operation for path: " + databasePath + 
                      " (attempt " + retryAttempt + "/" + maxRetries + ")");

            if (retryAttempt >= maxRetries) {
                Log.w(TAG, "Maximum retry attempts exceeded for " + databasePath);
                return Result.failure();
            }

            CompletableFuture<AppResult<Void>> future = executeOperation(databasePath, operationType, dataJson);
            
            try {
                AppResult<Void> result = future.get(OPERATION_TIMEOUT_MS, TimeUnit.MILLISECONDS);
                
                if (result.isSuccess()) {
                    Log.d(TAG, "Operation succeeded for " + databasePath);
                    return Result.success();
                } else {
                    AppError error = result.getError();
                    Log.w(TAG, "Operation failed: " + error.getMessage());

                    if (shouldRetryError(error) && retryAttempt < maxRetries) {
                        Log.d(TAG, "Scheduling retry for " + databasePath);
                        return Result.retry();
                    } else {
                        Log.e(TAG, "Operation failed permanently for " + databasePath + ": " + error.getMessage());
                        return Result.failure();
                    }
                }
                
            } catch (TimeoutException e) {
                Log.w(TAG, "Operation timed out for " + databasePath);
                return retryAttempt < maxRetries ? Result.retry() : Result.failure();
            } catch (ExecutionException e) {
                Log.e(TAG, "Operation execution failed for " + databasePath, e);
                return Result.failure();
            }
            
        } catch (Exception e) {
            Log.e(TAG, "Unexpected error in WriteRetryWorker", e);
            return Result.failure();
        }
    }

    private CompletableFuture<AppResult<Void>> executeOperation(String databasePath, String operationType, String dataJson) {
        DatabaseReference reference = FirebaseDatabase.getInstance().getReference(databasePath);
        
        switch (operationType) {
            case OP_WRITE:
                if (dataJson != null) {
                    Object data = parseJsonData(dataJson);
                    return repository.executeWriteOperation(repository.writeOperation(reference, data));
                } else {
                    Log.e(TAG, "Write operation requires data");
                    CompletableFuture<AppResult<Void>> future = new CompletableFuture<>();
                    AppError error = new AppError(AppError.ErrorType.VALIDATION, "Data required for write operation", null);
                    future.complete(AppResult.error(error));
                    return future;
                }
                
            case OP_UPDATE:
                if (dataJson != null) {
                    Map<String, Object> updates = parseJsonUpdates(dataJson);
                    return repository.executeWriteOperation(repository.updateOperation(reference, updates));
                } else {
                    Log.e(TAG, "Update operation requires data");
                    CompletableFuture<AppResult<Void>> future = new CompletableFuture<>();
                    AppError error = new AppError(AppError.ErrorType.VALIDATION, "Data required for update operation", null);
                    future.complete(AppResult.error(error));
                    return future;
                }
                
            case OP_DELETE:
                return repository.executeWriteOperation(repository.removeOperation(reference));
                
            default:
                Log.e(TAG, "Unknown operation type: " + operationType);
                CompletableFuture<AppResult<Void>> future = new CompletableFuture<>();
                AppError error = new AppError(AppError.ErrorType.VALIDATION, "Unknown operation type: " + operationType, null);
                future.complete(AppResult.error(error));
                return future;
        }
    }

    private Object parseJsonData(String dataJson) {
        try {
            
            if (dataJson.startsWith("{") && dataJson.endsWith("}")) {
                
                Map<String, Object> map = new HashMap<>();
                String content = dataJson.substring(1, dataJson.length() - 1);
                String[] pairs = content.split(",");
                
                for (String pair : pairs) {
                    String[] keyValue = pair.split(":");
                    if (keyValue.length == 2) {
                        String key = keyValue[0].trim().replaceAll("\"", "");
                        String value = keyValue[1].trim().replaceAll("\"", "");

                        if (value.equals("true") || value.equals("false")) {
                            map.put(key, Boolean.parseBoolean(value));
                        } else {
                            try {
                                map.put(key, Integer.parseInt(value));
                            } catch (NumberFormatException e) {
                                try {
                                    map.put(key, Double.parseDouble(value));
                                } catch (NumberFormatException e2) {
                                    map.put(key, value);
                                }
                            }
                        }
                    }
                }
                return map;
            } else {
                
                return dataJson.replaceAll("\"", "");
            }
        } catch (Exception e) {
            Log.w(TAG, "Failed to parse JSON data, using as string: " + dataJson, e);
            return dataJson;
        }
    }

    private Map<String, Object> parseJsonUpdates(String dataJson) {
        Object parsed = parseJsonData(dataJson);
        if (parsed instanceof Map) {
            return (Map<String, Object>) parsed;
        } else {
            Map<String, Object> map = new HashMap<>();
            map.put("value", parsed);
            return map;
        }
    }

    private boolean shouldRetryError(AppError error) {
        switch (error.getType()) {
            case NETWORK:
                return true;
            case FIREBASE_DATABASE:
                
                String message = error.getMessage().toLowerCase();
                return message.contains("network") ||
                       message.contains("timeout") ||
                       message.contains("unavailable") ||
                       message.contains("internal");
            case VALIDATION:
            case FIREBASE_AUTH:
            case UNKNOWN:
            default:
                return false;
        }
    }

    public static Data createInputData(String databasePath, String operationType, String dataJson, int maxRetries) {
        return new Data.Builder()
                .putString(KEY_DATABASE_PATH, databasePath)
                .putString(KEY_OPERATION_TYPE, operationType)
                .putString(KEY_DATA_JSON, dataJson)
                .putInt(KEY_RETRY_ATTEMPT, 0)
                .putInt(KEY_MAX_RETRIES, maxRetries)
                .build();
    }

    private static class FirebaseRetryRepository extends BaseFirebaseRepository {
        
        public FirebaseRetryRepository(NetworkManager networkManager) {
            super(networkManager);
        }

        public CompletableFuture<AppResult<Void>> executeWriteOperation(FirebaseOperation<Void> operation) {
            return super.executeWrite(operation);
        }
        
        public FirebaseOperation<Void> writeOperation(DatabaseReference reference, Object value) {
            return super.writeOperation(reference, value);
        }
        
        public FirebaseOperation<Void> updateOperation(DatabaseReference reference, Map<String, Object> updates) {
            return super.updateOperation(reference, updates);
        }
        
        public FirebaseOperation<Void> removeOperation(DatabaseReference reference) {
            return super.removeOperation(reference);
        }
    }
}