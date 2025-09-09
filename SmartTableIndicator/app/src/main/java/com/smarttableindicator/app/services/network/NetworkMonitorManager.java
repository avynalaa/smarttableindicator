package com.smarttableindicator.app.services.network;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.os.Handler;
import android.os.Looper;
import androidx.annotation.NonNull;
import com.smarttableindicator.app.utils.network.NetworkUtils;

public class NetworkMonitorManager {
    
    private final Context context;
    private final ConnectivityManager connectivityManager;
    private final NetworkCallback networkCallback;
    private final Handler mainHandler;
    private NetworkStateListener networkStateListener;
    private boolean isMonitoring = false;
    private boolean isNetworkAvailable = false;

    public interface NetworkStateListener {
        void onNetworkAvailable(String networkType);
        void onNetworkLost();
        void onNetworkCapabilitiesChanged(String networkType, boolean isMetered);
    }
    
    public NetworkMonitorManager(Context context) {
        this.context = context.getApplicationContext();
        this.connectivityManager = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        this.mainHandler = new Handler(Looper.getMainLooper());
        this.networkCallback = new NetworkCallback();

        this.isNetworkAvailable = NetworkUtils.isNetworkAvailable(context);
    }

    public void setNetworkStateListener(NetworkStateListener listener) {
        this.networkStateListener = listener;
    }

    public void startMonitoring() {
        if (isMonitoring || connectivityManager == null) {
            return;
        }
        
        try {
            NetworkRequest.Builder builder = new NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
                    .addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET);
            
            connectivityManager.registerNetworkCallback(builder.build(), networkCallback);
            isMonitoring = true;

            checkInitialNetworkState();
            
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public void stopMonitoring() {
        if (!isMonitoring || connectivityManager == null) {
            return;
        }
        
        try {
            connectivityManager.unregisterNetworkCallback(networkCallback);
            isMonitoring = false;
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public boolean isNetworkAvailable() {
        return isNetworkAvailable;
    }

    public String getCurrentNetworkType() {
        if (isNetworkAvailable) {
            return NetworkUtils.getNetworkTypeDescription(context);
        }
        return "No Connection";
    }

    public void refreshNetworkState() {
        boolean wasAvailable = isNetworkAvailable;
        isNetworkAvailable = NetworkUtils.isNetworkAvailable(context);
        
        if (networkStateListener != null) {
            mainHandler.post(() -> {
                if (isNetworkAvailable && !wasAvailable) {
                    networkStateListener.onNetworkAvailable(getCurrentNetworkType());
                } else if (!isNetworkAvailable && wasAvailable) {
                    networkStateListener.onNetworkLost();
                }
            });
        }
    }

    private void checkInitialNetworkState() {
        if (networkStateListener != null && isNetworkAvailable) {
            mainHandler.post(() -> 
                networkStateListener.onNetworkAvailable(getCurrentNetworkType())
            );
        }
    }

    private class NetworkCallback extends ConnectivityManager.NetworkCallback {
        
        @Override
        public void onAvailable(@NonNull Network network) {
            super.onAvailable(network);
            isNetworkAvailable = true;
            
            if (networkStateListener != null) {
                String networkType = NetworkUtils.getNetworkTypeDescription(context);
                mainHandler.post(() -> 
                    networkStateListener.onNetworkAvailable(networkType)
                );
            }
        }
        
        @Override
        public void onLost(@NonNull Network network) {
            super.onLost(network);
            isNetworkAvailable = NetworkUtils.isNetworkAvailable(context);
            
            if (networkStateListener != null && !isNetworkAvailable) {
                mainHandler.post(() -> 
                    networkStateListener.onNetworkLost()
                );
            }
        }
        
        @Override
        public void onCapabilitiesChanged(@NonNull Network network, @NonNull NetworkCapabilities networkCapabilities) {
            super.onCapabilitiesChanged(network, networkCapabilities);
            
            if (networkStateListener != null) {
                String networkType = NetworkUtils.getNetworkTypeDescription(context);
                boolean isMetered = !networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED);
                
                mainHandler.post(() -> 
                    networkStateListener.onNetworkCapabilitiesChanged(networkType, isMetered)
                );
            }
        }
        
        @Override
        public void onUnavailable() {
            super.onUnavailable();
            isNetworkAvailable = false;
            
            if (networkStateListener != null) {
                mainHandler.post(() -> 
                    networkStateListener.onNetworkLost()
                );
            }
        }
    }

    public boolean isMonitoring() {
        return isMonitoring;
    }

    public void cleanup() {
        stopMonitoring();
        networkStateListener = null;
    }
}