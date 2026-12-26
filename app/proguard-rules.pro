# Keep manifest-declared components and AppWidget providers
-keep class com.example.bluetooth.BluetoothEventReceiver { *; }
-keep class com.example.bluetooth.BluetoothBootReceiver { *; }
-keep class com.example.bluetooth.BluetoothMonitorService { *; }
-keep class com.example.widget.AuraPodWidgetProvider { *; }
-keep class com.example.ui.popup.PopupCardActivity { *; }

# Keep Room entities, DAOs, and database implementation
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keep class com.example.data.db.AuraPodDatabase_Impl { *; }

# Preserve source/line info for stack traces
-keepattributes SourceFile,LineNumberTable
