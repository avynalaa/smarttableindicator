# Dual-Path Architecture Design
## Smart Table Indicator - UDP + Firebase Simultaneous Implementation

**Date:** January 2026  
**Version:** 1.0  
**Status:** Design Document  
**Based on:** [Architecture Analysis](architecture-analysis-udp-firebase.md)

---

## Table of Contents

1. [Executive Summary](#1-executive-summary)
2. [High-Level Architecture](#2-high-level-architecture)
3. [Android App Changes](#3-android-app-changes)
4. [ESP32 Firmware Changes](#4-esp32-firmware-changes)
5. [Data Format & Protocol](#5-data-format--protocol)
6. [Conflict Resolution Strategy](#6-conflict-resolution-strategy)
7. [Error Handling & Fallback](#7-error-handling--fallback)
8. [Tradeoffs & Alternatives](#8-tradeoffs--alternatives)
9. [Implementation Roadmap](#9-implementation-roadmap)

---

## 1. Executive Summary

### Current State
The Smart Table Indicator currently uses a **single-path bridge architecture**:
```
ESP32 → UDP → Android Bridge → Firebase → Android UI
```

This creates a single point of failure at the Android bridge and prevents local-first operation.

### Proposed State
A **dual-path architecture** where both paths operate simultaneously:

| Path | Purpose | Characteristics |
|------|---------|-----------------|
| **UDP Path** | Fast local updates | Low latency ~10-50ms, works offline, no cloud dependency |
| **Firebase Path** | Reliable cloud sync | Persistent storage, multi-device sync, ~100-500ms latency |

### Key Benefits
- **Redundancy**: Either path failing doesn't break the system
- **Local-first**: UI updates immediately from UDP without waiting for Firebase
- **Offline capable**: Full local functionality when internet is unavailable
- **Multi-device sync**: Remote monitoring via Firebase while local devices use UDP

---

## 2. High-Level Architecture

### 2.1 System Architecture Diagram

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                              ESP32 DEVICE                                   │
│  ┌─────────────┐    ┌─────────────────────────────────────────────────┐    │
│  │   BUTTON    │───▶│              STATE MANAGER                       │    │
│  │   INPUT     │    │  ┌─────────┐  ┌──────────────┐  ┌────────────┐  │    │
│  └─────────────┘    │  │  LED    │  │  AUDIO       │  │  NETWORK   │  │    │
│                     │  │ CONTROL │  │  PLAYER      │  │  MANAGER   │  │    │
│  ┌─────────────┐    │  └─────────┘  └──────────────┘  └─────┬──────┘  │    │
│  │   SENSORS   │───▶│                                       │          │    │
│  │  (Future)   │    └───────────────────────────────────────┼──────────┘    │
│  └─────────────┘                                            │               │
│                                    ┌────────────────────────┴───────┐       │
│                                    │                                │       │
│                              ┌─────▼─────┐                 ┌────────▼────┐  │
│                              │    UDP    │                 │   HTTPS     │  │
│                              │  SENDER   │                 │   CLIENT    │  │
│                              │  :12345   │                 │  Firebase   │  │
│                              └─────┬─────┘                 └──────┬──────┘  │
└────────────────────────────────────┼─────────────────────────────┼──────────┘
                                     │                              │
          ═══════════════════════════╪══════════════════════════════╪══════════
          ║       LOCAL WIFI         │         INTERNET             │        ║
          ║      (Path 1: UDP)       │      (Path 2: Firebase)      │        ║
          ═══════════════════════════╪══════════════════════════════╪══════════
                                     │                              │
┌────────────────────────────────────┼──────────────────────────────┼──────────┐
│                              ANDROID APP                          │          │
│  ┌─────────────────────────────────┼──────────────────────────────┼───────┐  │
│  │                         ┌───────▼───────┐              ┌───────▼─────┐ │  │
│  │                         │ UdpReceiver   │              │  Firebase   │ │  │
│  │    DATA LAYER           │   Service     │              │  Listener   │ │  │
│  │                         │ (Local Only)  │              │  (Cloud)    │ │  │
│  │                         └───────┬───────┘              └──────┬──────┘ │  │
│  │                                 │                              │        │  │
│  │                                 └──────────┬───────────────────┘        │  │
│  │                                            │                            │  │
│  │                                    ┌───────▼───────┐                    │  │
│  │                                    │     SYNC      │                    │  │
│  │                                    │    MANAGER    │                    │  │
│  │                                    │ (Dedup/Merge) │                    │  │
│  │                                    └───────┬───────┘                    │  │
│  │                                            │                            │  │
│  │                                    ┌───────▼───────┐                    │  │
│  │                                    │   LOCAL DB    │                    │  │
│  │                                    │    (Room)     │                    │  │
│  │                                    └───────┬───────┘                    │  │
│  └────────────────────────────────────────────┼────────────────────────────┘  │
│                                               │                               │
│  ┌────────────────────────────────────────────┼────────────────────────────┐  │
│  │                                    ┌───────▼───────┐                    │  │
│  │    UI LAYER                        │   STATEFLOW   │                    │  │
│  │                                    │   REPOSITORY  │                    │  │
│  │                                    └───────┬───────┘                    │  │
│  │                                            │                            │  │
│  │                              ┌─────────────┴─────────────┐              │  │
│  │                              │                           │              │  │
│  │                        ┌─────▼─────┐               ┌─────▼─────┐        │  │
│  │                        │ ViewModel │               │ ViewModel │        │  │
│  │                        │  (Main)   │               │ (Stats)   │        │  │
│  │                        └─────┬─────┘               └─────┬─────┘        │  │
│  │                              │                           │              │  │
│  │                        ┌─────▼─────┐               ┌─────▼─────┐        │  │
│  │                        │   Main    │               │  Stats    │        │  │
│  │                        │  Activity │               │ Activity  │        │  │
│  │                        └───────────┘               └───────────┘        │  │
│  └─────────────────────────────────────────────────────────────────────────┘  │
└───────────────────────────────────────────────────────────────────────────────┘
                                     │
                                     │
          ═══════════════════════════╪════════════════════════════════════════
          ║               FIREBASE REALTIME DATABASE                        ║
          ═══════════════════════════╪════════════════════════════════════════
                                     │
┌────────────────────────────────────▼────────────────────────────────────────┐
│                           FIREBASE CLOUD                                    │
│  ┌──────────────────────────────────────────────────────────────────────┐   │
│  │  /tables                                                             │   │
│  │    /table1                                                           │   │
│  │      ├── status: "OCCUPIED"                                          │   │
│  │      ├── lastUpdated: 1736870400000                                  │   │
│  │      ├── source: "esp32_direct"                                      │   │
│  │      ├── deviceId: "esp32_table1"                                    │   │
│  │      └── sequence: 42                                                │   │
│  │    /table2                                                           │   │
│  │      └── ...                                                         │   │
│  └──────────────────────────────────────────────────────────────────────┘   │
└─────────────────────────────────────────────────────────────────────────────┘
```

### 2.2 Data Flow Sequence Diagram

```
┌────────┐     ┌─────────────┐     ┌─────────────┐     ┌────────────┐     ┌───────┐
│ Button │     │    ESP32    │     │  Android    │     │  Firebase  │     │  UI   │
│ Press  │     │   Device    │     │    App      │     │   Cloud    │     │ Layer │
└───┬────┘     └──────┬──────┘     └──────┬──────┘     └─────┬──────┘     └───┬───┘
    │                 │                    │                  │               │
    │  Physical Press │                    │                  │               │
    ├────────────────▶│                    │                  │               │
    │                 │                    │                  │               │
    │                 │ Update LEDs/Audio  │                  │               │
    │                 ├──────────┐         │                  │               │
    │                 │          │         │                  │               │
    │                 │◀─────────┘         │                  │               │
    │                 │                    │                  │               │
    │                 │ ═══PATH 1: UDP═══  │                  │               │
    │                 │ Send UDP Packet    │                  │               │
    │                 ├───────────────────▶│                  │               │
    │                 │  ~5-20ms           │                  │               │
    │                 │                    │ Store in Room DB │               │
    │                 │                    ├──────────┐       │               │
    │                 │                    │          │       │               │
    │                 │                    │◀─────────┘       │               │
    │                 │                    │                  │               │
    │                 │                    │ Emit StateFlow   │               │
    │                 │                    ├─────────────────────────────────▶│
    │                 │                    │  ~10-30ms total  │       UPDATE! │
    │                 │                    │                  │               │
    │                 │ ═══PATH 2: FIREBASE═══                │               │
    │                 │ HTTPS POST to Firebase                │               │
    │                 ├──────────────────────────────────────▶│               │
    │                 │  ~50-200ms                            │               │
    │                 │                    │                  │               │
    │                 │                    │  onChildChanged  │               │
    │                 │                    │◀─────────────────┤               │
    │                 │                    │  ~100-300ms      │               │
    │                 │                    │                  │               │
    │                 │                    │ SyncManager:     │               │
    │                 │                    │ Check duplicate  │               │
    │                 │                    ├──────────┐       │               │
    │                 │                    │ Same data│       │               │
    │                 │                    │ Skip UI  │       │               │
    │                 │                    │◀─────────┘       │               │
    │                 │                    │                  │               │
```

### 2.3 Path Comparison

| Characteristic | Path 1: UDP | Path 2: Firebase |
|---------------|-------------|------------------|
| **Latency** | 10-50ms | 100-500ms |
| **Reliability** | Best-effort (UDP) | Guaranteed (TCP) |
| **Works Offline** | Yes (local WiFi) | No (needs internet) |
| **Persistence** | Local Room DB | Cloud storage |
| **Multi-device** | Same network only | Global |
| **Battery Impact** | Lower | Higher |
| **Data Size** | 6 bytes | ~200 bytes JSON |

---

## 3. Android App Changes

### 3.1 New Package Structure

```
com.smarttableindicator.app/
├── data/
│   ├── local/
│   │   ├── dao/
│   │   │   └── TableDao.java
│   │   ├── entity/
│   │   │   └── TableEntity.java
│   │   └── AppDatabase.java
│   ├── repository/
│   │   └── TableRepository.java
│   └── sync/
│       ├── SyncManager.java
│       ├── UpdateSource.java
│       └── ConflictResolver.java
├── services/
│   └── network/
│       ├── UdpReceiverService.java      (renamed from UdpBridgeService)
│       └── NetworkMonitorManager.java
```

### 3.2 Room Database Schema

#### TableEntity.java
```java
@Entity(tableName = "tables")
public class TableEntity {
    @PrimaryKey
    @NonNull
    private String tableId;              // "table1", "table2", etc.
    
    private int tableNumber;             // 1, 2, etc.
    
    @NonNull
    private String status;               // "CLEAN", "OCCUPIED", "DIRTY"
    
    private long lastUpdated;            // Unix timestamp in milliseconds
    
    private long sequence;               // Monotonic sequence number
    
    @NonNull
    private String source;               // "udp", "firebase", "user"
    
    private boolean syncedToFirebase;    // Has this been confirmed in Firebase?
    
    private long udpReceivedAt;          // When UDP update arrived (for dedup)
    
    private long firebaseReceivedAt;     // When Firebase update arrived (for dedup)
    
    // Getters, setters, constructors...
}
```

#### TableDao.java
```java
@Dao
public interface TableDao {
    @Query("SELECT * FROM tables ORDER BY tableNumber ASC")
    Flow<List<TableEntity>> getAllTables();
    
    @Query("SELECT * FROM tables WHERE tableId = :tableId")
    Flow<TableEntity> getTable(String tableId);
    
    @Query("SELECT * FROM tables WHERE tableId = :tableId")
    TableEntity getTableSync(String tableId);
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertOrUpdate(TableEntity table);
    
    @Query("UPDATE tables SET syncedToFirebase = 1 WHERE tableId = :tableId")
    void markSynced(String tableId);
    
    @Query("SELECT * FROM tables WHERE syncedToFirebase = 0")
    List<TableEntity> getUnsyncedTables();
    
    @Delete
    void delete(TableEntity table);
    
    @Query("DELETE FROM tables WHERE tableId = :tableId")
    void deleteById(String tableId);
}
```

#### AppDatabase.java
```java
@Database(entities = {TableEntity.class}, version = 1, exportSchema = false)
public abstract class AppDatabase extends RoomDatabase {
    private static volatile AppDatabase INSTANCE;
    
    public abstract TableDao tableDao();
    
    public static AppDatabase getInstance(Context context) {
        if (INSTANCE == null) {
            synchronized (AppDatabase.class) {
                if (INSTANCE == null) {
                    INSTANCE = Room.databaseBuilder(
                        context.getApplicationContext(),
                        AppDatabase.class,
                        "smart_table_indicator.db"
                    ).build();
                }
            }
        }
        return INSTANCE;
    }
}
```

### 3.3 SyncManager Design

The SyncManager is the core component that reconciles updates from both paths.

#### UpdateSource.java
```java
public enum UpdateSource {
    UDP("udp"),
    FIREBASE("firebase"),
    USER("user");
    
    private final String value;
    
    UpdateSource(String value) {
        this.value = value;
    }
    
    public String getValue() {
        return value;
    }
}
```

#### SyncManager.java (Core Logic)
```java
public class SyncManager {
    private static final String TAG = "SyncManager";
    private static final long DEDUP_WINDOW_MS = 2000;  // 2 second grace period
    
    private final TableDao tableDao;
    private final ExecutorService executor;
    
    // Track recent updates to detect duplicates
    private final Map<String, PendingUpdate> recentUpdates = new ConcurrentHashMap<>();
    
    public SyncManager(AppDatabase database) {
        this.tableDao = database.tableDao();
        this.executor = Executors.newSingleThreadExecutor();
    }
    
    /**
     * Handle update from UDP path (fast local path)
     */
    public void handleUdpUpdate(String tableId, String status, long timestamp) {
        executor.execute(() -> {
            Log.d(TAG, "UDP update: " + tableId + " -> " + status);
            
            PendingUpdate pending = recentUpdates.get(tableId);
            long now = System.currentTimeMillis();
            
            // Check if Firebase already delivered this update
            if (pending != null && 
                pending.source == UpdateSource.FIREBASE &&
                pending.status.equals(status) &&
                (now - pending.receivedAt) < DEDUP_WINDOW_MS) {
                
                Log.d(TAG, "UDP update deduplicated - Firebase already delivered");
                // Update UDP received time for tracking
                updateUdpReceivedTime(tableId, now);
                return;
            }
            
            // This is a new update - process it
            TableEntity entity = createOrUpdateEntity(tableId, status, timestamp, UpdateSource.UDP);
            entity.setUdpReceivedAt(now);
            entity.setSyncedToFirebase(false);  // Will be confirmed when Firebase echoes back
            
            tableDao.insertOrUpdate(entity);
            
            // Track for deduplication
            recentUpdates.put(tableId, new PendingUpdate(status, UpdateSource.UDP, now));
            
            // Clean up old entries after window expires
            scheduleCleanup(tableId, DEDUP_WINDOW_MS);
        });
    }
    
    /**
     * Handle update from Firebase path (reliable cloud path)
     */
    public void handleFirebaseUpdate(String tableId, String status, long timestamp, 
                                     String source, long sequence) {
        executor.execute(() -> {
            Log.d(TAG, "Firebase update: " + tableId + " -> " + status + " (source: " + source + ")");
            
            long now = System.currentTimeMillis();
            PendingUpdate pending = recentUpdates.get(tableId);
            
            // Check if UDP already delivered this update
            if (pending != null && 
                pending.source == UpdateSource.UDP &&
                pending.status.equals(status) &&
                (now - pending.receivedAt) < DEDUP_WINDOW_MS) {
                
                Log.d(TAG, "Firebase update deduplicated - UDP already delivered");
                // Mark as synced since Firebase confirmed it
                tableDao.markSynced(tableId);
                updateFirebaseReceivedTime(tableId, now);
                return;
            }
            
            // Check for conflict: different status within dedup window
            if (pending != null && 
                !pending.status.equals(status) &&
                (now - pending.receivedAt) < DEDUP_WINDOW_MS) {
                
                Log.w(TAG, "CONFLICT detected: UDP=" + pending.status + ", Firebase=" + status);
                // Resolve using timestamp (newer wins)
                TableEntity existing = tableDao.getTableSync(tableId);
                if (existing != null && existing.getLastUpdated() >= timestamp) {
                    Log.d(TAG, "Keeping local version (newer timestamp)");
                    return;
                }
            }
            
            // Process the Firebase update
            TableEntity entity = createOrUpdateEntity(tableId, status, timestamp, UpdateSource.FIREBASE);
            entity.setFirebaseReceivedAt(now);
            entity.setSyncedToFirebase(true);
            
            tableDao.insertOrUpdate(entity);
            
            // Track for deduplication
            recentUpdates.put(tableId, new PendingUpdate(status, UpdateSource.FIREBASE, now));
            scheduleCleanup(tableId, DEDUP_WINDOW_MS);
        });
    }
    
    private TableEntity createOrUpdateEntity(String tableId, String status, 
                                              long timestamp, UpdateSource source) {
        TableEntity existing = tableDao.getTableSync(tableId);
        int tableNumber = parseTableNumber(tableId);
        
        if (existing != null) {
            existing.setStatus(status);
            existing.setLastUpdated(timestamp > 0 ? timestamp : System.currentTimeMillis());
            existing.setSource(source.getValue());
            return existing;
        } else {
            TableEntity entity = new TableEntity();
            entity.setTableId(tableId);
            entity.setTableNumber(tableNumber);
            entity.setStatus(status);
            entity.setLastUpdated(timestamp > 0 ? timestamp : System.currentTimeMillis());
            entity.setSource(source.getValue());
            return entity;
        }
    }
    
    private static class PendingUpdate {
        final String status;
        final UpdateSource source;
        final long receivedAt;
        
        PendingUpdate(String status, UpdateSource source, long receivedAt) {
            this.status = status;
            this.source = source;
            this.receivedAt = receivedAt;
        }
    }
}
```

### 3.4 Modified UdpReceiverService

The service no longer bridges to Firebase - it only writes to local database.

```java
public class UdpReceiverService extends Service {
    private static final String TAG = "UdpReceiverService";
    private static final int UDP_PORT = 12345;
    
    private SyncManager syncManager;
    private DatagramSocket socket;
    private Thread listenerThread;
    private boolean isRunning = false;
    
    @Override
    public void onCreate() {
        super.onCreate();
        syncManager = new SyncManager(AppDatabase.getInstance(this));
        // ... notification setup ...
    }
    
    private void startUdpListener() {
        listenerThread = new Thread(() -> {
            try {
                socket = new DatagramSocket(UDP_PORT);
                byte[] buffer = new byte[16];  // Larger buffer for extended protocol
                
                while (isRunning) {
                    DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                    socket.receive(packet);
                    long receiveTime = System.currentTimeMillis();
                    
                    processPacket(packet.getData(), packet.getLength(), receiveTime);
                }
            } catch (Exception e) {
                Log.e(TAG, "UDP listener error", e);
            }
        });
        listenerThread.start();
    }
    
    private void processPacket(byte[] data, int length, long receiveTime) {
        // Support both old (6 byte) and new (16 byte) format
        if (length < 6) {
            Log.w(TAG, "Packet too small: " + length + " bytes");
            return;
        }
        
        char tableNum = (char) data[0];
        char statusChar = (char) data[1];
        
        long timestamp = ((data[2] & 0xFFL) << 24) |
                         ((data[3] & 0xFFL) << 16) |
                         ((data[4] & 0xFFL) << 8) |
                         (data[5] & 0xFFL);
        timestamp *= 1000;  // Convert to milliseconds
        
        String tableId = "table" + tableNum;
        String status = statusCharToString(statusChar);
        
        if (status == null) {
            Log.w(TAG, "Unknown status char: " + statusChar);
            return;
        }
        
        // Extended packet fields (if available)
        long sequence = 0;
        String deviceId = null;
        if (length >= 10) {
            sequence = ((data[6] & 0xFFL) << 24) |
                       ((data[7] & 0xFFL) << 16) |
                       ((data[8] & 0xFFL) << 8) |
                       (data[9] & 0xFFL);
        }
        
        // Delegate to SyncManager - no more Firebase bridging!
        syncManager.handleUdpUpdate(tableId, status, timestamp);
        
        Log.d(TAG, "UDP: " + tableId + " -> " + status + 
              " (latency: " + (receiveTime - timestamp) + "ms)");
    }
    
    private String statusCharToString(char c) {
        switch (c) {
            case 'C': return "CLEAN";
            case 'O': return "OCCUPIED";
            case 'D': return "DIRTY";
            default: return null;
        }
    }
}
```

### 3.5 Modified FirebaseTableManager

Now focuses purely on Firebase listening, delegates to SyncManager.

```java
public class FirebaseTableManager {
    private static final String TAG = "FirebaseTableManager";
    
    private final SyncManager syncManager;
    private final Context context;
    private DatabaseReference tablesDatabaseReference;
    private ChildEventListener tablesChildEventListener;
    
    public FirebaseTableManager(Context context, SyncManager syncManager) {
        this.context = context;
        this.syncManager = syncManager;
    }
    
    public void setupFirebaseTableListener() {
        tablesDatabaseReference = FirebaseDatabase.getInstance()
            .getReference(Constants.FIREBASE_TABLES_PATH);
        
        tablesChildEventListener = new ChildEventListener() {
            @Override
            public void onChildAdded(@NonNull DataSnapshot snapshot, @Nullable String prev) {
                handleFirebaseData(snapshot);
            }
            
            @Override
            public void onChildChanged(@NonNull DataSnapshot snapshot, @Nullable String prev) {
                handleFirebaseData(snapshot);
            }
            
            @Override
            public void onChildRemoved(@NonNull DataSnapshot snapshot) {
                String tableId = snapshot.getKey();
                if (tableId != null) {
                    syncManager.handleTableRemoved(tableId);
                }
            }
            
            // ... other methods ...
        };
        
        tablesDatabaseReference.addChildEventListener(tablesChildEventListener);
    }
    
    private void handleFirebaseData(DataSnapshot snapshot) {
        String tableId = snapshot.getKey();
        if (tableId == null || !tableId.matches("table[0-9]+")) {
            return;
        }
        
        FirebaseTableData data = snapshot.getValue(FirebaseTableData.class);
        if (data == null || data.getStatus() == null) {
            return;
        }
        
        // Delegate to SyncManager
        syncManager.handleFirebaseUpdate(
            tableId,
            data.getStatus(),
            data.getLastUpdated(),
            data.getSource(),      // New field
            data.getSequence()     // New field
        );
    }
}
```

### 3.6 TableRepository (Single Source of Truth for UI)

```java
public class TableRepository {
    private final TableDao tableDao;
    private final SyncManager syncManager;
    
    // StateFlow for reactive UI updates
    private final MutableStateFlow<List<TableModel>> _tables = 
        MutableStateFlow(Collections.emptyList());
    public StateFlow<List<TableModel>> tables = _tables.asStateFlow();
    
    public TableRepository(AppDatabase database, SyncManager syncManager) {
        this.tableDao = database.tableDao();
        this.syncManager = syncManager;
        
        // Observe Room database changes and emit to StateFlow
        observeDatabaseChanges();
    }
    
    private void observeDatabaseChanges() {
        // Using Kotlin Flow or LiveData internally
        tableDao.getAllTables().collect { entities ->
            List<TableModel> models = entities.stream()
                .map(entity -> new TableModel(
                    entity.getTableNumber(),
                    TableModel.Status.valueOf(entity.getStatus())
                ))
                .collect(Collectors.toList());
            _tables.emit(models);
        };
    }
    
    public void updateTableStatus(String tableId, TableModel.Status status) {
        // User-initiated update goes through SyncManager
        syncManager.handleUserUpdate(tableId, status.name());
    }
}
```

### 3.7 Component Dependency Diagram

```
┌─────────────────────────────────────────────────────────────────────┐
│                        APPLICATION LAYER                             │
│  ┌─────────────┐         ┌─────────────┐         ┌──────────────┐   │
│  │ MainActivity│         │StatisticsAct│         │ SettingsAct  │   │
│  └──────┬──────┘         └──────┬──────┘         └──────────────┘   │
│         │                       │                                    │
│         └───────────┬───────────┘                                    │
│                     │                                                │
│              ┌──────▼──────┐                                         │
│              │  ViewModel  │                                         │
│              │ (Hilt/DI)   │                                         │
│              └──────┬──────┘                                         │
└─────────────────────┼───────────────────────────────────────────────┘
                      │
┌─────────────────────┼───────────────────────────────────────────────┐
│    DOMAIN LAYER     │                                                │
│              ┌──────▼──────┐                                         │
│              │ TableRepo   │◀──── StateFlow<List<TableModel>>        │
│              └──────┬──────┘                                         │
└─────────────────────┼───────────────────────────────────────────────┘
                      │
┌─────────────────────┼───────────────────────────────────────────────┐
│    DATA LAYER       │                                                │
│              ┌──────▼──────┐                                         │
│              │ SyncManager │                                         │
│              └──────┬──────┘                                         │
│                     │                                                │
│         ┌───────────┼───────────┐                                    │
│         │           │           │                                    │
│  ┌──────▼─────┐ ┌───▼───┐ ┌─────▼──────┐                             │
│  │UdpReceiver │ │Room DB│ │Firebase Mgr│                             │
│  │  Service   │ │(Local)│ │ (Remote)   │                             │
│  └────────────┘ └───────┘ └────────────┘                             │
└─────────────────────────────────────────────────────────────────────┘
```

---

## 4. ESP32 Firmware Changes

### 4.1 Required Libraries

Add to Arduino IDE or PlatformIO:
```cpp
#include <WiFi.h>
#include <WiFiUdp.h>
#include <HTTPClient.h>
#include <WiFiClientSecure.h>
#include <ArduinoJson.h>
```

### 4.2 Network Configuration Enhancement

```cpp
// Network Configuration
const char* WIFI_SSID = "Vanya";
const char* WIFI_PASSWORD = "085283934966";

// UDP Configuration (Local Path)
const char* PHONE_IP = "10.27.164.230";  // TODO: Replace with mDNS discovery
const int UDP_PORT = 12345;

// Firebase Configuration (Cloud Path)
const char* FIREBASE_HOST = "your-project-id.firebaseio.com";
const char* FIREBASE_AUTH = "your-database-secret-or-token";  // Use proper auth
const char* DEVICE_ID = "esp32_table2";

// Connectivity state
bool hasWiFi = false;
bool hasInternet = false;
unsigned long lastInternetCheck = 0;
const unsigned long INTERNET_CHECK_INTERVAL = 30000;  // 30 seconds

WiFiUDP udp;
WiFiClientSecure client;
```

### 4.3 Internet Connectivity Check

```cpp
bool checkInternetConnectivity() {
    if (WiFi.status() != WL_CONNECTED) {
        return false;
    }
    
    WiFiClient testClient;
    // Try to connect to a reliable endpoint
    if (testClient.connect("firebase.google.com", 443, 5000)) {
        testClient.stop();
        return true;
    }
    return false;
}

void updateConnectivityStatus() {
    hasWiFi = (WiFi.status() == WL_CONNECTED);
    
    if (millis() - lastInternetCheck > INTERNET_CHECK_INTERVAL) {
        lastInternetCheck = millis();
        hasInternet = checkInternetConnectivity();
        
        Serial.print("Connectivity - WiFi: ");
        Serial.print(hasWiFi ? "YES" : "NO");
        Serial.print(", Internet: ");
        Serial.println(hasInternet ? "YES" : "NO");
    }
}
```

### 4.4 Dual-Path Send Function

```cpp
// Sequence number for ordering
unsigned long packetSequence = 0;

void sendStatusUpdate(unsigned long timestamp) {
    packetSequence++;
    
    Serial.println("\n>>> SENDING STATUS UPDATE <<<");
    Serial.print("Status: ");
    Serial.println(currentStatusString);
    Serial.print("Sequence: ");
    Serial.println(packetSequence);
    
    // PATH 1: UDP (Always attempt if WiFi connected)
    if (hasWiFi) {
        sendStatusUDP(timestamp, packetSequence);
    }
    
    // PATH 2: Firebase (Only if internet available)
    if (hasInternet) {
        sendStatusFirebase(timestamp, packetSequence);
    } else {
        Serial.println("Firebase: Skipped (no internet)");
        // Queue for later? Or just rely on UDP
    }
}
```

### 4.5 Enhanced UDP Packet Format

```cpp
void sendStatusUDP(unsigned long timestamp, unsigned long sequence) {
    // Extended packet format: 16 bytes
    // [0]      : Table number (char)
    // [1]      : Status char ('C', 'O', 'D')
    // [2-5]    : Timestamp (4 bytes, big-endian, seconds)
    // [6-9]    : Sequence number (4 bytes, big-endian)
    // [10-15]  : Device ID hash (6 bytes) - optional, for future
    
    byte packet[16];
    memset(packet, 0, sizeof(packet));
    
    packet[0] = tableNumber;
    packet[1] = currentStatusString[0];
    
    // Timestamp
    packet[2] = (timestamp >> 24) & 0xFF;
    packet[3] = (timestamp >> 16) & 0xFF;
    packet[4] = (timestamp >> 8) & 0xFF;
    packet[5] = timestamp & 0xFF;
    
    // Sequence
    packet[6] = (sequence >> 24) & 0xFF;
    packet[7] = (sequence >> 16) & 0xFF;
    packet[8] = (sequence >> 8) & 0xFF;
    packet[9] = sequence & 0xFF;
    
    udp.beginPacket(PHONE_IP, UDP_PORT);
    udp.write(packet, 16);  // Send extended packet
    udp.endPacket();
    
    Serial.println("UDP: Packet sent (" + String(sizeof(packet)) + " bytes)");
}
```

### 4.6 Firebase REST API Integration

```cpp
void sendStatusFirebase(unsigned long timestamp, unsigned long sequence) {
    if (!hasInternet) {
        return;
    }
    
    String tableId = "table" + String(tableNumber);
    String path = "/tables/" + tableId + ".json?auth=" + String(FIREBASE_AUTH);
    String url = "https://" + String(FIREBASE_HOST) + path;
    
    // Build JSON payload
    StaticJsonDocument<256> doc;
    doc["status"] = currentStatusString;
    doc["lastUpdated"] = timestamp * 1000;  // Convert to milliseconds
    doc["source"] = "esp32_direct";
    doc["deviceId"] = DEVICE_ID;
    doc["sequence"] = sequence;
    
    String jsonPayload;
    serializeJson(doc, jsonPayload);
    
    HTTPClient http;
    http.begin(url);
    http.addHeader("Content-Type", "application/json");
    
    unsigned long startTime = millis();
    int httpCode = http.PATCH(jsonPayload);  // PATCH for partial update
    unsigned long latency = millis() - startTime;
    
    if (httpCode == HTTP_CODE_OK || httpCode == 200) {
        Serial.print("Firebase: Success (");
        Serial.print(latency);
        Serial.println("ms)");
    } else {
        Serial.print("Firebase: Failed (");
        Serial.print(httpCode);
        Serial.println(")");
        
        // Mark internet as potentially unavailable for retry
        if (httpCode < 0) {
            hasInternet = false;
        }
    }
    
    http.end();
}
```

### 4.7 Modified Button Handler

```cpp
void handleButtonPress() {
    unsigned long buttonTime = millis();
    lastStateChangeTime = buttonTime;
    
    // Cycle state
    currentTableState = (currentTableState + 1) % NUM_STATES;
    
    // Update status string
    switch (currentTableState) {
        case STATE_CLEAN_NO_LIGHT:
            currentStatusString = "CLEAN";
            break;
        case STATE_OCCUPIED_GREEN:
            currentStatusString = "OCCUPIED";
            break;
        case STATE_DIRTY_RED:
            currentStatusString = "DIRTY";
            break;
    }
    
    Serial.println("\n>>> BUTTON PRESSED <<<");
    Serial.println("New Status: " + currentStatusString);
    
    // Update hardware
    updateLeds();
    playStatusAudio();
    
    // Get current time for timestamp
    time_t now;
    time(&now);
    
    // Send via both paths
    sendStatusUpdate((unsigned long)now);
}
```

### 4.8 Periodic Heartbeat with Dual-Path

```cpp
void sendPeriodicHeartbeat() {
    if (millis() - lastUDPResend > UDP_RESEND_INTERVAL) {
        lastUDPResend = millis();
        
        time_t now;
        time(&now);
        
        Serial.println("\n--- Periodic Heartbeat ---");
        sendStatusUpdate((unsigned long)now);
    }
}
```

### 4.9 Main Loop Changes

```cpp
void loop() {
    // Update connectivity status
    updateConnectivityStatus();
    
    // Handle button input
    handleButtonInput();
    
    // LED animation
    updateLedAnimation();
    
    // Periodic heartbeat
    sendPeriodicHeartbeat();
    
    // WiFi reconnection
    handleWiFiReconnection();
    
    delay(10);
}
```

---

## 5. Data Format & Protocol

### 5.1 UDP Packet Format Comparison

| Version | Size | Fields |
|---------|------|--------|
| **Current** | 6 bytes | tableNum, status, timestamp |
| **Extended** | 16 bytes | tableNum, status, timestamp, sequence, reserved |

#### Extended Format Detail
```
Byte 0:     Table number (ASCII char: '1', '2', etc.)
Byte 1:     Status code ('C' = CLEAN, 'O' = OCCUPIED, 'D' = DIRTY)
Bytes 2-5:  Timestamp (uint32, big-endian, seconds since epoch)
Bytes 6-9:  Sequence number (uint32, big-endian, monotonic)
Bytes 10-15: Reserved for future use (device ID hash, checksum, etc.)
```

### 5.2 Firebase Data Structure

#### Current Structure
```json
{
  "tables": {
    "table1": {
      "status": "OCCUPIED",
      "lastUpdated": 1736870400000
    }
  }
}
```

#### Enhanced Structure
```json
{
  "tables": {
    "table1": {
      "status": "OCCUPIED",
      "lastUpdated": 1736870400000,
      "source": "esp32_direct",
      "deviceId": "esp32_table1",
      "sequence": 42,
      "latencyMetrics": {
        "appLatency": 15,
        "timestamp": 1736870400123
      }
    }
  }
}
```

#### New Fields Explanation

| Field | Type | Description |
|-------|------|-------------|
| `source` | string | Origin of update: `"esp32_direct"`, `"udp_bridge"`, `"user"` |
| `deviceId` | string | Unique identifier for the ESP32 device |
| `sequence` | number | Monotonic counter for ordering updates |

### 5.3 Timestamp Synchronization

Both ESP32 and Android should use **Unix epoch milliseconds** for timestamps.

#### ESP32 Time Sync
```cpp
// Configure NTP on startup
configTime(7 * 3600, 0, "pool.ntp.org", "time.nist.gov");

// Get current time
time_t now;
time(&now);
unsigned long timestampSeconds = (unsigned long)now;
unsigned long timestampMillis = timestampSeconds * 1000;
```

#### Android Time
```java
long timestamp = System.currentTimeMillis();
```

#### Handling Clock Skew
- Accept updates with timestamps within ±5 seconds of current time
- Log warnings for larger skews but still process
- Use sequence numbers as secondary ordering when timestamps are equal

---

## 6. Conflict Resolution Strategy

### 6.1 Conflict Scenarios

| Scenario | Description | Resolution |
|----------|-------------|------------|
| **Normal** | UDP arrives first, Firebase echoes later | Deduplicate, mark synced |
| **Reversed** | Firebase arrives first, UDP arrives later | Deduplicate, keep existing |
| **True Conflict** | Different status in both paths | Newer timestamp wins |
| **Network Partition** | Only one path works | Accept available path |

### 6.2 Deduplication Algorithm

```java
public class ConflictResolver {
    private static final long DEDUP_WINDOW_MS = 2000;  // 2 second window
    
    public enum Resolution {
        ACCEPT_NEW,      // Accept the incoming update
        KEEP_EXISTING,   // Reject, keep current value
        DUPLICATE        // Same update, just mark synced
    }
    
    public Resolution resolve(TableEntity existing, TableUpdate incoming) {
        if (existing == null) {
            return Resolution.ACCEPT_NEW;
        }
        
        // Same status = potential duplicate
        if (existing.getStatus().equals(incoming.getStatus())) {
            long timeDiff = Math.abs(incoming.getTimestamp() - existing.getLastUpdated());
            if (timeDiff < DEDUP_WINDOW_MS) {
                return Resolution.DUPLICATE;
            }
            // Same status but old update - still accept (heartbeat)
            return Resolution.ACCEPT_NEW;
        }
        
        // Different status = potential conflict
        // Use timestamp to resolve (newer wins)
        if (incoming.getTimestamp() > existing.getLastUpdated()) {
            return Resolution.ACCEPT_NEW;
        } else if (incoming.getTimestamp() < existing.getLastUpdated()) {
            return Resolution.KEEP_EXISTING;
        }
        
        // Same timestamp, different status = use sequence number
        if (incoming.getSequence() > existing.getSequence()) {
            return Resolution.ACCEPT_NEW;
        }
        
        return Resolution.KEEP_EXISTING;
    }
}
```

### 6.3 Grace Period Logic

```
Timeline:
─────────────────────────────────────────────────────────────────────▶
                                                                  time
   t=0        t=15ms      t=100ms     t=250ms     t=2000ms
    │           │           │           │           │
    │           │           │           │           │
    ▼           ▼           ▼           ▼           ▼
Button      UDP        Firebase    Firebase    Grace Period
Pressed    Arrives     Write       Callback      Ends
            on App    Completes    Received

   │◀─────────────────GRACE PERIOD (2 sec)──────────────────▶│

Within grace period:
- If same status: DUPLICATE (no UI update needed)
- If different status: CONFLICT (use timestamp)

After grace period:
- Treat as independent update
```

### 6.4 Conflict Logging

```java
public class ConflictLogger {
    public void logConflict(String tableId, 
                           String localStatus, long localTs,
                           String remoteStatus, long remoteTs,
                           Resolution resolution) {
        Log.w(TAG, String.format(
            "CONFLICT [%s]: local=%s@%d vs remote=%s@%d -> %s",
            tableId, localStatus, localTs, remoteStatus, remoteTs, resolution
        ));
        
        // Optionally send to Firebase Analytics for monitoring
        Bundle bundle = new Bundle();
        bundle.putString("table_id", tableId);
        bundle.putString("resolution", resolution.name());
        bundle.putLong("timestamp_diff", Math.abs(localTs - remoteTs));
        FirebaseAnalytics.getInstance(context).logEvent("sync_conflict", bundle);
    }
}
```

---

## 7. Error Handling & Fallback

### 7.1 Error Scenarios Matrix

| Component | Error | Detection | Fallback |
|-----------|-------|-----------|----------|
| **ESP32 WiFi** | Disconnected | `WiFi.status()` | Retry loop, LED indicator |
| **ESP32 Internet** | No internet | HTTP timeout | UDP-only mode |
| **ESP32 UDP** | Send fails | N/A (fire-forget) | Periodic resend |
| **ESP32 Firebase** | HTTP error | Response code | Queue + retry |
| **Android UDP** | Socket error | Exception | Restart service |
| **Android Firebase** | Listener error | onCancelled | Exponential backoff |
| **Android Room** | DB error | Exception | In-memory fallback |

### 7.2 ESP32 Error Handling

```cpp
// Retry queue for failed Firebase updates
struct PendingUpdate {
    String status;
    unsigned long timestamp;
    unsigned long sequence;
    int retryCount;
};
std::queue<PendingUpdate> firebaseQueue;
const int MAX_RETRIES = 3;

void sendStatusFirebase(unsigned long timestamp, unsigned long sequence) {
    if (!hasInternet) {
        // Queue for later
        queueFirebaseUpdate(currentStatusString, timestamp, sequence);
        return;
    }
    
    // ... HTTP request ...
    
    if (httpCode != HTTP_CODE_OK) {
        queueFirebaseUpdate(currentStatusString, timestamp, sequence);
    }
}

void queueFirebaseUpdate(String status, unsigned long ts, unsigned long seq) {
    PendingUpdate update = {status, ts, seq, 0};
    firebaseQueue.push(update);
    Serial.println("Firebase: Queued for retry");
}

void processFirebaseQueue() {
    if (firebaseQueue.empty() || !hasInternet) {
        return;
    }
    
    PendingUpdate update = firebaseQueue.front();
    firebaseQueue.pop();
    
    // Try to send
    if (sendFirebaseWithResult(update.status, update.timestamp, update.sequence)) {
        Serial.println("Firebase: Retry succeeded");
    } else {
        update.retryCount++;
        if (update.retryCount < MAX_RETRIES) {
            firebaseQueue.push(update);
        } else {
            Serial.println("Firebase: Max retries exceeded, dropping");
        }
    }
}
```

### 7.3 Android Error Handling

#### UdpReceiverService Recovery
```java
private void handleSocketError(Exception e) {
    Log.e(TAG, "UDP socket error", e);
    
    // Close existing socket
    if (socket != null && !socket.isClosed()) {
        socket.close();
    }
    
    // Exponential backoff restart
    long delay = Math.min(30000, 1000 * (1 << restartAttempts));
    restartAttempts++;
    
    handler.postDelayed(() -> {
        if (isRunning) {
            startUdpListener();
        }
    }, delay);
}
```

#### Firebase Reconnection
```java
private void scheduleFirebaseRetry() {
    if (retryCount >= MAX_RETRIES) {
        Log.e(TAG, "Firebase: Max retries exceeded");
        notifyFirebaseUnavailable();
        return;
    }
    
    long delay = RetryPolicy.forFirebase().getDelayMs(retryCount);
    retryCount++;
    
    handler.postDelayed(() -> {
        if (isNetworkAvailable) {
            setupFirebaseTableListener();
        }
    }, delay);
}
```

### 7.4 Offline Mode Behavior

```
┌─────────────────────────────────────────────────────────────────┐
│                    OFFLINE MODE FLOW                            │
│                                                                 │
│  ┌─────────────┐                                                │
│  │   Network   │───▶ Is WiFi Connected?                         │
│  │   Monitor   │           │                                    │
│  └─────────────┘           │                                    │
│                     YES    │    NO                              │
│                      │     └────┐                               │
│                      ▼          │                               │
│               Is Internet?      │                               │
│                 Available?      │                               │
│                      │          │                               │
│               YES    │    NO    │                               │
│                │     │     │    │                               │
│                ▼     │     ▼    │                               │
│           ┌────┴─────┴──────┐   │                               │
│           │  FULL ONLINE    │   │    ┌──────────────────┐       │
│           │  UDP + Firebase │   │    │   FULLY OFFLINE  │       │
│           └─────────────────┘   │    │   Show cached    │       │
│                                 │    │   data from Room │       │
│           ┌─────────────────┐   │    └──────────────────┘       │
│           │  LOCAL-ONLY     │◀──┘                               │
│           │  UDP works      │                                   │
│           │  Firebase queue │                                   │
│           └─────────────────┘                                   │
│                                                                 │
└─────────────────────────────────────────────────────────────────┘
```

### 7.5 Data Loss Prevention

#### Room Database as Buffer
```java
// All updates go through Room first
public void handleAnyUpdate(TableUpdate update) {
    // 1. Write to Room immediately
    executor.execute(() -> {
        tableDao.insertOrUpdate(update.toEntity());
    });
    
    // 2. If from UDP, queue Firebase sync when online
    if (update.getSource() == UpdateSource.UDP && !firebaseOnline) {
        pendingSyncQueue.add(update);
    }
}

// When Firebase comes back online
public void onFirebaseAvailable() {
    for (TableUpdate pending : pendingSyncQueue) {
        syncToFirebase(pending);
    }
    pendingSyncQueue.clear();
}
```

---

## 8. Tradeoffs & Alternatives

### 8.1 Current Design Tradeoffs

| Decision | Benefit | Cost |
|----------|---------|------|
| **UDP for local** | Low latency (~10ms) | No delivery guarantee |
| **Firebase for cloud** | Reliable, persistent | Higher latency (~200ms), needs internet |
| **Room as cache** | Offline support, single source | Additional storage, sync complexity |
| **2-second dedup window** | Catches most duplicates | May miss rapid back-to-back changes |
| **Timestamp-based resolution** | Simple, predictable | Requires clock sync |
| **ESP32 direct Firebase** | Removes bridge dependency | More ESP32 code, uses more power |

### 8.2 Alternative Approaches Considered

#### Alternative 1: WebSocket Instead of UDP
```
Pros:
- Reliable delivery (TCP)
- Bidirectional communication
- Works through NAT

Cons:
- Higher latency than UDP
- More complex ESP32 implementation
- Connection overhead

Decision: Rejected - UDP's simplicity and lower latency are more valuable 
for our local network use case.
```

#### Alternative 2: MQTT Broker
```
Pros:
- Pub/sub model ideal for multiple subscribers
- QoS levels for guaranteed delivery
- Retained messages for late joiners

Cons:
- Requires running/hosting MQTT broker
- Additional infrastructure dependency
- More complex than direct UDP

Decision: Rejected - Adds infrastructure complexity without significant 
benefit for our 1-to-1 communication pattern.
```

#### Alternative 3: Firebase Only (No UDP)
```
Pros:
- Single path, simpler architecture
- Guaranteed delivery and persistence
- No local network requirements

Cons:
- 200-500ms latency for all updates
- Complete dependency on internet
- No offline local operation

Decision: Rejected - Local latency and offline capability are 
critical requirements.
```

#### Alternative 4: UDP Only (No Firebase)
```
Pros:
- Simplest implementation
- Lowest latency
- Works fully offline

Cons:
- No cloud persistence
- No multi-device sync
- No remote monitoring

Decision: Rejected - Cloud sync and remote monitoring are 
required features.
```

#### Alternative 5: BLE Instead of UDP
```
Pros:
- Lower power consumption
- Works without WiFi infrastructure
- Secure pairing

Cons:
- Limited range (~10m)
- Slower throughput
- More complex Android implementation

Decision: Rejected - WiFi range and existing infrastructure 
integration are priorities.
```

### 8.3 Future Considerations

| Enhancement | When to Consider |
|-------------|------------------|
| **mDNS Discovery** | When phone IP changes become a pain point |
| **UDP Acknowledgment** | If packet loss becomes measurable problem |
| **Firebase Auth Tokens** | For production security (currently using secrets) |
| **Message Queue** | If adding more ESP32 devices (10+) |
| **Encryption** | If sensitive data added to protocol |

### 8.4 Risk Assessment

| Risk | Likelihood | Impact | Mitigation |
|------|------------|--------|------------|
| Clock skew causes wrong ordering | Low | Medium | Use sequence numbers |
| Rapid button presses cause conflicts | Low | Low | Debounce + cooldown |
| Firebase goes down | Low | Medium | UDP path continues |
| WiFi goes down | Medium | Medium | LED-only fallback |
| Room DB corruption | Very Low | High | Keep Firebase as backup |
| UDP packets lost | Medium | Low | Periodic resend |

---

## 9. Implementation Roadmap

### Phase 1: Local Database Foundation
**Focus:** Add Room database and modify data flow

Tasks:
- [ ] Add Room dependencies to build.gradle
- [ ] Create TableEntity and TableDao
- [ ] Create AppDatabase singleton
- [ ] Create SyncManager skeleton
- [ ] Modify UdpBridgeService to write to Room instead of Firebase
- [ ] Create TableRepository with StateFlow
- [ ] Update UI to observe StateFlow instead of FirebaseTableManager

### Phase 2: Dual-Source Sync
**Focus:** SyncManager handles both paths

Tasks:
- [ ] Implement full SyncManager with deduplication
- [ ] Implement ConflictResolver
- [ ] Modify FirebaseTableManager to delegate to SyncManager
- [ ] Add conflict logging and metrics
- [ ] Test rapid update scenarios

### Phase 3: ESP32 Firebase Integration
**Focus:** ESP32 sends directly to Firebase

Tasks:
- [ ] Add Firebase REST client to ESP32 firmware
- [ ] Implement internet connectivity check
- [ ] Implement dual-send logic
- [ ] Add sequence number to both paths
- [ ] Test Firebase direct writes

### Phase 4: Enhanced Protocol
**Focus:** Extended UDP format and error handling

Tasks:
- [ ] Extend UDP packet to 16 bytes
- [ ] Update Android parser for extended format
- [ ] Add retry queue on ESP32
- [ ] Add proper error recovery on Android

### Phase 5: Polish & Monitoring
**Focus:** Production readiness

Tasks:
- [ ] Add Firebase Analytics for sync metrics
- [ ] Implement mDNS discovery (optional)
- [ ] Performance testing and optimization
- [ ] Documentation update

---

## Appendix A: Class Diagrams

### SyncManager Class Diagram

```
┌─────────────────────────────────────────────────────────────────┐
│                         SyncManager                              │
├─────────────────────────────────────────────────────────────────┤
│ - tableDao: TableDao                                             │
│ - executor: ExecutorService                                      │
│ - recentUpdates: Map<String, PendingUpdate>                      │
│ - conflictResolver: ConflictResolver                             │
│ - conflictLogger: ConflictLogger                                 │
├─────────────────────────────────────────────────────────────────┤
│ + handleUdpUpdate(tableId, status, timestamp): void              │
│ + handleFirebaseUpdate(tableId, status, timestamp, ...): void    │
│ + handleUserUpdate(tableId, status): void                        │
│ + handleTableRemoved(tableId): void                              │
│ - createOrUpdateEntity(...): TableEntity                         │
│ - scheduleCleanup(tableId, delay): void                          │
│ - updateUdpReceivedTime(tableId, time): void                     │
│ - updateFirebaseReceivedTime(tableId, time): void                │
└─────────────────────────────────────────────────────────────────┘
                              │
                              │ uses
                              ▼
┌─────────────────────────────────────────────────────────────────┐
│                       ConflictResolver                           │
├─────────────────────────────────────────────────────────────────┤
│ + resolve(existing: TableEntity, incoming: TableUpdate)          │
│   : Resolution                                                   │
├─────────────────────────────────────────────────────────────────┤
│ <<enum>> Resolution                                              │
│   ACCEPT_NEW                                                     │
│   KEEP_EXISTING                                                  │
│   DUPLICATE                                                      │
└─────────────────────────────────────────────────────────────────┘
```

---

## Appendix B: Firebase Security Rules

```json
{
  "rules": {
    "tables": {
      "$tableId": {
        ".read": "auth != null",
        ".write": "auth != null",
        ".validate": "$tableId.matches(/^table[0-9]+$/)",
        "status": {
          ".validate": "newData.isString() && newData.val().matches(/^(CLEAN|OCCUPIED|DIRTY)$/)"
        },
        "lastUpdated": {
          ".validate": "newData.isNumber()"
        },
        "source": {
          ".validate": "newData.isString()"
        },
        "deviceId": {
          ".validate": "newData.isString()"
        },
        "sequence": {
          ".validate": "newData.isNumber()"
        }
      }
    }
  }
}
```

---

## Appendix C: Testing Strategy

### Unit Tests
- SyncManager deduplication logic
- ConflictResolver with various scenarios
- TableDao queries
- UDP packet parsing

### Integration Tests
- UDP → Room → StateFlow pipeline
- Firebase → SyncManager → Room pipeline
- Dual-path with simulated delays

### End-to-End Tests
- Button press on ESP32 → UI update
- Both paths simultaneously
- Offline/online transitions
- Conflict scenarios

---

*Document Version: 1.0*  
*Last Updated: January 2026*