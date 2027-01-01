# OpenRT Native 8.0.0 — Regras R8 / ProGuard

# Preserva nomes de arquivo e números de linha em stack traces para diagnóstico
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Receivers registrados no AndroidManifest.xml
-keep class app.openrt.nativeapp.LimitResetReceiver { *; }
-keep class app.openrt.nativeapp.ReminderReceiver { *; }
-keep class app.openrt.nativeapp.BootReceiver { *; }

# ViewModel instanciado por reflexão via ViewModelProvider
-keepclassmembers class app.openrt.nativeapp.ui.ChatViewModel { <init>(); }

# OkHttp3 (evita avisos de módulos opcionais ausentes no classpath Android)
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Jsoup
-dontwarn org.jsoup.**
