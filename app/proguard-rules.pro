-dontwarn io.github.libxposed.**
-dontwarn de.robv.android.xposed.**

-keep class io.github.libxposed.** { *; }
-keep class de.robv.android.xposed.** { *; }

-keep class ir.ghostshare.HookEntry { *; }
-keep class ir.ghostshare.HookEntry$** { *; }
-keep class ir.ghostshare.UrlCleaner { *; }
-keep class ir.ghostshare.UrlCleaner$** { *; }
-keep class ir.ghostshare.ShortLinkResolver { *; }
-keep class ir.ghostshare.ShortLinkResolver$** { *; }
-keep class ir.ghostshare.GhostConfig { *; }
-keep class ir.ghostshare.GhostConfig$** { *; }
-keep class ir.ghostshare.SiteRule { *; }
-keep class ir.ghostshare.MainActivity { *; }
-keep class ir.ghostshare.SettingsActivity { *; }
-keep class ir.ghostshare.NotificationReceiver { *; }
-keep class ir.ghostshare.RestoreTileService { *; }
-keep class ir.ghostshare.NotificationWidgetProvider { *; }

-keep class * implements io.github.libxposed.api.XposedInterface$Hooker { *; }
-keep class * extends io.github.libxposed.api.XposedModule { *; }
