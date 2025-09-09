package com.smarttableindicator.app.fragments;

import android.app.ActivityManager;
import android.content.Context;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.firebase.database.ChildEventListener;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;
import com.smarttableindicator.app.R;
import com.smarttableindicator.app.adapters.ActivityLogAdapter;
import com.smarttableindicator.app.models.ActivityLog;
import com.smarttableindicator.app.services.network.UdpBridgeService;
import com.smarttableindicator.app.utils.network.NetworkManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Fragment that presents real-time statistics such as latency metrics,
 * connection status, and recent activity logs.
 */
public class StatisticsFragment extends Fragment {

    /* ---------- UI ---------- */
    private TextView textCurrentLatency, textAvgLatency, textMaxLatency;
    private TextView textPerformanceStatus, textLastUpdate;
    private LinearProgressIndicator latencyProgressBar;

    private TextView textWifiStatus, textUdpStatus, textFirebaseStatus;
    private ImageView iconWifi, iconUdp, iconFirebase;

    private RecyclerView recyclerViewActivity;
    private TextView textNoActivity;

    /* ---------- Data ---------- */
    private final List<ActivityLog> activityLogs = new ArrayList<>();
    private ActivityLogAdapter activityAdapter;
    private final Handler updateHandler = new Handler(Looper.getMainLooper());

    private final List<Integer> latencyHistory = new ArrayList<>();
    private long lastUpdateTime = System.currentTimeMillis();
    private int currentLatency = 0;

