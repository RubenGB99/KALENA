# Only for the "minified" emulator-test build: the entry points the instrumented tests call.
-keep class com.rubengb.kalena.KalenaApp { public *; }
-keepclassmembers class com.rubengb.kalena.di.AppContainer { public *; }
