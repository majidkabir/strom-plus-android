# kotlinx.serialization keeps its own rules; Ktor/OkHttp warn about optional platform classes.
-dontwarn org.slf4j.**
-dontwarn java.lang.management.**

# The Go library (gomobile) calls back into these classes through JNI.
-keep class go.** { *; }
-keep class stromtesla.** { *; }
