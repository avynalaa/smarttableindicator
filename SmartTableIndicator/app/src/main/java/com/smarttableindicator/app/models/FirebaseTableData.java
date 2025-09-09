package com.smarttableindicator.app.models;

import com.google.firebase.database.IgnoreExtraProperties;
import android.util.Log;
import com.smarttableindicator.app.config.Constants;


@IgnoreExtraProperties
public class FirebaseTableData {
    private static final String TAG = "FirebaseTableData";
    public String status;
    public double clientTimestamp;
    public long serverTimestamp;
    public long lastUpdated;

    public FirebaseTableData() {
    }

    public FirebaseTableData(String status, double clientTimestamp, long serverTimestamp, long lastUpdated) {
        this.status = status;
        this.clientTimestamp = clientTimestamp;
        this.serverTimestamp = serverTimestamp;
        this.lastUpdated = lastUpdated;
    }
    public String getStatus() {
        if (status == null) {
            Log.w(TAG, "getStatus: status is null, defaulting to CLEAN");
            return Constants.STATUS_CLEAN;
        }
        return status;
    }

    public double getClientTimestamp() {
        if (clientTimestamp < 0) {
            Log.w(TAG, "getClientTimestamp: negative timestamp " + clientTimestamp + ", defaulting to 0");
            return 0;
        }
        return clientTimestamp;
    }

    public long getServerTimestamp() {
        if (serverTimestamp <= 0) {
            long now = System.currentTimeMillis();
            Log.w(TAG, "getServerTimestamp: invalid serverTimestamp " + serverTimestamp + ", defaulting to currentTime " + now);
            return now;
        }
        return serverTimestamp;
    }

    public long getLastUpdated() {
        return lastUpdated;
    }
}