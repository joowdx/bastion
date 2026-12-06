# Bastion's own classes: keep everything (small; avoids surprises with DPM/Knox callbacks).
-keep class com.bastion.kiosk.** { *; }

# Knox SDK is compileOnly and provided by the device.
-dontwarn com.samsung.android.knox.**

# 003 self-provisioning: adb client, its native SPAKE2 binding, Conscrypt (JNI + reflection).
-keep class io.github.muntashirakon.** { *; }
-keep class org.conscrypt.** { *; }
-dontwarn org.conscrypt.**
-dontwarn javax.naming.**
