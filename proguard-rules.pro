# login Google lewat Credential Manager (dimuat lewat refleksi)
-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.playservices.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
# pustaka opsional yang nggak ikut dipasang
-dontwarn com.google.re2j.**
-dontwarn org.jspecify.annotations.**
