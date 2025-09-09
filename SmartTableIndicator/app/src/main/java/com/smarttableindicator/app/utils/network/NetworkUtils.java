package com.smarttableindicator.app.utils.network;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.util.Log;

public class NetworkUtils {
    
    private static final String TAG = "NetworkUtils";
    
    private NetworkUtils() {}
    
    public static boolean isNetworkAvailable(Context context) {
        ConnectivityManager connectivityManager = 
            (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        
        if (connectivityManager == null) {
            Log.w(TAG, "ConnectivityManager is null");
            return false;
        }
        
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Network activeNetwork = connectivityManager.getActiveNetwork();
                if (activeNetwork == null) {
                    Log.d(TAG, "No active network");
                    return false;
                }
                
                NetworkCapabilities capabilities = connectivityManager.getNetworkCapabilities(activeNetwork);
                if (capabilities == null) {
                    Log.d(TAG, "No network capabilities");
                    return false;
                }
                
                boolean hasInternet = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                                    capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
                
                Log.d(TAG, "Network status check: hasInternet=" + hasInternet);
                return hasInternet;
                
            } else {
                android.net.NetworkInfo networkInfo = connectivityManager.getActiveNetworkInfo();
                boolean isConnected = networkInfo != null && networkInfo.isConnected();
                Log.d(TAG, "Network status check (legacy): isConnected=" + isConnected);
                return isConnected;
            }
        } catch (Exception e) {
            Log.e(TAG, "Error checking network status", e);
            return false;
        }
    }
    
    public static String getNetworkInfo(Context context) {
        ConnectivityManager connectivityManager = 
            (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            
        if (connectivityManager == null) {
            return "ConnectivityManager not available";
        }
        
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Network activeNetwork = connectivityManager.getActiveNetwork();
                if (activeNetwork == null) {
                    return "No active network";
                }
                
                NetworkCapabilities capabilities = connectivityManager.getNetworkCapabilities(activeNetwork);
                if (capabilities == null) {
                    return "No network capabilities available";
                }
                
                StringBuilder info = new StringBuilder();
                info.append("Network available: ").append(isNetworkAvailable(context)).append("\n");
                info.append("WiFi: ").append(capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)).append("\n");
                info.append("Cellular: ").append(capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)).append("\n");
                info.append("Internet: ").append(capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)).append("\n");
                info.append("Validated: ").append(capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED));
                
                return info.toString();
            } else {
                android.net.NetworkInfo networkInfo = connectivityManager.getActiveNetworkInfo();
                if (networkInfo == null) {
                    return "No network info available (legacy)";
                }
                return "Connected: " + networkInfo.isConnected() + ", Type: " + networkInfo.getTypeName();
            }
        } catch (Exception e) {
            return "Error getting network info: " + e.getMessage();
        }
    }
    
    public static boolean isWiFiConnected(Context context) {
        ConnectivityManager connectivityManager = 
            (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            
        if (connectivityManager == null) {
            return false;
        }
        
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Network activeNetwork = connectivityManager.getActiveNetwork();
                if (activeNetwork == null) return false;
                
                NetworkCapabilities capabilities = connectivityManager.getNetworkCapabilities(activeNetwork);
                return capabilities != null && capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
            } else {
                android.net.NetworkInfo networkInfo = connectivityManager.getActiveNetworkInfo();
                return networkInfo != null && networkInfo.getType() == ConnectivityManager.TYPE_WIFI;
            }
        } catch (Exception e) {
            Log.e(TAG, "Error checking WiFi status", e);
            return false;
        }
    }
    
    public static boolean isCellularConnected(Context context) {
        ConnectivityManager connectivityManager = 
            (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            
        if (connectivityManager == null) {
            return false;
        }
        
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Network activeNetwork = connectivityManager.getActiveNetwork();
                if (activeNetwork == null) return false;
                
                NetworkCapabilities capabilities = connectivityManager.getNetworkCapabilities(activeNetwork);
                return capabilities != null && capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR);
            } else {
                android.net.NetworkInfo networkInfo = connectivityManager.getActiveNetworkInfo();
                return networkInfo != null && networkInfo.getType() == ConnectivityManager.TYPE_MOBILE;
            }
        } catch (Exception e) {
            Log.e(TAG, "Error checking cellular status", e);
            return false;
        }
    }
    
    public static String getNetworkTypeDescription(Context context) {
        if (isWiFiConnected(context)) {
            return "WiFi";
        } else if (isCellularConnected(context)) {
            return "Data Seluler";
        } else if (isNetworkAvailable(context)) {
            return "Jaringan Lain";
        } else {
            return "Tidak Terhubung";
        }
    }
}
