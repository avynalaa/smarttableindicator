package com.smarttableindicator.app.adapters;

import com.smarttableindicator.app.data.local.TableEntity;
import com.smarttableindicator.app.models.TableModel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * TableStatusAdapter bridges Room's TableEntity and existing UI components.
 * 
 * This adapter provides:
 * - Conversion from TableEntity to TableModel for UI consumption
 * - Utility methods for status display and formatting
 * - List management utilities for updating the UI efficiently
 * 
 * Phase 2: This adapter enables the UI to work with Room database entities
 * while maintaining compatibility with the existing TableAdapter.
 */
public class TableStatusAdapter {

    /**
     * Converts a TableEntity from the Room database to a TableModel for UI display.
     * 
     * @param entity The TableEntity from Room database
     * @return The TableModel for UI consumption, or null if entity is null
     */
    public static TableModel toTableModel(TableEntity entity) {
        if (entity == null) {
            return null;
        }
        
        TableModel.Status status = parseStatus(entity.getStatus());
        return new TableModel(entity.getTableNumber(), status);
    }

    /**
     * Converts a list of TableEntity objects to a list of TableModel objects.
     * The returned list is sorted by table number in ascending order.
     * 
     * @param entities The list of TableEntity objects from Room database
     * @return A sorted list of TableModel objects for UI consumption
     */
    public static List<TableModel> toTableModelList(List<TableEntity> entities) {
        if (entities == null || entities.isEmpty()) {
            return new ArrayList<>();
        }
        
        List<TableModel> models = new ArrayList<>(entities.size());
        for (TableEntity entity : entities) {
            TableModel model = toTableModel(entity);
            if (model != null) {
                models.add(model);
            }
        }
        
        // Sort by table number
        Collections.sort(models, Comparator.comparingInt(TableModel::getTableNumber));
        
        return models;
    }

    /**
     * Parses a status string to a TableModel.Status enum.
     * Handles various formats: "CLEAN", "clean", "C", etc.
     * 
     * @param statusStr The status string from the database
     * @return The corresponding TableModel.Status, defaults to CLEAN if unknown
     */
    public static TableModel.Status parseStatus(String statusStr) {
        if (statusStr == null || statusStr.isEmpty()) {
            return TableModel.Status.CLEAN;
        }
        
        String upper = statusStr.toUpperCase().trim();
        
        switch (upper) {
            case "CLEAN":
            case "C":
                return TableModel.Status.CLEAN;
            case "OCCUPIED":
            case "O":
                return TableModel.Status.OCCUPIED;
            case "DIRTY":
            case "D":
                return TableModel.Status.DIRTY;
            default:
                // Default to CLEAN for unknown statuses
                return TableModel.Status.CLEAN;
        }
    }

    /**
     * Converts a TableModel.Status to its string representation.
     * 
     * @param status The TableModel.Status enum value
     * @return The string representation ("CLEAN", "OCCUPIED", or "DIRTY")
     */
    public static String statusToString(TableModel.Status status) {
        if (status == null) {
            return "CLEAN";
        }
        return status.name();
    }

    /**
     * Gets the display name for a status (user-friendly format).
     * 
     * @param status The status string
     * @return A user-friendly display name
     */
    public static String getStatusDisplayName(String status) {
        if (status == null || status.isEmpty()) {
            return "Available";
        }
        
        switch (status.toUpperCase()) {
            case "CLEAN":
                return "Available";
            case "OCCUPIED":
                return "Occupied";
            case "DIRTY":
                return "Needs Cleaning";
            default:
                return "Unknown";
        }
    }

    /**
     * Gets the display name for a TableModel.Status enum.
     * 
     * @param status The TableModel.Status enum value
     * @return A user-friendly display name
     */
    public static String getStatusDisplayName(TableModel.Status status) {
        if (status == null) {
            return "Available";
        }
        return getStatusDisplayName(status.name());
    }

    /**
     * Updates an existing list of TableModels with new data from TableEntity list.
     * Modifies the existing list in place to preserve RecyclerView adapter efficiency.
     * 
     * @param existingList The existing list to update (will be modified in place)
     * @param entities The new list of TableEntity objects
     * @return true if the list was changed, false otherwise
     */
    public static boolean updateTableList(List<TableModel> existingList, List<TableEntity> entities) {
        if (existingList == null) {
            return false;
        }
        
        List<TableModel> newModels = toTableModelList(entities);
        
        boolean changed = false;
        
        // Update existing items and add new ones
        for (TableModel newModel : newModels) {
            boolean found = false;
            for (int i = 0; i < existingList.size(); i++) {
                if (existingList.get(i).getTableNumber() == newModel.getTableNumber()) {
                    // Update existing item if status changed
                    if (existingList.get(i).getStatus() != newModel.getStatus()) {
                        existingList.get(i).setStatus(newModel.getStatus());
                        changed = true;
                    }
                    found = true;
                    break;
                }
            }
            if (!found) {
                // Add new item
                existingList.add(newModel);
                changed = true;
            }
        }
        
        // Remove items that no longer exist
        existingList.removeIf(model -> {
            for (TableEntity entity : entities) {
                if (entity.getTableNumber() == model.getTableNumber()) {
                    return false;
                }
            }
            return true;
        });
        
        // Re-sort the list
        if (changed) {
            Collections.sort(existingList, Comparator.comparingInt(TableModel::getTableNumber));
        }
        
        return changed;
    }

    /**
     * Finds a TableModel in a list by table number.
     * 
     * @param list The list to search
     * @param tableNumber The table number to find
     * @return The TableModel if found, null otherwise
     */
    public static TableModel findByTableNumber(List<TableModel> list, int tableNumber) {
        if (list == null) {
            return null;
        }
        for (TableModel model : list) {
            if (model.getTableNumber() == tableNumber) {
                return model;
            }
        }
        return null;
    }

    /**
     * Finds the index of a table in a list by table number.
     * 
     * @param list The list to search
     * @param tableNumber The table number to find
     * @return The index if found, -1 otherwise
     */
    public static int findIndexByTableNumber(List<TableModel> list, int tableNumber) {
        if (list == null) {
            return -1;
        }
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).getTableNumber() == tableNumber) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Checks if a status represents a table that needs attention.
     * 
     * @param status The status string
     * @return true if the status is DIRTY
     */
    public static boolean needsAttention(String status) {
        return "DIRTY".equalsIgnoreCase(status);
    }

    /**
     * Checks if a TableModel status needs attention.
     * 
     * @param status The TableModel.Status enum value
     * @return true if the status is DIRTY
     */
    public static boolean needsAttention(TableModel.Status status) {
        return status == TableModel.Status.DIRTY;
    }

    /**
     * Extracts the table number from a table ID string.
     * 
     * @param tableId The table ID (e.g., "table1")
     * @return The table number, or -1 if parsing fails
     */
    public static int parseTableNumber(String tableId) {
        if (tableId == null || !tableId.startsWith("table")) {
            return -1;
        }
        try {
            return Integer.parseInt(tableId.substring(5));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /**
     * Creates a table ID from a table number.
     * 
     * @param tableNumber The table number
     * @return The table ID (e.g., "table1")
     */
    public static String createTableId(int tableNumber) {
        return "table" + tableNumber;
    }
}