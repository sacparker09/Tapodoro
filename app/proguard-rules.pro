# Preserve line numbers and source file names in stack traces.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Garmin Connect IQ SDK: Garmin Connect sends IQDevice/IQApp objects in broadcasts, and Android
# rebuilds them by class name, so the SDK's classes must keep their names (a renamed IQDevice
# crashed the release build on phones with Garmin Connect). Its message codec also uses
# reflection.
-keep class com.garmin.** { *; }
-keep interface com.garmin.** { *; }
-dontwarn com.garmin.**
