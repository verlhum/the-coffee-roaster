# Project-specific ProGuard / R8 configuration for The Coffee Roaster.
# Room generates DAO/Database implementations via KSP; keep entity & relation metadata intact if R8 minification is enabled in future releases.
-keep class com.example.coffeeroaster.data.database.entity.** { *; }
-keep class com.example.coffeeroaster.data.database.relation.** { *; }
-keep class com.example.coffeeroaster.data.backup.BackupData { *; }
