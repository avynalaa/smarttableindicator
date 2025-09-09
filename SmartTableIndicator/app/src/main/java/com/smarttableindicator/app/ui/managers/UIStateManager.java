package com.smarttableindicator.app.ui.managers;

import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.recyclerview.widget.RecyclerView;

public class UIStateManager {
    
    private final ProgressBar progressBarLoading;
    private final RecyclerView recyclerViewContent;
    private final TextView textViewEmptyState;
    
    public UIStateManager(ProgressBar progressBarLoading, RecyclerView recyclerViewContent, TextView textViewEmptyState) {
        this.progressBarLoading = progressBarLoading;
        this.recyclerViewContent = recyclerViewContent;
        this.textViewEmptyState = textViewEmptyState;
    }

    public void showLoadingState() {
        runOnUiThread(() -> {
            if (progressBarLoading != null) progressBarLoading.setVisibility(View.VISIBLE);
            if (recyclerViewContent != null) recyclerViewContent.setVisibility(View.GONE);
            if (textViewEmptyState != null) textViewEmptyState.setVisibility(View.GONE);
        });
    }

    public void showEmptyState(String message) {
        runOnUiThread(() -> {
            if (progressBarLoading != null) progressBarLoading.setVisibility(View.GONE);
            if (recyclerViewContent != null) recyclerViewContent.setVisibility(View.GONE);
            if (textViewEmptyState != null) {
                textViewEmptyState.setVisibility(View.VISIBLE);
                textViewEmptyState.setText(message);
            }
        });
    }

    public void showContentState() {
        runOnUiThread(() -> {
            if (progressBarLoading != null) progressBarLoading.setVisibility(View.GONE);
            if (recyclerViewContent != null) recyclerViewContent.setVisibility(View.VISIBLE);
            if (textViewEmptyState != null) textViewEmptyState.setVisibility(View.GONE);
        });
    }

    public void showErrorState(String message) {
        showEmptyState(message);
    }

    public void updateUIState(boolean hasData, String emptyMessage) {
        if (hasData) {
            showContentState();
        } else {
            showEmptyState(emptyMessage);
        }
    }

    private void runOnUiThread(Runnable action) {
        
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            action.run();
        } else {
            new android.os.Handler(android.os.Looper.getMainLooper()).post(action);
        }
    }

    public String getCurrentState() {
        if (progressBarLoading != null && progressBarLoading.getVisibility() == View.VISIBLE) {
            return "LOADING";
        } else if (recyclerViewContent != null && recyclerViewContent.getVisibility() == View.VISIBLE) {
            return "CONTENT";
        } else if (textViewEmptyState != null && textViewEmptyState.getVisibility() == View.VISIBLE) {
            return "EMPTY/ERROR";
        } else {
            return "UNKNOWN";
        }
    }

    public boolean isLoadingVisible() {
        return progressBarLoading != null && progressBarLoading.getVisibility() == View.VISIBLE;
    }

    public boolean isContentVisible() {
        return recyclerViewContent != null && recyclerViewContent.getVisibility() == View.VISIBLE;
    }

    public boolean isEmptyStateVisible() {
        return textViewEmptyState != null && textViewEmptyState.getVisibility() == View.VISIBLE;
    }
}