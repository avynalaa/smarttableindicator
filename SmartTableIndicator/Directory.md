# SmartTableIndicator File Directory & Functionality

## Project Structure Overview
This Android application manages smart table indicators for restaurant/service management, providing real-time table status monitoring with Firebase integration.

## Root Configuration Files

### Build & Configuration
- **build.gradle.kts**: Root project build configuration with Android plugin and Google Services
- **settings.gradle.kts**: Gradle settings for project modules
- **gradle.properties**: Gradle build properties and configurations
- **libs.versions.toml**: Version catalog for dependency management
- **.gitignore**: Git ignore rules for build artifacts and sensitive files
- **.firebaserc**: Firebase project configuration

### App Module (app/)
- **app/build.gradle.kts**: App module build configuration with dependencies
- **app/google-services.json**: Firebase configuration file
- **app/proguard-rules.pro**: ProGuard obfuscation rules for release builds
- **app/.gitignore**: App-specific git ignore rules

## Source Code Structure (app/src/main/)

### Core Application Files

#### Activities (app/src/main/java/.../activities/)
- **MainActivity.java**: Main dashboard displaying table status grid with real-time Firebase updates, network monitoring, and navigation drawer
- **LoginActivity.java**: User authentication interface with encrypted credential storage
- **SplashActivity.java**: App startup screen with animated video splash and theme detection
- **SettingsActivity.java**: User preferences management including theme selection and notifications
- **HelpActivity.java**: Help documentation and support information display

#### Application Class
- **SmartTableIndicatorApp.java**: Application entry point handling theme initialization and Firebase Installation ID

#### Adapters (app/src/main/java/.../adapters/)
- **TableAdapter.java**: RecyclerView adapter for displaying table status cards in grid layout

#### Configuration (app/src/main/java/.../config/)
- **Constants.java**: Application-wide constants including Firebase paths, status values, and UI configurations

#### Core Framework (app/src/main/java/.../core/)
- **AppError.java**: Unified error representation with categorized error types
- **AppResult.java**: Generic result wrapper for success/failure operations
- **ErrorMapper.java**: Error mapping utility converting Firebase/system errors to user-friendly messages

#### Data Management (app/src/main/java/.../data/managers/)
- **FirebaseTableManager.java**: Firebase Realtime Database operations for table status management

#### Models (app/src/main/java/.../models/)
- **TableModel.java**: Table entity with status enumeration (AVAILABLE, OCCUPIED, DIRTY)
- **FirebaseTableData.java**: Firebase data transfer object for table information

#### Repository Layer (app/src/main/java/.../repository/)
- **BaseFirebaseRepository.java**: Base repository with common Firebase operations, retry logic, and timeout handling

#### Services (app/src/main/java/.../services/)
- **NotificationHelper.java**: Notification creation and management utilities
- **services/network/NetworkMonitorManager.java**: Network connectivity monitoring with callback interfaces
- **services/notification/NotificationManager.java**: System notification channel management
- **services/notification/SmartTableMessagingService.java**: Firebase Cloud Messaging service implementation

#### UI Management (app/src/main/java/.../ui/)
- **UiErrorDisplayer.java**: Centralized error display handling with context-aware messaging
- **ui/managers/UIStateManager.java**: UI state management for loading, empty, and error states
- **ui/managers/NavigationManager.java**: Navigation drawer and activity transition management
- **ui/managers/ProfileImageManager.java**: User profile image handling and display

#### Utilities (app/src/main/java/.../utils/)
- **RetryPolicy.java**: Configurable retry logic for failed operations
- **ValidationUtils.java**: Input validation utilities
- **utils/network/NetworkManager.java**: Network connectivity utilities and status checking
- **utils/network/NetworkUtils.java**: Static network utility methods
- **utils/storage/EncryptedPrefs.java**: Secure SharedPreferences wrapper using Android EncryptedSharedPreferences
- **utils/storage/PreferencesManager.java**: High-level preferences management with encrypted storage

#### Background Processing (app/src/main/java/.../workers/)
- **WriteRetryWorker.java**: WorkManager implementation for retrying failed Firebase write operations

## Resources (app/src/main/res/)

### Layouts (app/src/main/res/layout/)
- **activity_main.xml**: Main activity layout with drawer navigation and table grid
- **activity_login.xml**: Login form layout with input fields and branding
- **activity_splash.xml**: Splash screen layout with video texture view
- **activity_settings.xml**: Settings screen layout with preference options
- **activity_help.xml**: Help screen layout with documentation content
- **content_main.xml**: Main content area layout
- **item_table.xml**: Individual table item layout for RecyclerView
- **nav_header_main.xml**: Navigation drawer header with user profile

### Drawables (app/src/main/res/drawable*/)
- **ic_*.xml**: Vector drawable icons for various UI elements
- **splash_*.xml**: Splash screen related drawables
- **custom_card_background.xml**: Custom card styling for table items
- **nav_item_background_selector.xml**: Navigation item background states
- **circle_background.xml**: Circular background drawable
- **transparent_*.xml**: Transparent drawable resources

### Values (app/src/main/res/values*/)
- **strings.xml**: Application text strings and labels
- **colors.xml**: Color palette definitions
- **dimens.xml**: Dimension values for spacing and sizing
- **themes.xml**: Application theme definitions
- **ic_notification_icon.xml**: Notification icon configuration

### Theme Variants
- **values-night/**: Dark theme color and style overrides
- **values-v23/**: API 23+ specific theme configurations
- **values-v31/**: API 31+ specific theme configurations
- **values-land/**: Landscape orientation specific dimensions
- **values-w600dp/**: Tablet-specific dimension overrides
- **values-w1240dp/**: Large tablet dimension overrides

### Menus (app/src/main/res/menu/)
- **drawer_menu.xml**: Navigation drawer menu items
- **menu_main.xml**: Main activity toolbar menu

### Raw Resources (app/src/main/res/raw*/)
- **splash_light.mp4**: Light theme splash video
- **splash_dark.mp4**: Dark theme splash video (in raw-night/)

### XML Configuration (app/src/main/res/xml/)
- **backup_rules.xml**: Android backup configuration
- **data_extraction_rules.xml**: Data extraction rules for app bundles

### Launcher Icons (app/src/main/res/mipmap-*/)
Multiple density variants of application launcher icons in various formats (webp)

## Test Files (app/src/test/)

### Unit Tests (app/src/test/java/.../core/)
- **ErrorMapperTest.java**: Unit tests for error mapping functionality

### Utility Tests (app/src/test/java/.../utils/)
- **EncryptedPrefsTest.java**: Tests for encrypted preferences functionality
- **RetryPolicyTest.java**: Tests for retry policy logic

## Build System (gradle/)
- **gradle/wrapper/**: Gradle wrapper files for consistent build environment

## External Dependencies
- Firebase Realtime Database for data synchronization
- Firebase Cloud Messaging for push notifications
- Android Architecture Components (WorkManager, etc.)
- Material Design Components
- Encrypted SharedPreferences for secure storage
- CircleImageView for profile images

## Key Features
1. **Real-time Table Monitoring**: Live status updates via Firebase
2. **Secure Authentication**: Encrypted credential storage
3. **Network Resilience**: Automatic retry logic and offline handling
4. **Theme Support**: Light/dark mode with system integration
5. **Push Notifications**: Table status alerts via FCM
6. **Responsive UI**: Adaptive layouts for different screen sizes
7. **Error Handling**: Comprehensive error mapping and user feedback
