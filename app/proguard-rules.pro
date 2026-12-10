# ---------------------------------------------------------------------------
# IPO Tracker — R8 rules
# ---------------------------------------------------------------------------

-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keepattributes *Annotation*, InnerClasses, Signature, Exceptions

# --- kotlinx.serialization -------------------------------------------------
# Serializers are generated as nested classes and looked up reflectively by name.
-keepclassmembers class **$$serializer { *; }
-keepclasseswithmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.prabh.ipotracker.**$$serializer { *; }
-keepclassmembers class com.prabh.ipotracker.** {
    *** Companion;
}
-dontnote kotlinx.serialization.**

# --- Ktor / OkHttp ---------------------------------------------------------
-dontwarn org.slf4j.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-keepclassmembers class io.ktor.** { volatile <fields>; }
# JVM-only debug hooks Ktor references; absent on Android.
-dontwarn java.lang.management.ManagementFactory
-dontwarn java.lang.management.RuntimeMXBean

# --- Room ------------------------------------------------------------------
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-dontwarn androidx.room.paging.**

# --- Koin ------------------------------------------------------------------
-keep class org.koin.** { *; }
-keepclassmembers class * { public <init>(...); }

# --- Coroutines ------------------------------------------------------------
-dontwarn kotlinx.coroutines.**
-keepclassmembers class kotlinx.coroutines.** { volatile <fields>; }

# --- WorkManager -----------------------------------------------------------
-keep class * extends androidx.work.CoroutineWorker { <init>(...); }
-keep class * extends androidx.work.Worker { <init>(...); }
