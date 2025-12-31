# Dual-Path Communication Architecture Design

## Smart Table Indicator - Communication System Redesign

**Document Version:** 1.0  
**Date:** December 31, 2025  
**Author:** Architect Mode Analysis  

---

## Table of Contents

1. [Executive Summary](#executive-summary)
2. [Current State Analysis](#current-state-analysis)
3. [Problem Statement](#problem-statement)
4. [Proposed Architecture](#proposed-architecture)
5. [Decision Logic](#decision-logic)
6. [Data Consistency Strategy](#data-consistency-strategy)
7. [Required New Components](#required-new-components)
8. [Changes to Existing Components](#changes-to-existing-components)
9. [Implementation Plan](#implementation-plan)
10. [Testing Strategy](#testing-strategy)
11. [Architecture Diagrams](#architecture-diagrams)

---

## Executive Summary

This document outlines a comprehensive design for implementing a dual-path communication system in the SmartTableIndicator application. The system will intelligently route table status updates through either:

1. **Firebase Cloud Path** - For internet-based communication with data persistence
2. **UDP Local Network Path** - For low-latency direct communication when on the same network

The goal is to provide faster response times when possible while maintaining data reliability and multi-device synchronization.

---

## Current State Analysis

### Firebase Communication Path

**Primary Components:**

| File | Purpose |
|------|---------|
| [`FirebaseTableManager.java`](../app/src/main/java/com/smarttableindicator/app/data/managers/FirebaseTableManager.java) | Manages Firebase Realtime Database listeners for table updates |
| [`BaseFirebaseRepository.java`](../app/src/main/java/com/smarttableindicator/app/repository/BaseFirebaseRepository.java) | Base repository with retry logic and error handling |
| [`FirebaseTableData.java`](../app/src/main/java/com/smarttableindicator/app/models/FirebaseTableData.java) | Data model mapping Firebase JSON structure |

**How Firebase Currently Works:**

1. [`FirebaseTableManager.setupFirebaseTableListener()`](../app/src/main/java/com/smarttableindicator/app/data/managers/FirebaseTableManager.java:68) initializes a `ChildEventListener` on the `tables` path
2. The listener handles three key events:
   - [`onChildAdded()`](../app/src/main/java/com/smarttableindicator/app/data/managers/FirebaseTableManager.java:91) - New table added
   - [`onChildChanged()`](../app/src/main/java/com/smarttableindicator/app/data/managers/FirebaseTableManager.java:102) - Table status changed
   - [`onChildRemoved()`](../app/src/main/java/com/smarttableindicator/app/data/managers/FirebaseTableManager.java:113) - Table removed
3. Changes are dispatched to UI via [`TableUpdateCallback`](../app/src/main/java/com/smarttableindicator/app/data/managers/FirebaseTableManager.java:42) interface
4. Network availability is checked before setup using [`isNetworkAvailable`](../app/src/main/java/com/smarttableindicator/app/data/managers/FirebaseTableManager.java:71)

**Firebase Data Structure:**
```json
{
  "tables": {
    "table1": {
      "status": "CLEAN|OCCUPIED|DIRTY",
      "clientTimestamp": 1704012345678,
      "serverTimestamp": 1704012345679,
      "lastUpdated": 1704012345680,
      "latencyMetrics": {
        "appLatency": 45,
        "timestamp": 1704012345681
      }
    }
  }
}
```

### UDP Communication Path

**Primary Components:**

| File | Purpose |
|------|---------|
| [`UdpBridgeService.java`](../app/src/main/java/com/smarttableindicator/app/services/network/UdpBridgeService.java) | Foreground service that bridges ESP8266 UDP to Firebase |
| [`Smart_Table_Indicator_P1.ino`](../Smart_Table_Indicator_P1.ino) | ESP32/ESP8266 Arduino firmware |

**How UDP Currently Works:**

1. [`UdpBridgeService`](../app/src/main/java/com/smarttableindicator/app/services/network/UdpBridgeService.java:31) starts as a foreground service with wake lock
2. Listens on UDP port 12345 via [`startUdpListener()`](../app/src/main/java/com/smarttableindicator/app/services/network/UdpBridgeService.java:97)
3. Receives 6-byte packets from ESP8266:
   - Byte 0: Table number as ASCII character
   - Byte 1: Status character - C = CLEAN, O = OCCUPIED, D = DIRTY
   - Bytes 2-5: Unix timestamp in seconds, big-endian
4. Parses packet and calls [`updateFirebase()`](../app/src/main/java/com/smarttableindicator/app/services/network/UdpBridgeService.java:169)
5. Logs latency metrics to Firebase

**ESP8266 Firmware Behavior:**

1. Connects to WiFi with hardcoded credentials: [`WIFI_SSID`](../Smart_Table_Indicator_P1.ino:6), [`WIFI_PASSWORD`](../Smart_Table_Indicator_P1.ino:7)
2. Sends UDP to hardcoded phone IP: [`PHONE_IP`](../Smart_Table_Indicator_P1.ino:8) = "10.27.164.230"
3. Button press cycles through states via [`loop()`](../Smart_Table_Indicator_P1.ino:183)
4. Sends status via [`sendStatusUDP()`](../Smart_Table_Indicator_P1.ino:72)
5. Periodic resend every 30 seconds: [`UDP_RESEND_INTERVAL`](../Smart_Table_Indicator_P1.ino:28)
6. Automatic WiFi reconnection logic

### Network Monitoring

**Primary Components:**

| File | Purpose |
|------|---------|
| [`NetworkMonitorManager.java`](../app/src/main/java/com/smarttableindicator/app/services/network/NetworkMonitorManager.java) | Advanced network callback monitoring |
| [`NetworkManager.java`](../app/src/main/java/com/smarttableindicator/app/utils/network/NetworkManager.java) | Simple network availability checking |
| [`NetworkUtils.java`](../app/src/main/java/com/smarttableindicator/app/utils/network/NetworkUtils.java) | Static utility functions |

**Current Capabilities:**

- [`isNetworkAvailable()`](../app/src/main/java/com/smarttableindicator/app/utils/network/NetworkUtils.java:16) - Check any internet connectivity
- [`isWiFiConnected()`](../app/src/main/java/com/smarttableindicator/app/utils/network/NetworkUtils.java:97) - Check WiFi specifically
- [`isCellularConnected()`](../app/src/main/java/com/smarttableindicator/app/utils/network/NetworkUtils.java:122) - Check cellular specifically
- [`NetworkStateListener`](../app/src/main/java/com/smarttableindicator/app/utils/network/NetworkManager.java:52) - Callback for network changes

### MainActivity Integration

**How Communication is Currently Used:**

1. [`setupNetworkMonitoring()`](../app/src/main/java/com/smarttableindicator/app/activities/MainActivity.java:342) initializes network callbacks
2. [`setupFirebaseTableListener()`](../app/src/main/java/com/smarttableindicator/app/activities/MainActivity.java:390) starts Firebase listener
3. UDP Bridge Service started in [`onCreate()`](../app/src/main/java/com/smarttableindicator/app/activities/MainActivity.java:266):
   ```java
   Intent udpServiceIntent = new Intent(this, UdpBridgeService.class);
   startForegroundService(udpServiceIntent);
   ```
4. [`updateTableUI()`](../app/src/main/java/com/smarttableindicator/app/activities/MainActivity.java:520) method exists but is NOT connected to UDP

---

## Problem Statement

### Current Limitations

1. **No Direct UDP-to-UI Path**
   - UDP data goes: `ESP8266 → UdpBridgeService → Firebase → FirebaseTableManager → UI`
   - This adds unnecessary latency when on the same local network

2. **No Fallback Mechanism**
   - When Firebase is unavailable, no local communication fallback exists
   - The [`updateTableUI()`](../app/src/main/java/com/smarttableindicator/app/activities/MainActivity.java:520) method is defined but never called

3. **Hardcoded ESP8266 Configuration**
   - Phone IP is hardcoded: [`PHONE_IP = "10.27.164.230"`](../Smart_Table_Indicator_P1.ino:8)
   - No discovery mechanism for dynamic IPs

4. **Unidirectional UDP**
   - ESP8266 only sends, never receives
   - App cannot send commands back to ESP8266

5. **No Conflict Resolution**
   - If both paths update simultaneously, no strategy for handling conflicts

---

## Proposed Architecture

### High-Level Design

```
┌─────────────────────────────────────────────────────────────────┐
│                    SmartTableIndicator App                       │
├─────────────────────────────────────────────────────────────────┤
│  ┌─────────────────────────────────────────────────────────┐    │
│  │              CommunicationManager                         │    │
│  │  - Coordinates all communication paths                    │    │
│  │  - Single source of truth for table states                │    │
│  └─────────────────────┬───────────────────────────────────┘    │
│                        │                                         │
│          ┌─────────────┴─────────────┐                          │
│          ▼                           ▼                          │
│  ┌───────────────────┐     ┌───────────────────┐                │
│  │ FirebasePath      │     │ UdpDirectPath     │                │
│  │ - Cloud sync      │     │ - Local network   │                │
│  │ - Multi-device    │     │ - Low latency     │                │
│  │ - Persistence     │     │ - Bidirectional   │                │
│  └────────┬──────────┘     └────────┬──────────┘                │
│           │                         │                            │
│           └─────────┬───────────────┘                            │
│                     ▼                                            │
│  ┌─────────────────────────────────────────────────────────┐    │
│  │           CommunicationPathResolver                       │    │
│  │  - Decides: Firebase vs UDP vs Both                       │    │
│  │  - Monitors network conditions                            │    │
│  └─────────────────────────────────────────────────────────┘    │
└─────────────────────────────────────────────────────────────────┘
                              │
                              ▼
┌─────────────────────────────────────────────────────────────────┐
│                    ESP8266 Device                                │
│  - Receives UDP commands                                         │
│  - Sends status updates                                          │
│  - LED and audio feedback                                        │
└─────────────────────────────────────────────────────────────────┘
```

---

## Decision Logic

### Communication Path Selection Algorithm

```
FUNCTION selectCommunicationPath():
    
    isOnLocalWiFi = LocalNetworkDetector.isOnSameNetworkAsEsp8266()
    isUdpReachable = UdpDirectPath.ping(ESP8266_IP, timeout=500ms)
    hasInternet = NetworkManager.isNetworkAvailable()
    
    IF isOnLocalWiFi AND isUdpReachable:
        RETURN PathMode.UDP_PRIMARY_FIREBASE_SYNC
        // UDP for immediate update, Firebase for persistence
    
    ELSE IF hasInternet:
        RETURN PathMode.FIREBASE_ONLY
        // Standard cloud-based communication
    
    ELSE:
        RETURN PathMode.OFFLINE
        // Queue changes locally, sync when connected
```

### Path Modes

| Mode | Description | Use Case |
|------|-------------|----------|
| `UDP_PRIMARY_FIREBASE_SYNC` | UDP for immediate UI update, Firebase syncs in background | Same network as ESP8266 |
| `FIREBASE_ONLY` | All communication via Firebase | Remote access, cellular |
| `OFFLINE` | Cache locally, sync later | No connectivity |

### Fallback Chain

```
1. Try UDP direct (if on local network)
   ├── Success → Update UI immediately → Sync to Firebase
   └── Fail → Fall through to Firebase

2. Try Firebase
   ├── Success → Update UI
   └── Fail → Fall through to Offline

3. Offline mode
   ├── Show cached data
   └── Queue changes for sync
```

---

## Data Consistency Strategy

### Conflict Scenarios

| Scenario | Description | Resolution |
|----------|-------------|------------|
| Simultaneous Update | UDP and Firebase update same table at same time | Use timestamp comparison |
| Stale UDP Data | Firebase has newer data than UDP packet | Ignore UDP, use Firebase |
| Firebase Lag | UDP packet arrives before Firebase propagates | Apply UDP immediately, verify with Firebase |
| Network Split | Device temporarily loses Firebase but has UDP | Trust UDP for local, sync when Firebase returns |

### Timestamp-Based Resolution

```java
public class ConflictResolver {
    
    public TableStatus resolveConflict(
        TableStatus udpStatus, 
        long udpTimestamp,
        TableStatus firebaseStatus, 
        long firebaseTimestamp
    ) {
        // Grace period for network latency: 2 seconds
        long GRACE_PERIOD_MS = 2000;
        
        if (Math.abs(udpTimestamp - firebaseTimestamp) < GRACE_PERIOD_MS) {
            // Within grace period - prefer Firebase as source of truth
            return firebaseStatus;
        }
        
        // Use the more recent update
        return (udpTimestamp > firebaseTimestamp) ? udpStatus : firebaseStatus;
    }
}
```

### State Synchronization Flow

```
┌───────────────────────────────────────────────────────────────┐
│                    State Update Flow                           │
├───────────────────────────────────────────────────────────────┤
│                                                                │
│  ESP8266 Button Press                                          │
│         │                                                      │
│         ▼                                                      │
│  ┌─────────────────┐                                           │
│  │ Send UDP Packet │                                           │
│  └────────┬────────┘                                           │
│           │                                                    │
│           ▼                                                    │
│  ┌─────────────────────────────────────────────┐               │
│  │ UdpDirectPath receives packet               │               │
│  │ - Parse status + timestamp                   │               │
│  │ - Check pendingStates map                   │               │
│  │ - Apply if newer than last known state      │               │
│  └────────┬────────────────────────────────────┘               │
│           │                                                    │
│           ├──────────────────┐                                 │
│           ▼                  ▼                                 │
│  ┌─────────────────┐  ┌─────────────────┐                      │
│  │ Update UI       │  │ Sync to Firebase│                      │
│  │ Immediately     │  │ in Background   │                      │
│  └─────────────────┘  └────────┬────────┘                      │
│                                │                               │
│                                ▼                               │
│                       ┌─────────────────┐                      │
│                       │ Firebase confirms│                      │
│                       │ or rejects update│                      │
│                       └────────┬────────┘                      │
│                                │                               │
│                                ▼                               │
│                       ┌─────────────────┐                      │
│                       │ ConflictResolver │                      │
│                       │ validates state  │                      │
│                       └─────────────────┘                      │
│                                                                │
└───────────────────────────────────────────────────────────────┘
```

---

## Required New Components

### 1. CommunicationManager

**Purpose:** Central coordinator for all communication paths

**Location:** `app/src/main/java/com/smarttableindicator/app/communication/CommunicationManager.java`

```java
public class CommunicationManager {
    
    private final FirebasePath firebasePath;
    private final UdpDirectPath udpPath;
    private final CommunicationPathResolver pathResolver;
    private final ConflictResolver conflictResolver;
    private final Map<String, TableState> currentStates;
    
    public interface TableStateListener {
        void onTableStateChanged(String tableId, TableModel.Status status, PathSource source);
        void onCommunicationPathChanged(PathMode newMode);
        void onConnectionError(PathSource source, AppError error);
    }
    
    // Outbound: Send command to ESP8266
    public void sendTableCommand(String tableId, TableModel.Status newStatus);
    
    // Inbound: Receive updates from any path
    void onFirebaseUpdate(String tableId, FirebaseTableData data);
    void onUdpUpdate(String tableId, String status, long timestamp);
    
    // State management
    public TableModel.Status getCurrentStatus(String tableId);
    public PathMode getCurrentPathMode();
    
    // Lifecycle
    public void start();
    public void stop();
}
```

### 2. CommunicationPathResolver

**Purpose:** Determines optimal communication path based on network conditions

**Location:** `app/src/main/java/com/smarttableindicator/app/communication/CommunicationPathResolver.java`

```java
public class CommunicationPathResolver {
    
    public enum PathMode {
        UDP_PRIMARY_FIREBASE_SYNC,
        FIREBASE_ONLY,
        OFFLINE
    }
    
    public enum PathSource {
        UDP,
        FIREBASE,
        LOCAL_CACHE
    }
    
    private final LocalNetworkDetector networkDetector;
    private final UdpPingChecker udpChecker;
    private PathMode currentMode;
    
    public PathMode resolveOptimalPath();
    public boolean isUdpPreferred();
    public void startMonitoring(PathModeChangeListener listener);
    public void stopMonitoring();
}
```

### 3. UdpDirectPath

**Purpose:** Bidirectional UDP communication with ESP8266

**Location:** `app/src/main/java/com/smarttableindicator/app/communication/UdpDirectPath.java`

```java
public class UdpDirectPath {
    
    private static final int UDP_PORT = 12345;
    private static final int UDP_SEND_PORT = 12346; // New port for sending commands
    
    private DatagramSocket receiveSocket;
    private DatagramSocket sendSocket;
    private String esp8266IpAddress;
    
    public interface UdpMessageListener {
        void onStatusReceived(String tableId, String status, long timestamp);
        void onAckReceived(String tableId, boolean success);
        void onError(Exception e);
    }
    
    // Start listening for ESP8266 messages
    public void startListening(UdpMessageListener listener);
    public void stopListening();
    
    // Send command to ESP8266
    public void sendCommand(String tableId, TableModel.Status status);
    
    // Check if ESP8266 is reachable
    public boolean ping(int timeoutMs);
    
    // Discovery
    public void setEsp8266Address(String ipAddress);
    public String getEsp8266Address();
}
```

### 4. LocalNetworkDetector

**Purpose:** Detect if device is on the same local network as ESP8266

**Location:** `app/src/main/java/com/smarttableindicator/app/communication/LocalNetworkDetector.java`

```java
public class LocalNetworkDetector {
    
    private final Context context;
    private String knownEsp8266Subnet; // e.g., "10.27.164.x"
    
    // Check if current WiFi network matches ESP8266 network
    public boolean isOnSameNetwork();
    
    // Get current device IP address
    public String getDeviceIpAddress();
    
    // Get current network subnet
    public String getCurrentSubnet();
    
    // Check if a specific IP is reachable on local network
    public boolean isIpReachable(String ipAddress, int timeoutMs);
    
    // Discover ESP8266 devices on network via broadcast
    public List<String> discoverEsp8266Devices();
}
```

### 5. ConflictResolver

**Purpose:** Resolve data conflicts between communication paths

**Location:** `app/src/main/java/com/smarttableindicator/app/communication/ConflictResolver.java`

```java
public class ConflictResolver {
    
    private static final long GRACE_PERIOD_MS = 2000;
    
    public static class ResolvedState {
        public final TableModel.Status status;
        public final long timestamp;
        public final PathSource source;
        public final boolean wasConflict;
    }
    
    public ResolvedState resolve(
        TableModel.Status udpStatus, long udpTimestamp,
        TableModel.Status firebaseStatus, long firebaseTimestamp
    );
    
    // Track pending updates that haven't been confirmed
    public void addPendingUpdate(String tableId, TableModel.Status status, long timestamp);
    public void confirmUpdate(String tableId, PathSource source);
    public boolean hasPendingUpdate(String tableId);
}
```

### 6. FirebasePath

**Purpose:** Wrapper around existing Firebase functionality for the dual-path system

**Location:** `app/src/main/java/com/smarttableindicator/app/communication/FirebasePath.java`

```java
public class FirebasePath {
    
    private final FirebaseTableManager tableManager;
    private final BaseFirebaseRepository repository;
    
    public interface FirebaseUpdateListener {
        void onTableUpdated(String tableId, FirebaseTableData data);
        void onTableRemoved(String tableId);
        void onError(AppError error);
    }
    
    public void startListening(FirebaseUpdateListener listener);
    public void stopListening();
    
    // Write operations
    public CompletableFuture<AppResult<Void>> updateTableStatus(String tableId, TableModel.Status status);
    
    public boolean isConnected();
}
```

### 7. OfflineCache

**Purpose:** Cache table states for offline mode

**Location:** `app/src/main/java/com/smarttableindicator/app/communication/OfflineCache.java`

```java
public class OfflineCache {
    
    private final SharedPreferences prefs;
    private final Map<String, CachedState> pendingUpdates;
    
    public static class CachedState {
        public final String tableId;
        public final TableModel.Status status;
        public final long timestamp;
        public final boolean needsSync;
    }
    
    // Cache current state
    public void cacheState(String tableId, TableModel.Status status);
    
    // Get cached state
    public CachedState getCachedState(String tableId);
    public List<CachedState> getAllCachedStates();
    
    // Pending sync operations
    public void addPendingSync(String tableId, TableModel.Status status);
    public List<CachedState> getPendingSync();
    public void markSynced(String tableId);
}
```

---

## Changes to Existing Components

### 1. UdpBridgeService

**Current Location:** [`UdpBridgeService.java`](../app/src/main/java/com/smarttableindicator/app/services/network/UdpBridgeService.java)

**Changes Required:**

| Change | Description |
|--------|-------------|
| Add send capability | New method to send UDP commands to ESP8266 |
| Direct UI callback | Add callback interface instead of only Firebase update |
| Bidirectional socket | Second socket for sending on different port |
| Discovery support | Broadcast to find ESP8266 devices |

**Modified Structure:**

```java
public class UdpBridgeService extends Service {
    
    // EXISTING
    private DatagramSocket receiveSocket; // was: socket
    private Thread listenerThread;
    
    // NEW
    private DatagramSocket sendSocket;
    private UdpMessageListener messageListener;
    private String esp8266Address;
    
    // NEW: Callback interface for direct updates
    public interface UdpMessageListener {
        void onTableStatusReceived(String tableId, TableModel.Status status, long timestamp);
    }
    
    public void setMessageListener(UdpMessageListener listener);
    
    // NEW: Send command to ESP8266
    public void sendCommand(String tableId, TableModel.Status status);
    
    // MODIFIED: Add option to bypass Firebase
    private void handleReceivedPacket(byte[] buffer, long receiveTime) {
        // Parse packet...
        
        // NEW: Notify direct listener first
        if (messageListener != null) {
            messageListener.onTableStatusReceived(tableId, status, timestamp);
        }
        
        // EXISTING: Also update Firebase for persistence
        updateFirebase(tableId, status.name(), ...);
    }
}
```

### 2. FirebaseTableManager

**Current Location:** [`FirebaseTableManager.java`](../app/src/main/java/com/smarttableindicator/app/data/managers/FirebaseTableManager.java)

**Changes Required:**

| Change | Description |
|--------|-------------|
| Conflict awareness | Check for pending UDP updates before applying Firebase changes |
| Timestamp tracking | Track last update time per table |
| Mode integration | Work with CommunicationManager |

**Modified Callback:**

```java
public interface TableUpdateCallback {
    void onTableDataChanged();
    void onTableChanged(TableModel table, int position);
    void onTableRemoved(int position);
    void onError(String message);
    void onLoadingStateChanged(boolean isLoading);
    
    // NEW
    void onConflictDetected(String tableId, TableModel.Status udpStatus, TableModel.Status firebaseStatus);
}
```

### 3. NetworkManager / NetworkMonitorManager

**Current Locations:** 
- [`NetworkManager.java`](../app/src/main/java/com/smarttableindicator/app/utils/network/NetworkManager.java)
- [`NetworkMonitorManager.java`](../app/src/main/java/com/smarttableindicator/app/services/network/NetworkMonitorManager.java)

**Changes Required:**

| Change | Description |
|--------|-------------|
| Local network detection | Add methods to detect if on same subnet as ESP8266 |
| WiFi SSID tracking | Track current WiFi network name |

**New Methods:**

```java
public class NetworkManager {
    // EXISTING methods...
    
    // NEW
    public String getCurrentWifiSsid();
    public String getDeviceIpAddress();
    public String getCurrentSubnet();
    public boolean isOnSubnet(String targetSubnet);
}
```

### 4. MainActivity

**Current Location:** [`MainActivity.java`](../app/src/main/java/com/smarttableindicator/app/activities/MainActivity.java)

**Changes Required:**

| Change | Description |
|--------|-------------|
| Use CommunicationManager | Replace direct FirebaseTableManager usage |
| Path mode indicator | Show current communication path in UI |
| Connect updateTableUI | Wire existing method to UDP path |

**Modified Setup:**

```java
public class MainActivity extends AppCompatActivity {
    
    // REMOVED: Direct managers
    // private FirebaseTableManager firebaseTableManager;
    
    // NEW: Central communication
    private CommunicationManager communicationManager;
    
    private void setupCommunication() {
        communicationManager = new CommunicationManager(this);
        communicationManager.setTableStateListener(new CommunicationManager.TableStateListener() {
            
            @Override
            public void onTableStateChanged(String tableId, TableModel.Status status, PathSource source) {
                updateTableUI(tableId, status.name());
                
                // Log which path was used
                Log.d(TAG, "Table " + tableId + " updated via " + source.name());
            }
            
            @Override
            public void onCommunicationPathChanged(PathMode newMode) {
                updatePathModeIndicator(newMode);
            }
        });
        
        communicationManager.start();
    }
}
```

### 5. Constants

**Current Location:** [`Constants.java`](../app/src/main/java/com/smarttableindicator/app/config/Constants.java)

**New Constants:**

```java
public final class Constants {
    // EXISTING...
    
    // NEW: UDP Configuration
    public static final int UDP_RECEIVE_PORT = 12345;
    public static final int UDP_SEND_PORT = 12346;
    public static final int UDP_PING_TIMEOUT_MS = 500;
    public static final int UDP_COMMAND_TIMEOUT_MS = 1000;
    
    // NEW: Network Detection
    public static final String ESP8266_DEFAULT_SUBNET = "10.27.164";
    public static final String ESP8266_DISCOVERY_BROADCAST = "255.255.255.255";
    
    // NEW: Conflict Resolution
    public static final long CONFLICT_GRACE_PERIOD_MS = 2000;
    
    // NEW: Communication Paths
    public static final String PREF_LAST_KNOWN_ESP_IP = "last_esp_ip";
    public static final String PREF_PREFERRED_PATH_MODE = "preferred_path_mode";
}
```

---

## Implementation Plan

### Phase 1: Foundation

**Priority:** High  
**Dependencies:** None

| Task | Description |
|------|-------------|
| 1.1 | Create `/communication` package |
| 1.2 | Implement [`LocalNetworkDetector`](#4-localnetworkdetector) |
| 1.3 | Implement [`ConflictResolver`](#5-conflictresolver) |
| 1.4 | Add new constants to [`Constants.java`](#5-constants) |
| 1.5 | Implement [`OfflineCache`](#7-offlinecache) |

### Phase 2: UDP Enhancement

**Priority:** High  
**Dependencies:** Phase 1

| Task | Description |
|------|-------------|
| 2.1 | Add callback interface to [`UdpBridgeService`](#1-udpbridgeservice) |
| 2.2 | Implement bidirectional socket in [`UdpBridgeService`](#1-udpbridgeservice) |
| 2.3 | Create [`UdpDirectPath`](#3-udpdirectpath) wrapper class |
| 2.4 | Add UDP command sending capability |
| 2.5 | Implement UDP ping/reachability check |

### Phase 3: Path Resolution

**Priority:** High  
**Dependencies:** Phase 1, Phase 2

| Task | Description |
|------|-------------|
| 3.1 | Implement [`CommunicationPathResolver`](#2-communicationpathresolver) |
| 3.2 | Add network condition monitoring |
| 3.3 | Implement automatic path switching logic |

### Phase 4: Central Coordinator

**Priority:** High  
**Dependencies:** Phase 2, Phase 3

| Task | Description |
|------|-------------|
| 4.1 | Create [`FirebasePath`](#6-firebasepath) wrapper |
| 4.2 | Implement [`CommunicationManager`](#1-communicationmanager) |
| 4.3 | Integrate conflict resolution |
| 4.4 | Wire all paths together |

### Phase 5: MainActivity Integration

**Priority:** Medium  
**Dependencies:** Phase 4

| Task | Description |
|------|-------------|
| 5.1 | Replace direct `FirebaseTableManager` with `CommunicationManager` |
| 5.2 | Connect [`updateTableUI()`](../app/src/main/java/com/smarttableindicator/app/activities/MainActivity.java:520) to communication callbacks |
| 5.3 | Add path mode indicator to UI |
| 5.4 | Handle path mode changes gracefully |

### Phase 6: ESP8266 Firmware Updates

**Priority:** Medium  
**Dependencies:** Phase 2

| Task | Description |
|------|-------------|
| 6.1 | Add UDP receive capability to firmware |
| 6.2 | Implement command parsing on ESP8266 |
| 6.3 | Add acknowledgment packets |
| 6.4 | Replace hardcoded IP with discovery or mDNS |
| 6.5 | Add visual/audio feedback for received commands |

### Phase 7: Testing & Polish

**Priority:** Medium  
**Dependencies:** All above

| Task | Description |
|------|-------------|
| 7.1 | Unit tests for ConflictResolver |
| 7.2 | Unit tests for CommunicationPathResolver |
| 7.3 | Integration tests for path switching |
| 7.4 | End-to-end testing with real ESP8266 |
| 7.5 | Latency benchmarking: Firebase vs UDP |

---

## Testing Strategy

### Unit Tests

| Component | Test Cases |
|-----------|------------|
| `ConflictResolver` | - Same timestamp resolution<br>- UDP newer than Firebase<br>- Firebase newer than UDP<br>- Within grace period<br>- Edge cases: null values, negative timestamps |
| `CommunicationPathResolver` | - WiFi connected, UDP reachable → UDP_PRIMARY<br>- WiFi connected, UDP unreachable → FIREBASE_ONLY<br>- Cellular only → FIREBASE_ONLY<br>- No network → OFFLINE |
| `LocalNetworkDetector` | - Same subnet detection<br>- Different subnet detection<br>- No WiFi scenario |
| `OfflineCache` | - Cache read/write<br>- Pending sync queue<br>- State persistence across app restart |

### Integration Tests

| Scenario | Description |
|----------|-------------|
| Path Switch: WiFi → Cellular | Verify smooth transition from UDP+Firebase to Firebase-only |
| Path Switch: Cellular → WiFi | Verify UDP path is re-enabled |
| Conflict: Simultaneous Update | Both paths receive update within grace period |
| Offline → Online | Pending changes sync correctly |
| ESP8266 Disconnect | App detects and falls back to Firebase |

### End-to-End Tests

| Scenario | Expected Behavior |
|----------|-------------------|
| Button press on ESP8266 | UI updates within 50ms via UDP, Firebase syncs within 500ms |
| App sends command | ESP8266 LED changes, acknowledgment received |
| Network disconnect | App shows offline mode, caches state |
| Network reconnect | Pending changes sync, UI reflects server state |

### Performance Benchmarks

| Metric | Target |
|--------|--------|
| UDP round-trip latency | < 50ms |
| Firebase update latency | < 500ms |
| Path switch time | < 100ms |
| Conflict resolution time | < 10ms |

---

## Architecture Diagrams

### Current Architecture

```mermaid
flowchart TD
    subgraph ESP8266
        Button[Button Press]
        LED[LED Update]
        Audio[Audio Feedback]
    end
    
    subgraph Android App
        UDP[UdpBridgeService]
        FB[FirebaseTableManager]
        UI[MainActivity UI]
    end
    
    subgraph Cloud
        Firebase[(Firebase RTDB)]
    end
    
    Button --> |UDP Packet| UDP
    UDP --> |Write Status| Firebase
    Firebase --> |ChildEventListener| FB
    FB --> |Callback| UI
    
    style UDP fill:#f9f,stroke:#333
    style Firebase fill:#ff9,stroke:#333
```

### Proposed Architecture

```mermaid
flowchart TD
    subgraph ESP8266
        Button[Button Press]
        LED[LED Update]
        Recv[UDP Receiver]
    end
    
    subgraph Android App
        CM[CommunicationManager]
        UDP[UdpDirectPath]
        FP[FirebasePath]
        CPR[PathResolver]
        CR[ConflictResolver]
        UI[MainActivity UI]
        Cache[OfflineCache]
    end
    
    subgraph Cloud
        Firebase[(Firebase RTDB)]
    end
    
    Button --> |UDP| UDP
    UDP --> |Status Update| CM
    CM --> |Sync| FP
    FP --> |Write/Listen| Firebase
    Firebase --> |Updates| FP
    FP --> |Firebase Update| CM
    CM --> |Resolve| CR
    CR --> |Final State| CM
    CM --> |UI Update| UI
    
    CM --> |Send Command| UDP
    UDP --> |Command| Recv
    Recv --> LED
    
    CPR --> |Path Decision| CM
    Cache <--> CM
    
    style CM fill:#9f9,stroke:#333
    style UDP fill:#f9f,stroke:#333
    style Firebase fill:#ff9,stroke:#333
```

### Communication Path Decision Flow

```mermaid
flowchart TD
    Start[Need to Send/Receive]
    CheckWiFi{On WiFi?}
    CheckSubnet{Same Subnet as ESP?}
    PingUDP{UDP Reachable?}
    CheckInternet{Internet Available?}
    
    UDP[Use UDP Primary + Firebase Sync]
    Firebase[Use Firebase Only]
    Offline[Offline Mode + Cache]
    
    Start --> CheckWiFi
    CheckWiFi -->|Yes| CheckSubnet
    CheckWiFi -->|No| CheckInternet
    
    CheckSubnet -->|Yes| PingUDP
    CheckSubnet -->|No| CheckInternet
    
    PingUDP -->|Yes| UDP
    PingUDP -->|No| CheckInternet
    
    CheckInternet -->|Yes| Firebase
    CheckInternet -->|No| Offline
    
    style UDP fill:#9f9,stroke:#333
    style Firebase fill:#ff9,stroke:#333
    style Offline fill:#f99,stroke:#333
```

### Data Conflict Resolution Flow

```mermaid
flowchart TD
    Update[Receive Update]
    CheckSource{Update Source?}
    
    UDPUpdate[UDP Update]
    FirebaseUpdate[Firebase Update]
    
    CheckPending{Pending UDP Update?}
    CompareTime{Compare Timestamps}
    
    WithinGrace{Within 2s Grace?}
    UDPNewer{UDP Newer?}
    
    UseFirebase[Use Firebase State]
    UseUDP[Use UDP State]
    MarkConflict[Log Conflict]
    
    Update --> CheckSource
    CheckSource -->|UDP| UDPUpdate
    CheckSource -->|Firebase| FirebaseUpdate
    
    UDPUpdate --> |Store| UseUDP
    
    FirebaseUpdate --> CheckPending
    CheckPending -->|Yes| CompareTime
    CheckPending -->|No| UseFirebase
    
    CompareTime --> WithinGrace
    WithinGrace -->|Yes| UseFirebase
    WithinGrace -->|No| UDPNewer
    
    UDPNewer -->|Yes| UseUDP
    UDPNewer -->|No| UseFirebase
    
    UseFirebase --> MarkConflict
    UseUDP --> MarkConflict
    
    style UseFirebase fill:#ff9,stroke:#333
    style UseUDP fill:#9f9,stroke:#333
```

---

## ESP8266 Firmware Changes

### Current Firmware State

The current firmware ([`Smart_Table_Indicator_P1.ino`](../Smart_Table_Indicator_P1.ino)) only sends UDP packets and does not receive commands.

### Required Changes

#### 1. Add UDP Command Receiver

```cpp
// NEW: Command reception
const int COMMAND_PORT = 12346;
WiFiUDP commandUdp;

void setup() {
    // ... existing setup ...
    
    // NEW: Start command listener
    commandUdp.begin(COMMAND_PORT);
    Serial.println("Command listener active on port " + String(COMMAND_PORT));
}

void loop() {
    // ... existing button handling ...
    
    // NEW: Check for incoming commands
    int packetSize = commandUdp.parsePacket();
    if (packetSize > 0) {
        handleIncomingCommand();
    }
}

void handleIncomingCommand() {
    byte buffer[3];
    commandUdp.read(buffer, 3);
    
    char tableNum = buffer[0];
    char statusChar = buffer[1];
    byte ackRequested = buffer[2];
    
    // Only process if this is our table
    if (tableNum == tableNumber) {
        applyStatus(statusChar);
        
        if (ackRequested) {
            sendAcknowledgment(true);
        }
    }
}

void applyStatus(char statusChar) {
    switch(statusChar) {
        case 'C':
            currentTableState = STATE_CLEAN_NO_LIGHT;
            currentStatusString = "CLEAN";
            break;
        case 'O':
            currentTableState = STATE_OCCUPIED_GREEN;
            currentStatusString = "OCCUPIED";
            break;
        case 'D':
            currentTableState = STATE_DIRTY_RED;
            currentStatusString = "DIRTY";
            break;
    }
    
    updateLeds();
    
    // Optional: Play audio feedback
    if (dfPlayerReady) {
        // Play confirmation sound
        myDFPlayer.playMp3Folder(4);
    }
}

void sendAcknowledgment(bool success) {
    byte ack[3];
    ack[0] = tableNumber;
    ack[1] = success ? 'A' : 'N';  // Ack or Nack
    ack[2] = currentStatusString[0];
    
    commandUdp.beginPacket(commandUdp.remoteIP(), UDP_PORT);
    commandUdp.write(ack, 3);
    commandUdp.endPacket();
}
```

#### 2. Dynamic IP Discovery Option

Instead of hardcoded `PHONE_IP`, implement mDNS or broadcast discovery:

```cpp
// Option A: Use mDNS
#include <ESPmDNS.h>

void setup() {
    // ... existing setup ...
    
    if (MDNS.begin("smart-table-" + String(tableNumber))) {
        Serial.println("mDNS responder started");
    }
}

// Option B: Respond to discovery broadcasts
void handleDiscoveryRequest() {
    // Listen for broadcast discovery packets
    // Respond with device info
}
```

#### 3. Firmware Protocol Summary

| Direction | Port | Packet Format | Description |
|-----------|------|---------------|-------------|
| ESP → App | 12345 | `[table][status][ts_4bytes]` | Status update |
| App → ESP | 12346 | `[table][status][ack_flag]` | Command |
| ESP → App | 12345 | `[table][A/N][status]` | Acknowledgment |

---

## Summary

This design document outlines a comprehensive dual-path communication architecture for the SmartTableIndicator application. The key benefits are:

1. **Lower Latency** - Direct UDP communication when on the same network
2. **Reliability** - Firebase as fallback and data persistence layer
3. **Offline Support** - Local caching when no connectivity
4. **Bidirectional Control** - App can now send commands to ESP8266
5. **Conflict Resolution** - Timestamp-based resolution ensures data consistency

The implementation is divided into 7 phases, with core infrastructure in phases 1-4, integration in phase 5, firmware updates in phase 6, and testing in phase 7.

**Recommended Next Steps:**
1. Review and approve this design
2. Switch to Code mode to begin Phase 1 implementation
3. Set up test environment with ESP8266 device