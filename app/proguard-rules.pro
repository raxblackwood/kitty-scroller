# AntiScroller Kitty Proguard & R8 Optimization Rules
-keep class com.antiscroller.kitty.service.KittyAccessibilityService { *; }
-keep class com.antiscroller.kitty.admin.KittyAdminReceiver { *; }
-keep class com.antiscroller.kitty.receiver.BootReceiver { *; }
-keep class com.antiscroller.kitty.ui.KittyCurtainView { *; }
-keep class com.antiscroller.kitty.ui.** { *; }
-keep class com.antiscroller.kitty.worker.** { *; }
-keep class com.antiscroller.kitty.billing.** { *; }
-keep class com.antiscroller.kitty.guardian.** { *; }
-keep class com.antiscroller.kitty.auth.** { *; }
-keep class com.antiscroller.kitty.data.** { *; }

# Strip per-event verbose logging from release (the accessibility service logs every scroll event)
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# WorkManager Workers
-keep class * extends androidx.work.ListenableWorker {
    <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Google Play Billing Client
-keep class com.android.billingclient.api.** { *; }
-dontwarn com.android.billingclient.api.**

# BouncyCastle: only the Ed25519 verifier is used, the rest is stripped
-dontwarn org.bouncycastle.**

# Android Credential Manager & Google Identity
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
