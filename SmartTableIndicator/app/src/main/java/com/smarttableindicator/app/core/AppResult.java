package com.smarttableindicator.app.core;

public class AppResult<T> {

    private final T data;
    private final AppError error;

    private AppResult(T data, AppError error) {
        this.data = data;
        this.error = error;
    }

    public static <T> AppResult<T> success(T data) {
        return new AppResult<>(data, null);
    }

    public static <T> AppResult<T> error(AppError error) {
        return new AppResult<>(null, error);
    }

    public boolean isSuccess() {
        return error == null;
    }

    public boolean isError() {
        return error != null;
    }

    public T getData() {
        return data;
    }

    public AppError getError() {
        return error;
    }
}