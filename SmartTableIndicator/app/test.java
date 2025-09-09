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