    /* ---------- Lifecycle ---------- */
    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.fragment_statistics, container, false);
        bindViews(root);
        initRecycler();
        startMonitoring();
        return root;
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        updateHandler.removeCallbacks(updateTimeRunnable);
    }

    /* ---------- Setup ---------- */
    private void bindViews(View v) {
        textCurrentLatency = v.findViewById(R.id.textCurrentLatency);
        textAvgLatency     = v.findViewById(R.id.textAvgLatency);
        textMaxLatency     = v.findViewById(R.id.textMaxLatency);
        textPerformanceStatus = v.findViewById(R.id.textPerformanceStatus);
        textLastUpdate     = v.findViewById(R.id.textLastUpdate);
        latencyProgressBar = v.findViewById(R.id.latencyProgressBar);

        textWifiStatus     = v.findViewById(R.id.textWifiStatus);
        textUdpStatus      = v.findViewById(R.id.textUdpStatus);
        textFirebaseStatus = v.findViewById(R.id.textFirebaseStatus);
        iconWifi           = v.findViewById(R.id.iconWifi);
        iconUdp            = v.findViewById(R.id.iconUdp);
        iconFirebase       = v.findViewById(R.id.iconFirebase);

        recyclerViewActivity = v.findViewById(R.id.recyclerViewActivity);
        textNoActivity       = v.findViewById(R.id.textNoActivity);
    }

    private void initRecycler() {
        activityAdapter = new ActivityLogAdapter(activityLogs);
        recyclerViewActivity.setLayoutManager(new LinearLayoutManager(getContext()));
        recyclerViewActivity.setAdapter(activityAdapter);
    }

    /* ---------- Monitoring ---------- */
    private void startMonitoring() {
        // Firebase latency path
        DatabaseReference latencyRef = FirebaseDatabase.getInstance()
                .getReference("tables/table1/latencyMetrics");

        latencyRef.addValueEventListener(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snap) {
                if (snap.exists()) {
                    Long latency = snap.child("totalLatency").getValue(Long.class);
                    if (latency != null) updateLatencyStats(latency.intValue());
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {/* no-op */}
        });

        // Table activity logs
        FirebaseDatabase.getInstance()
                .getReference("tables")
                .addChildEventListener(new ChildEventListener() {
                    @Override public void onChildChanged(@NonNull DataSnapshot ds, @Nullable String prev) {
                        addActivityLog(ds.getKey(),
                                ds.child("status").getValue(String.class));
                    }
                    @Override public void onChildAdded(@NonNull DataSnapshot ds, @Nullable String prev) {}
                    @Override public void onChildRemoved(@NonNull DataSnapshot ds) {}
                    @Override public void onChildMoved(@NonNull DataSnapshot ds, @Nullable String prev) {}
                    @Override public void onCancelled(@NonNull DatabaseError error) {}
                });

        updateConnectionStatus();
        updateHandler.postDelayed(updateTimeRunnable, 1000);
    }

    /* ---------- Latency ---------- */
    private void updateLatencyStats(int latency) {
        currentLatency = latency;
        latencyHistory.add(latency);
        if (latencyHistory.size() > 100) latencyHistory.remove(0);

        int sum = 0, max = 0;
        for (int l : latencyHistory) {
            sum += l;
            if (l > max) max = l;
        }
        int avg = latencyHistory.isEmpty() ? 0 : sum / latencyHistory.size();

        textCurrentLatency.setText(String.valueOf(currentLatency));
        textAvgLatency.setText(String.valueOf(avg));
        textMaxLatency.setText(String.valueOf(max));

        latencyProgressBar.setProgress(Math.min(currentLatency, 100));
        updatePerformanceStatus(currentLatency);
        lastUpdateTime = System.currentTimeMillis();
    }

    private void updatePerformanceStatus(int latency) {
        String status;
        int colorRes;

        if (latency < 30) {
            status = "EXCELLENT";
            colorRes = R.color.success_green;
        } else if (latency < 60) {
            status = "GOOD";
            colorRes = R.color.primary_blue;
        } else if (latency < 100) {
            status = "FAIR";
            colorRes = R.color.warning_orange;
        } else {
            status = "POOR";
            colorRes = R.color.error_red;
        }

        textPerformanceStatus.setText(status);
        int color = ContextCompat.getColor(requireContext(), colorRes);
        textPerformanceStatus.setTextColor(color);
        textCurrentLatency.setTextColor(color);
    }

    /* ---------- Connections ---------- */
    private void updateConnectionStatus() {
        NetworkManager networkManager = new NetworkManager(requireContext());
        boolean wifiConnected = networkManager.isNetworkAvailable();
        updateConnectionItem(iconWifi, textWifiStatus, wifiConnected,
                "Connected", "Disconnected");

        boolean udpActive = isServiceRunning(requireContext(), UdpBridgeService.class);
        updateConnectionItem(iconUdp, textUdpStatus, udpActive,
                "Active", "Inactive");

        FirebaseDatabase.getInstance()
                .getReference(".info/connected")
                .addValueEventListener(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snap) {
                        Boolean connected = snap.getValue(Boolean.class);
                        updateConnectionItem(iconFirebase, textFirebaseStatus,
                                connected != null && connected,
                                "Synced", "Offline");
                    }
                    @Override public void onCancelled(@NonNull DatabaseError error) {
                        updateConnectionItem(iconFirebase, textFirebaseStatus,
                                false, "Synced", "Error");
                    }
                });
    }

    private void updateConnectionItem(ImageView icon, TextView txt,
                                      boolean ok, String okText, String badText) {
        int color = ContextCompat.getColor(requireContext(),
                ok ? R.color.success_green : R.color.error_red);
        icon.setColorFilter(color);
        txt.setText(ok ? okText : badText);
        txt.setTextColor(color);
    }

    private static boolean isServiceRunning(Context ctx, Class<?> service) {
        ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
        if (am == null) return false;
        for (ActivityManager.RunningServiceInfo info : am.getRunningServices(Integer.MAX_VALUE)) {
            if (service.getName().equals(info.service.getClassName())) return true;
        }
        return false;
    }

    /* ---------- Activity Log ---------- */
    private void addActivityLog(String tableId, String status) {
        if (tableId == null || status == null) return;
        activityLogs.add(0, new ActivityLog(tableId, status, System.currentTimeMillis()));
        if (activityLogs.size() > 10) activityLogs.remove(activityLogs.size() - 1);

        activityAdapter.notifyDataSetChanged();
        textNoActivity.setVisibility(activityLogs.isEmpty() ? View.VISIBLE : View.GONE);
    }

    /* ---------- Last-update timer ---------- */
    private final Runnable updateTimeRunnable = new Runnable() {
        @Override
        public void run() {
            long elapsed = System.currentTimeMillis() - lastUpdateTime;
            String txt;
            if (elapsed < 1000) {
                txt = "Just now";
            } else if (elapsed < 60_000) {
                txt = String.format(Locale.getDefault(),
                        "%d seconds ago", elapsed / 1000);
            } else {
                txt = String.format(Locale.getDefault(),
                        "%d minutes ago", elapsed / 60000);
            }
            textLastUpdate.setText("Last updated: " + txt);
            updateHandler.postDelayed(this, 1000);
        }
    };
}