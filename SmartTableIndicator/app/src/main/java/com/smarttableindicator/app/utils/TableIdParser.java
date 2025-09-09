package com.smarttableindicator.app.utils;

import android.util.Log;

public class TableIdParser {
    private static final String TAG = "TableIdParser";

    public int parseTableNumber(String tableId) {
        if (tableId == null || tableId.trim().isEmpty()) {
            Log.w(TAG, "parseTableNumber: Table ID is null or empty");
            return -1;
        }

        try {
            // Extract only numeric characters from the table ID
            String numericPart = tableId.replaceAll("[^0-9]", "");
            
            if (numericPart.isEmpty()) {
                Log.w(TAG, "parseTableNumber: No numeric characters found in table ID: " + tableId);
                return -1;
            }
            
            int tableNumber = Integer.parseInt(numericPart);
            Log.d(TAG, "parseTableNumber: Successfully parsed table ID '" + tableId + "' to table number " + tableNumber);
            return tableNumber;
            
        } catch (NumberFormatException e) {
            Log.e(TAG, "parseTableNumber: Error parsing table number from ID: " + tableId, e);
            return -1;
        }
    }

    public boolean isValidTableId(String tableId) {
        if (tableId == null || tableId.trim().isEmpty()) {
            return false;
        }
        
        return tableId.matches(".*\\d+.*"); // Contains at least one digit
    }
}
