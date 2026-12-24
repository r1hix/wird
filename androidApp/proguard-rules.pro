# Keep Room 3 generated database implementation & constructor intact.
-keep class app.wird.shared.quran.db.*_Impl { *; }
-keep class app.wird.shared.quran.db.QuranDatabaseConstructor { *; }
# Keep Glance widget receivers instantiated by the launcher.
-keep public class * extends androidx.glance.appwidget.GlanceAppWidgetReceiver { *; }
