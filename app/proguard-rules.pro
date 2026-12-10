# Keep Google Play Billing AIDL / Parcelables and listener interfaces
-keep class com.android.vending.billing.** { *; }
-keep class com.android.billingclient.api.** { *; }

# Keep Kotlin coroutines metadata used by DataStore and Billing KTX
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}

# Preserve line numbers for clean crash stack traces
-keepattributes SourceFile,LineNumberTable
