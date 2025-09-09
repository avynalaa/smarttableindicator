package com.smarttableindicator.app.models;

public class ActivityLog {
    private String message;
    private String type;
    private long timestamp;

    // Empty constructor (REQUIRED for Firebase)
    public ActivityLog() {
    }

    // Constructor with all parameters
    public ActivityLog(String message, String type, long timestamp) {
        this.message = message;
        this.type = type;
        this.timestamp = timestamp;
    }

    // Getters and Setters (REQUIRED)
    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }
}
