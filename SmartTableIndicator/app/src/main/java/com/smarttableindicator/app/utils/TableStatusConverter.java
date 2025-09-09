package com.smarttableindicator.app.utils;

import android.util.Log;
import com.smarttableindicator.app.config.Constants;
import com.smarttableindicator.app.models.TableModel;

public class TableStatusConverter {
    private static final String TAG = "TableStatusConverter";

    public TableModel.Status convert(String firebaseStatus) {
        if (firebaseStatus == null) {
            Log.w(TAG, "convert: Firebase status is null, defaulting to CLEAN.");
            return TableModel.Status.CLEAN;
        }
        try {
            switch (firebaseStatus.toUpperCase()) {
                case Constants.STATUS_OCCUPIED:
                    return TableModel.Status.OCCUPIED;
                case Constants.STATUS_DIRTY:
                    return TableModel.Status.DIRTY;
                case Constants.STATUS_CLEAN:
                    return TableModel.Status.CLEAN;
                default:
                    Log.w(TAG, "convert: Unknown status '" + firebaseStatus + "', defaulting to CLEAN.");
                    return TableModel.Status.CLEAN;
            }
        } catch (Exception e) {
            Log.w(TAG, "convert: Exception parsing status '" + firebaseStatus + "', defaulting to CLEAN.", e);
            return TableModel.Status.CLEAN;
        }
    }
}
