package ir.ghostshare

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Binder
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.PersistableBundle
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import java.io.File
import java.lang.reflect.Executable
import java.lang.reflect.Member
import java.lang.reflect.Modifier
import java.util.Collections
import java.util.concurrent.Future
import java.util.concurrent.FutureTask
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

class HookEntry : XposedModule() {

    companion object {
        private const val TAG = "GhostShare"
        private const val MAX_SHARE_INTENT_DEPTH = 4
        private const val SHARE_RESOLVE_TIMEOUT_MS = 2_500L
        private const val SHARE_RESOLVE_CACHE_SIZE = 16
        private const val SHARE_RESOLVE_MAX_THREADS = 2
        private const val SHARE_RESOLVE_FAILURE_TTL_MS = 30_000L

        @Volatile
        private var systemContext: Context? = null

        @Volatile
        private var showRestoreNotification = true

        @Volatile
        private var config = GhostConfig()

        @Volatile
        private var systemReceiversRegistered = false

        @Volatile
        private var lastRestoredText: String? = null
        @Volatile
        private var lastRestoredTimestamp: Long = 0L

        private val clipSequence = AtomicLong(0L)

        private fun isRecentlyRestored(text: String?): Boolean {
            if (text.isNullOrEmpty()) return false
            val now = SystemClock.elapsedRealtime()
            return (now - lastRestoredTimestamp < 4000L) && (text == lastRestoredText)
        }

        private fun recordRestoredText(text: String) {
            lastRestoredText = text
            lastRestoredTimestamp = SystemClock.elapsedRealtime()
        }

        private val isProcessing = ThreadLocal<Boolean>()
        private val isProcessingShare = ThreadLocal<Boolean>()

        /**
         * At most [SHARE_RESOLVE_MAX_THREADS] lookups run at once and nothing is queued: when both
         * workers are busy (e.g. stuck on a slow network) new lookups are skipped, not stacked.
         * A timed-out lookup can't be interrupted reliably, so it keeps its worker until its own
         * connect/read timeouts end it.
         */
        private val shareResolveExecutor by lazy {
            ThreadPoolExecutor(
                0, SHARE_RESOLVE_MAX_THREADS, 30L, TimeUnit.SECONDS, SynchronousQueue<Runnable>()
            ) { r -> Thread(r, "ghostshare-share-resolve").apply { isDaemon = true } }
        }

        private fun <V> lruMap(): MutableMap<String, V> = Collections.synchronizedMap(
            object : LinkedHashMap<String, V>(SHARE_RESOLVE_CACHE_SIZE, 0.75f, true) {
                override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, V>?) =
                    size > SHARE_RESOLVE_CACHE_SIZE
            }
        )

        /** Resolved share texts, so EXTRA_TEXT, ClipData and nested intents cost one lookup. */
        private val shareResolveCache: MutableMap<String, String> = lruMap()

        /** Texts whose lookup recently failed or timed out, with the time until which they're skipped. */
        private val shareResolveFailures: MutableMap<String, Long> = lruMap()

        /** Lookups still running, so a repeat of the same text waits on it instead of starting another. */
        private val shareResolveInFlight: MutableMap<String, Future<String?>> = lruMap()

        /** One deadline for the whole activity start being handled on this thread. */
        private val shareResolveDeadline = ThreadLocal<Long>()

        @Volatile
        private var mainHandler: Handler? = null

        private fun getMainHandler(): Handler? {
            val looper = Looper.getMainLooper() ?: return null
            if (mainHandler == null) {
                synchronized(this) {
                    if (mainHandler == null) {
                        mainHandler = Handler(looper)
                    }
                }
            }
            return mainHandler
        }

        private val hookedMethods = Collections.synchronizedSet(HashSet<Member>())

        private val configHandler: Handler by lazy {
            val thread = HandlerThread("ghostshare-config")
            thread.start()
            Handler(thread.looper)
        }

        private val resolveHandler: Handler by lazy {
            val thread = HandlerThread("ghostshare-resolve")
            thread.start()
            Handler(thread.looper)
        }

        private val SERVICE_CLASS_NAMES = listOf(
            "com.android.server.clipboard.ClipboardService",
            "com.android.server.ClipboardService",
            "com.android.server.SemClipboardService",
            "com.android.server.clipboard.MiuiClipboardService",
            "com.samsung.android.server.clipboardservice.ClipboardService"
        )

        private val ACTIVITY_SERVICE_CLASS_NAMES = listOf(
            "com.android.server.wm.ActivityTaskManagerService",
            "com.android.server.am.ActivityManagerService"
        )

        private val ACTIVITY_START_METHOD_NAMES = setOf(
            "startActivity",
            "startActivityAsUser",
            "startActivityAsCaller",
            "startActivities"
        )
    }

    override fun onModuleLoaded(param: XposedModuleInterface.ModuleLoadedParam) {
        logI("Module loaded: process=${param.processName} systemServer=${param.isSystemServer} api=$apiVersion framework=$frameworkName")
    }

    override fun onSystemServerStarting(param: XposedModuleInterface.SystemServerStartingParam) {
        hookSystemServer(param.classLoader)
    }

    private fun logI(message: String) {
        try { log(Log.INFO, TAG, message) } catch (_: Throwable) {}
    }

    private fun logE(message: String) {
        try { log(Log.ERROR, TAG, message) } catch (_: Throwable) {}
    }

    private fun findClass(name: String, loader: ClassLoader?): Class<*>? = try {
        if (loader != null) Class.forName(name, false, loader) else Class.forName(name)
    } catch (_: Throwable) {
        null
    }

    private fun invokeStaticString(clazz: Class<*>, methodName: String, argument: String): Any? = try {
        val method = clazz.getMethod(methodName, String::class.java)
        method.isAccessible = true
        method.invoke(null, argument)
    } catch (_: Throwable) {
        null
    }

    private fun hookExecutable(executable: Executable, hooker: XposedInterface.Hooker): Boolean {
        if (executable is java.lang.reflect.Method && Modifier.isAbstract(executable.modifiers)) return false
        return try {
            hook(executable).intercept(hooker)
            true
        } catch (t: Throwable) {
            logE("Failed to hook ${executable.declaringClass.name}.${executable.name}: ${t.message}")
            false
        }
    }

    private fun hookAllMethods(clazz: Class<*>, name: String, hooker: XposedInterface.Hooker) {
        for (method in clazz.declaredMethods) {
            if (method.name == name) hookExecutable(method, hooker)
        }
    }

    private fun hookAllConstructors(clazz: Class<*>, hooker: XposedInterface.Hooker) {
        for (constructor in clazz.declaredConstructors) {
            hookExecutable(constructor, hooker)
        }
    }

    private fun hookSystemServer(classLoader: ClassLoader) {
        try {
            logI("Initializing in system_server (Android ${Build.VERSION.RELEASE}, SDK ${Build.VERSION.SDK_INT}, API $apiVersion)...")

            ensureSystemContext(null)
            systemContext?.let { registerSystemReceivers(it) }

            hookSystemServerLifecycle(classLoader)
            hookActiveClipboardFromServiceManager(classLoader)
            hookServiceManagerAddService(classLoader)
            hookSystemServicePublish(classLoader)
            hookKnownServiceClasses(classLoader)
            hookActivityStartServices(classLoader)
            scheduleContextRetries(classLoader)
        } catch (t: Throwable) {
            logE("Safe isolation: error in hookSystemServer: ${t.message}")
        }
    }

    private fun hookSystemServerLifecycle(classLoader: ClassLoader) {
        try {
            val systemServerClass = findClass("com.android.server.SystemServer", classLoader) ?: return
            val lifecycleHooker = XposedInterface.Hooker { chain ->
                val result = chain.proceed()
                try {
                    ensureSystemContext(null)
                    systemContext?.let { registerSystemReceivers(it) }
                    hookActiveClipboardFromServiceManager(classLoader)
                } catch (_: Throwable) {}
                result
            }
            hookAllMethods(systemServerClass, "startOtherServices", lifecycleHooker)
            hookAllMethods(systemServerClass, "startBootstrapServices", lifecycleHooker)
        } catch (t: Throwable) {
            logE("Warning: could not hook SystemServer lifecycle: ${t.message}")
        }
    }

    private fun scheduleContextRetries(classLoader: ClassLoader) {
        val retries = listOf(500L, 1500L, 3000L, 6000L)
        for (delay in retries) {
            getMainHandler()?.postDelayed({
                try {
                    if (systemContext != null && systemReceiversRegistered) {
                        return@postDelayed
                    }
                    if (systemContext == null) {
                        ensureSystemContext(null)
                    }
                    systemContext?.let { registerSystemReceivers(it) }
                    hookActiveClipboardFromServiceManager(classLoader)
                } catch (_: Throwable) {}
            }, delay)
        }
    }

    private fun hookActiveClipboardFromServiceManager(classLoader: ClassLoader) {
        try {
            val smClass = findClass("android.os.ServiceManager", classLoader)
                ?: findClass("android.os.ServiceManager", null)
                ?: return
            val binder = invokeStaticString(smClass, "getService", Context.CLIPBOARD_SERVICE)
                ?: invokeStaticString(smClass, "checkService", Context.CLIPBOARD_SERVICE)
                ?: invokeStaticString(smClass, "getService", "clipboard")
                ?: invokeStaticString(smClass, "checkService", "clipboard")

            if (binder != null) {
                logI("Found active clipboard binder: ${binder.javaClass.name}")
                hookClipboardMethods(binder.javaClass)
            }
        } catch (t: Throwable) {
            logE("Warning: could not inspect active ServiceManager binder: ${t.message}")
        }
    }

    private fun hookServiceManagerAddService(classLoader: ClassLoader) {
        try {
            val smClass = findClass("android.os.ServiceManager", classLoader)
                ?: findClass("android.os.ServiceManager", null)
                ?: return
            hookAllMethods(smClass, "addService", XposedInterface.Hooker { chain ->
                try {
                    val name = chain.args.getOrNull(0) as? String
                    if (name == Context.CLIPBOARD_SERVICE || name == "clipboard") {
                        val binderObj = chain.args.getOrNull(1)
                        if (binderObj != null) {
                            logI("ServiceManager.addService detected: ${binderObj.javaClass.name}")
                            hookClipboardMethods(binderObj.javaClass)
                        }
                    }
                } catch (t: Throwable) {
                    logE("Error in ServiceManager hook: ${t.message}")
                }
                chain.proceed()
            })
        } catch (t: Throwable) {
            logE("Warning: could not hook ServiceManager.addService: ${t.message}")
        }
    }

    private fun hookSystemServicePublish(classLoader: ClassLoader) {
        try {
            val systemServiceClass = findClass("com.android.server.SystemService", classLoader) ?: return
            hookAllMethods(systemServiceClass, "publishBinderService", XposedInterface.Hooker { chain ->
                try {
                    val svc = chain.thisObject
                    if (svc != null && systemContext == null) {
                        try {
                            val getCtx = svc.javaClass.getMethod("getContext")
                            val ctx = getCtx.invoke(svc) as? Context
                            if (ctx != null) {
                                systemContext = ctx
                                registerSystemReceivers(ctx)
                            }
                        } catch (_: Throwable) {}
                    }
                    val name = chain.args.getOrNull(0) as? String
                    if (name == Context.CLIPBOARD_SERVICE || name == "clipboard") {
                        val binderObj = chain.args.getOrNull(1)
                        if (binderObj != null) {
                            logI("publishBinderService: ${binderObj.javaClass.name}")
                            hookClipboardMethods(binderObj.javaClass)
                        }
                    }
                } catch (t: Throwable) {
                    logE("Error in publishBinderService: ${t.message}")
                }
                chain.proceed()
            })
        } catch (t: Throwable) {
            logE("Warning: could not hook SystemService: ${t.message}")
        }
    }

    private fun hookKnownServiceClasses(classLoader: ClassLoader) {
        for (serviceName in SERVICE_CLASS_NAMES) {
            val serviceClass = findClass(serviceName, classLoader) ?: continue

            try {
                hookAllConstructors(serviceClass, XposedInterface.Hooker { chain ->
                    val result = chain.proceed()
                    try {
                        val svc = chain.thisObject
                        if (svc != null) {
                            try {
                                val getCtx = svc.javaClass.getMethod("getContext")
                                val ctx = getCtx.invoke(svc) as? Context
                                if (ctx != null) {
                                    systemContext = ctx
                                    registerSystemReceivers(ctx)
                                }
                            } catch (_: Throwable) {
                                val ctx = chain.args.firstOrNull { it is Context } as? Context
                                if (ctx != null) {
                                    systemContext = ctx
                                    registerSystemReceivers(ctx)
                                }
                            }
                        }
                    } catch (t: Throwable) {
                        logE("Failed to capture context from constructor: ${t.message}")
                    }
                    result
                })
            } catch (_: Throwable) {}

            try {
                hookAllMethods(serviceClass, "clipboardAccessAllowed", XposedInterface.Hooker { chain ->
                    var allowed = false
                    try {
                        allowed = chain.args.any { it is String && it == Constants.APP_PACKAGE }
                    } catch (_: Throwable) {}
                    if (allowed) true else chain.proceed()
                })
            } catch (_: Throwable) {}

            hookClipboardMethods(serviceClass)

            val implClass = findClass("$serviceName\$ClipboardImpl", classLoader)
            if (implClass != null) {
                hookClipboardMethods(implClass)
            }

            try {
                for (declared in serviceClass.declaredClasses) {
                    hookClipboardMethods(declared)
                }
            } catch (_: Throwable) {}
        }
    }

    private fun hookActivityStartServices(classLoader: ClassLoader) {
        for (className in ACTIVITY_SERVICE_CLASS_NAMES) {
            val clazz = findClass(className, classLoader) ?: continue
            try {
                for (method in clazz.declaredMethods) {
                    if (method.name !in ACTIVITY_START_METHOD_NAMES) continue
                    if (Modifier.isAbstract(method.modifiers)) continue
                    val hasIntentParam = method.parameterTypes.any {
                        it == Intent::class.java || it == Array<Intent>::class.java
                    }
                    if (!hasIntentParam) continue
                    if (hookedMethods.add(method)) {
                        if (hookExecutable(method, shareHooker)) {
                            val sig = method.parameterTypes.joinToString(", ") { it.simpleName }
                            logI("Hooked share method: ${method.declaringClass.name}.${method.name}($sig)")
                        } else {
                            hookedMethods.remove(method)
                        }
                    }
                }
            } catch (t: Throwable) {
                logE("Failed to inspect activity start methods on $className: ${t.message}")
            }
        }
    }

    private val shareHooker = XposedInterface.Hooker { chain ->
        if (!config.cleanSharedLinks || isProcessingShare.get() == true) {
            chain.proceed()
        } else {
            var replacement: Array<Any?>? = null
            try {
                isProcessingShare.set(true)
                shareResolveDeadline.set(SystemClock.elapsedRealtime() + SHARE_RESOLVE_TIMEOUT_MS)
                replacement = handleActivityStart(chain)
            } catch (t: Throwable) {
                logE("Error inside activity start share hook: ${t.message}")
            } finally {
                isProcessingShare.remove()
                shareResolveDeadline.remove()
            }
            if (replacement != null) chain.proceed(replacement) else chain.proceed()
        }
    }

    private fun handleActivityStart(chain: XposedInterface.Chain): Array<Any?>? {
        val args = chain.args
        if (args.isEmpty()) return null

        val callingPackage = extractCallingPackage(args)
        if (callingPackage == Constants.APP_PACKAGE || !config.shouldClean(callingPackage)) {
            return null
        }

        var modified = false
        var newArgs: Array<Any?>? = null

        for (i in args.indices) {
            val arg = args[i]
            if (arg is Intent) {
                if (isShareIntent(arg)) {
                    val cleaned = cleanShareIntent(arg, 0)
                    if (cleaned != null) {
                        if (newArgs == null) {
                            newArgs = arrayOfNulls(args.size)
                            for (j in args.indices) newArgs[j] = args[j]
                        }
                        newArgs[i] = cleaned
                        modified = true
                    }
                }
            } else if (arg is Array<*> && arg.isArrayOf<Intent>()) {
                var arrayChanged = false
                val copied = Array<Intent?>(arg.size) { idx -> arg[idx] as? Intent }
                for (k in copied.indices) {
                    val item = copied[k] ?: continue
                    if (isShareIntent(item)) {
                        val cleaned = cleanShareIntent(item, 0)
                        if (cleaned != null) {
                            copied[k] = cleaned
                            arrayChanged = true
                        }
                    }
                }
                if (arrayChanged) {
                    if (newArgs == null) {
                        newArgs = arrayOfNulls(args.size)
                        for (j in args.indices) newArgs[j] = args[j]
                    }
                    newArgs[i] = copied
                    modified = true
                }
            }
        }

        if (modified) {
            logI("Cleaned shared intent (system_server) for: ${if (callingPackage.isNotEmpty()) callingPackage else "unknown"}")
        }
        return if (modified) newArgs else null
    }

    private fun extractCallingPackage(args: List<Any?>): String {
        for (i in 1 until minOf(args.size, 4)) {
            val candidate = args[i] as? String
            if (!candidate.isNullOrEmpty() && candidate.contains('.')) {
                return candidate
            }
        }
        return ""
    }

    private fun isShareIntent(intent: Intent): Boolean {
        val action = try { intent.action } catch (_: Throwable) { null } ?: return false
        return action == Intent.ACTION_SEND ||
            action == Intent.ACTION_SEND_MULTIPLE ||
            action == Intent.ACTION_CHOOSER
    }

    @Suppress("DEPRECATION")
    private fun readNestedIntent(intent: Intent): Intent? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        } else {
            intent.getParcelableExtra(Intent.EXTRA_INTENT)
        }
    } catch (_: Throwable) {
        null
    }

    private fun cleanShareIntent(original: Intent, depth: Int): Intent? {
        if (depth > MAX_SHARE_INTENT_DEPTH) return null
        val action = try { original.action } catch (_: Throwable) { null } ?: return null
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE && action != Intent.ACTION_CHOOSER) {
            return null
        }

        var copy: Intent? = null
        fun ensureCopy(): Intent = copy ?: Intent(original).also { copy = it }

        if (action == Intent.ACTION_CHOOSER) {
            val nested = readNestedIntent(original)
            if (nested != null) {
                val cleanedNested = cleanShareIntent(nested, depth + 1)
                if (cleanedNested != null) {
                    try {
                        ensureCopy().putExtra(Intent.EXTRA_INTENT, cleanedNested)
                    } catch (_: Throwable) {}
                }
            }
        }

        val textCharSeq = try {
            original.getCharSequenceExtra(Intent.EXTRA_TEXT)
        } catch (_: Throwable) {
            null
        }
        val textString = textCharSeq?.toString()
        if (!textString.isNullOrEmpty()) {
            val cleanedText = cleanSharedText(textString)
            if (cleanedText != null && cleanedText != textString) {
                try {
                    ensureCopy().putExtra(Intent.EXTRA_TEXT, cleanedText)
                } catch (_: Throwable) {}
            }
        }

        val htmlString = try {
            original.getStringExtra(Intent.EXTRA_HTML_TEXT)
        } catch (_: Throwable) {
            null
        }
        if (!htmlString.isNullOrEmpty()) {
            val cleanedHtml = UrlCleaner.clean(htmlString)
            if (cleanedHtml != null && cleanedHtml != htmlString) {
                try {
                    ensureCopy().putExtra(Intent.EXTRA_HTML_TEXT, cleanedHtml)
                } catch (_: Throwable) {}
            }
        }

        val clip = try {
            original.clipData
        } catch (_: Throwable) {
            null
        }
        if (clip != null) {
            val cleanedClip = cleanClipData(clip)?.newClip
            val finalClip = resolveClipShortLinks(cleanedClip ?: clip) ?: cleanedClip
            if (finalClip != null) {
                try {
                    ensureCopy().clipData = finalClip
                } catch (_: Throwable) {}
            }
        }

        return copy
    }

    /** Cleans shared text and, if enabled, resolves Instagram /share/ links in it. Null if unchanged. */
    private fun cleanSharedText(text: String): String? {
        val cleaned = UrlCleaner.clean(text) ?: text
        val result = resolveShortLinksBlocking(cleaned) ?: cleaned
        return if (result != text) result else null
    }

    private fun resolveClipShortLinks(clip: ClipData): ClipData? {
        if (!config.resolveShortLinks || clip.itemCount <= 0) return null
        var changed = false
        val items = ArrayList<ClipData.Item>(clip.itemCount)
        for (i in 0 until clip.itemCount) {
            val item = clip.getItemAt(i) ?: continue
            val text = item.text?.toString()
            val resolved = if (text.isNullOrEmpty()) null else resolveShortLinksBlocking(text)
            if (resolved != null && resolved != text) {
                changed = true
                items.add(ClipData.Item(resolved, item.htmlText, item.intent, item.uri))
            } else {
                items.add(item)
            }
        }
        if (!changed || items.isEmpty()) return null
        val result = ClipData(clip.description, items[0])
        for (i in 1 until items.size) result.addItem(items[i])
        return result
    }

    /**
     * Resolves Instagram /share/ links in shared text before the share goes through.
     *
     * All lookups for one activity start share a single deadline ([SHARE_RESOLVE_TIMEOUT_MS] in
     * total), failed or timed-out texts are skipped for [SHARE_RESOLVE_FAILURE_TTL_MS], and a text
     * that is already being looked up is waited on rather than looked up again. On failure the
     * text is shared as is (still cleaned of normal tracking parameters).
     */
    private fun resolveShortLinksBlocking(text: String): String? {
        if (!config.resolveShortLinks || !ShortLinkResolver.containsShortShareLink(text)) return null
        shareResolveCache[text]?.let { return it }

        val now = SystemClock.elapsedRealtime()
        val failedUntil = shareResolveFailures[text]
        if (failedUntil != null) {
            if (now < failedUntil) return null
            shareResolveFailures.remove(text)
        }

        val remaining = (shareResolveDeadline.get() ?: (now + SHARE_RESOLVE_TIMEOUT_MS)) - now
        if (remaining <= 0) return null

        val future = shareResolveInFlight[text] ?: submitShareResolve(text) ?: return null
        return try {
            future.get(remaining, TimeUnit.MILLISECONDS)?.also {
                logI("Resolved short share link in shared text (system_server)")
            }
        } catch (_: Throwable) {
            markShareResolveFailed(text)
            logI("Short share link could not be resolved in time, sharing it cleaned only")
            null
        }
    }

    private fun submitShareResolve(text: String): Future<String?>? {
        val exceptions = config.exceptionDomains
        val task = FutureTask<String?> {
            try {
                val resolved = ShortLinkResolver.resolveText(text, exceptions)?.resolvedText
                if (resolved != null) {
                    shareResolveCache[text] = resolved
                    shareResolveFailures.remove(text)
                } else {
                    markShareResolveFailed(text)
                }
                resolved
            } finally {
                shareResolveInFlight.remove(text)
            }
        }
        // Registered before it starts, so it can't finish first and leave a stale entry behind.
        shareResolveInFlight[text] = task
        return try {
            shareResolveExecutor.execute(task)
            task
        } catch (t: Throwable) {
            shareResolveInFlight.remove(text)
            if (t is RejectedExecutionException) logI("Short link lookups busy, sharing link cleaned only")
            null
        }
    }

    private fun markShareResolveFailed(text: String) {
        if (!shareResolveCache.containsKey(text)) {
            shareResolveFailures[text] = SystemClock.elapsedRealtime() + SHARE_RESOLVE_FAILURE_TTL_MS
        }
    }

    private fun hookClipboardMethods(clazz: Class<*>) {
        try {
            val allMethods = (clazz.declaredMethods.asSequence() + clazz.methods.asSequence()).distinct()

            for (method in allMethods) {
                val isTargetMethodName = method.name == "setPrimaryClip" ||
                        method.name == "setPrimaryClipAsPackage" ||
                        method.name.startsWith("setPrimaryClip")

                if (isTargetMethodName && !Modifier.isAbstract(method.modifiers)) {
                    val hasClipDataParam = method.parameterTypes.any { ClipData::class.java.isAssignableFrom(it) }
                    if (hasClipDataParam && hookedMethods.add(method)) {
                        if (hookExecutable(method, clipHooker)) {
                            val paramSignature = method.parameterTypes.joinToString(", ") { it.simpleName }
                            logI("Hooked system method: ${method.declaringClass.name}.${method.name}($paramSignature)")
                        } else {
                            hookedMethods.remove(method)
                        }
                    }
                }
            }
        } catch (t: Throwable) {
            logE("Failed to inspect methods on class ${clazz.name}: ${t.message}")
        }
    }

    private val clipHooker = XposedInterface.Hooker { chain ->
        if (isProcessing.get() == true) {
            chain.proceed()
        } else {
            var replacement: Array<Any?>? = null
            try {
                isProcessing.set(true)
                replacement = handleSystemSetPrimaryClip(chain)
            } catch (t: Throwable) {
                logE("Error inside system setPrimaryClip hook: ${t.message}")
            } finally {
                isProcessing.remove()
            }
            if (replacement != null) chain.proceed(replacement) else chain.proceed()
        }
    }

    private fun handleSystemSetPrimaryClip(chain: XposedInterface.Chain): Array<Any?>? {
        val args = chain.args
        val clipIndex = args.indexOfFirst { it is ClipData }
        if (clipIndex == -1) return null

        val originalClip = args[clipIndex] as? ClipData ?: return null

        val callingPackage = (args.getOrNull(1) as? String)
            ?: (args.firstOrNull { it is String } as? String)
            ?: ""

        val description = originalClip.description
        val extras = description?.extras
        val clipLabel = description?.label?.toString()

        // Every write counts as a clipboard change, including restored/bypassed ones,
        // so a pending short-link resolve never overwrites something written after it.
        val seq = clipSequence.incrementAndGet()

        if (callingPackage == Constants.APP_PACKAGE ||
            clipLabel == Constants.LABEL_RESTORED_LINK ||
            extras?.getBoolean(Constants.EXTRA_BYPASS_CLEAN, false) == true) {
            logI("Restored clip detected. Preserving without cleaning or notifications.")
            try { extras?.remove(Constants.EXTRA_BYPASS_CLEAN) } catch (_: Throwable) { description?.extras = null }
            return null
        }

        val firstText = if (originalClip.itemCount > 0) originalClip.getItemAt(0)?.text?.toString() else null
        if (isRecentlyRestored(firstText)) {
            logI("Recently restored link detected via memory cache. Skipping.")
            return null
        }

        val thisObject = chain.thisObject

        if (!systemReceiversRegistered) {
            ensureSystemContext(thisObject)
            systemContext?.let { registerSystemReceivers(it) }
        }

        if (!config.shouldClean(callingPackage)) {
            logI("Per-app rule: skipping ${if (callingPackage.isNotEmpty()) callingPackage else "unknown"}")
            return null
        }

        val cleanResult = cleanClipData(originalClip)
        val effectiveText = cleanResult?.newClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString() ?: firstText
        val originalForRestore = cleanResult?.firstOriginalText ?: firstText

        if (config.resolveShortLinks && !effectiveText.isNullOrEmpty() && ShortLinkResolver.containsShortShareLink(effectiveText)) {
            ensureSystemContext(thisObject)
            systemContext?.let { registerSystemReceivers(it) }
            scheduleShortLinkResolve(
                seq = seq,
                thisObject = thisObject,
                originalText = originalForRestore ?: effectiveText,
                expectedClipText = effectiveText,
                callingPackage = callingPackage,
                notifiedAlready = cleanResult != null && showRestoreNotification
            )
        }

        if (cleanResult == null) return null

        val newArgs = arrayOfNulls<Any>(args.size)
        for (i in args.indices) newArgs[i] = args[i]
        newArgs[clipIndex] = cleanResult.newClip

        logI("Cleaned clipboard (system_server) for: ${if (callingPackage.isNotEmpty()) callingPackage else "unknown"}")

        ensureSystemContext(thisObject)
        systemContext?.let { registerSystemReceivers(it) }

        if (showRestoreNotification) {
            cleanResult.firstOriginalText?.let { originalText ->
                dispatchRestoreNotification(thisObject, originalText, callingPackage)
            }
        }

        return newArgs
    }

    private fun scheduleShortLinkResolve(
        seq: Long,
        thisObject: Any?,
        originalText: String,
        expectedClipText: String,
        callingPackage: String,
        notifiedAlready: Boolean
    ) {
        resolveHandler.post {
            try {
                if (clipSequence.get() != seq || !config.resolveShortLinks) return@post
                val report = ShortLinkResolver.resolveText(expectedClipText, config.exceptionDomains) ?: return@post
                if (clipSequence.get() != seq || !config.resolveShortLinks) return@post

                val token = Binder.clearCallingIdentity()
                try {
                    ensureSystemContext(thisObject)
                    val ctx = systemContext ?: getContextFromObject(thisObject) ?: return@post
                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return@post
                    // Don't read the clipboard back here: system_server isn't the focused app, so
                    // Android denies the read and the resolve would silently be dropped. Every
                    // write goes through the setPrimaryClip hook and bumps clipSequence instead.
                    if (clipSequence.get() != seq || !config.resolveShortLinks) return@post

                    val resolvedClip = ClipData.newPlainText("", report.resolvedText)
                    val bypassExtras = PersistableBundle().apply {
                        putBoolean(Constants.EXTRA_BYPASS_CLEAN, true)
                    }
                    resolvedClip.description.extras = bypassExtras
                    cm.setPrimaryClip(resolvedClip)
                    logI("Resolved short share link in clipboard (system_server)")
                } finally {
                    Binder.restoreCallingIdentity(token)
                }

                if (showRestoreNotification && !notifiedAlready) {
                    dispatchRestoreNotification(thisObject, originalText, callingPackage)
                }
            } catch (t: Throwable) {
                logE("Failed to resolve short link in clipboard: ${t.message}")
            }
        }
    }

    private fun dispatchRestoreNotification(thisObject: Any?, originalText: String, callingPackage: String) {
        val token = Binder.clearCallingIdentity()
        try {
            ensureSystemContext(thisObject)
            val ctx = systemContext ?: getContextFromObject(thisObject) ?: return

            try {
                val explicitIntent = Intent(Constants.ACTION_SHOW_NOTIFICATION).apply {
                    setClassName(Constants.APP_PACKAGE, "ir.ghostshare.NotificationReceiver")
                    addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                    addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
                    putExtra(Constants.EXTRA_ORIGINAL_LINK, originalText)
                    putExtra(Constants.EXTRA_CALLING_PACKAGE, callingPackage)
                }
                ctx.sendBroadcast(explicitIntent)
            } catch (t: Throwable) {
                logE("Failed to send restore notification: ${t.message}")
            }
        } catch (t: Throwable) {
            logE("Error dispatching restore notification: ${t.message}")
        } finally {
            Binder.restoreCallingIdentity(token)
        }
    }

    private fun getContextFromObject(obj: Any?): Context? {
        if (obj == null) return null
        if (obj is Context) return obj
        try {
            val field = obj.javaClass.declaredFields.firstOrNull { it.name == "mContext" }
            if (field != null) {
                field.isAccessible = true
                val ctx = field.get(obj) as? Context
                if (ctx != null) return ctx
            }
        } catch (_: Throwable) {}

        try {
            val atClass = Class.forName("android.app.ActivityThread")
            val at = atClass.getMethod("currentActivityThread").invoke(null)
            if (at != null) {
                return (atClass.getMethod("getApplication").invoke(at) as? Context)
                    ?: (atClass.getMethod("getSystemContext").invoke(at) as? Context)
            }
        } catch (_: Throwable) {}

        return null
    }

    private class CleanResult(
        val newClip: ClipData,
        val cleanedUrls: List<Pair<String, String>>,
        val firstOriginalText: String?
    )

    private fun cleanClipData(clip: ClipData): CleanResult? {
        val itemCount = clip.itemCount
        if (itemCount <= 0) return null

        var hasChanges = false
        val cleanedUrlsList = mutableListOf<Pair<String, String>>()
        val newItems = ArrayList<ClipData.Item>(itemCount)
        var firstOriginalText: String? = null

        for (i in 0 until itemCount) {
            val item = clip.getItemAt(i) ?: continue
            var itemModified = false

            val currentText = item.text?.toString()
            val cleanedText = if (!currentText.isNullOrEmpty()) {
                val report = UrlCleaner.cleanWithReport(currentText)
                if (report != null) {
                    itemModified = true
                    cleanedUrlsList.addAll(report.cleanedPairs)
                    if (firstOriginalText == null) {
                        firstOriginalText = currentText
                    }
                    report.cleanedText
                } else {
                    null
                }
            } else {
                null
            }

            val currentHtml = item.htmlText
            val cleanedHtml = if (!currentHtml.isNullOrEmpty()) {
                val report = UrlCleaner.cleanWithReport(currentHtml)
                if (report != null) {
                    itemModified = true
                    cleanedUrlsList.addAll(report.cleanedPairs)
                    if (firstOriginalText == null) {
                        firstOriginalText = currentHtml
                    }
                    report.cleanedText
                } else {
                    currentHtml
                }
            } else {
                null
            }

            val currentUri = item.uri
            val cleanedUri = if (currentUri != null &&
                (currentUri.scheme.equals("http", ignoreCase = true) || currentUri.scheme.equals("https", ignoreCase = true))) {
                val uriStr = currentUri.toString()
                val cleanedUriStr = UrlCleaner.cleanUrlString(uriStr)
                if (cleanedUriStr != null) {
                    itemModified = true
                    cleanedUrlsList.add(uriStr to cleanedUriStr)
                    if (firstOriginalText == null) {
                        firstOriginalText = uriStr
                    }
                    try { Uri.parse(cleanedUriStr) } catch (_: Throwable) { currentUri }
                } else {
                    currentUri
                }
            } else {
                currentUri
            }

            if (itemModified) {
                hasChanges = true
                val finalText = cleanedText ?: item.text
                newItems.add(ClipData.Item(finalText, cleanedHtml, item.intent, cleanedUri))
            } else {
                newItems.add(item)
            }
        }

        if (!hasChanges || newItems.isEmpty()) return null

        val description = clip.description ?: ClipDescription("", arrayOf(ClipDescription.MIMETYPE_TEXT_PLAIN))
        val newClip = ClipData(description, newItems[0])
        for (i in 1 until newItems.size) {
            newClip.addItem(newItems[i])
        }

        return CleanResult(newClip, cleanedUrlsList, firstOriginalText)
    }

    private fun registerSystemReceivers(ctx: Context) {
        if (systemReceiversRegistered) return
        synchronized(this) {
            if (systemReceiversRegistered) return
            try {
                systemContext = ctx

                val filter = IntentFilter().apply {
                    addAction(Constants.ACTION_UPDATE_SETTINGS)
                    addAction(Constants.ACTION_CHECK_STATUS)
                    addAction(Constants.ACTION_RESTORE_CLIPBOARD)
                }

                val receiver = object : BroadcastReceiver() {
                    override fun onReceive(context: Context?, intent: Intent?) {
                        try {
                            when (intent?.action) {
                                Constants.ACTION_UPDATE_SETTINGS -> {
                                    val enabled = intent.getBooleanExtra(
                                        Constants.EXTRA_SHOW_RESTORE_NOTIFICATION,
                                        true
                                    )
                                    showRestoreNotification = enabled
                                    logI("Settings updated live: showRestoreNotification = $enabled")
                                    GhostConfig.decode(intent.getStringExtra(Constants.EXTRA_CONFIG))?.let { applyConfig(it) }
                                }
                                Constants.ACTION_CHECK_STATUS -> {
                                    resultCode = Activity.RESULT_OK
                                    logI("Status check received in system_server -> RESULT_OK")
                                }
                                Constants.ACTION_RESTORE_CLIPBOARD -> {
                                    val original = intent.getStringExtra(Constants.EXTRA_ORIGINAL_LINK)
                                    if (!original.isNullOrEmpty()) {
                                        clipSequence.incrementAndGet()
                                        recordRestoredText(original)

                                        try {
                                            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            val clipData = ClipData.newPlainText(Constants.LABEL_RESTORED_LINK, original)
                                            val bypassExtras = PersistableBundle().apply {
                                                putBoolean(Constants.EXTRA_BYPASS_CLEAN, true)
                                            }
                                            clipData.description.extras = bypassExtras
                                            cm?.setPrimaryClip(clipData)
                                            logI("Successfully restored original link to clipboard from system_server")
                                        } catch (t: Throwable) {
                                            logE("Failed to restore clip in system_server: ${t.message}")
                                        }

                                        if (!intent.getBooleanExtra("from_app", false)) {
                                            try {
                                                val toastIntent = Intent(Constants.ACTION_RESTORE_CLIPBOARD).apply {
                                                    setClassName(Constants.APP_PACKAGE, "ir.ghostshare.NotificationReceiver")
                                                    putExtra(Constants.EXTRA_ORIGINAL_LINK, original)
                                                    putExtra("from_system", true)
                                                }
                                                ctx.sendBroadcast(toastIntent)
                                            } catch (_: Throwable) {}
                                        }
                                    }
                                }
                            }
                        } catch (t: Throwable) {
                            logE("Error handling system broadcast: ${t.message}")
                        }
                    }
                }

                val exportedFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Context.RECEIVER_EXPORTED else 0
                ctx.registerReceiver(receiver, filter, Constants.CONTROL_PERMISSION, configHandler, exportedFlag)

                val unlockReceiver = object : BroadcastReceiver() {
                    override fun onReceive(context: Context?, intent: Intent?) {
                        reloadFromApp(ctx)
                    }
                }
                val privateFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Context.RECEIVER_NOT_EXPORTED else 0
                ctx.registerReceiver(unlockReceiver, IntentFilter(Intent.ACTION_USER_UNLOCKED), null, configHandler, privateFlag)

                systemReceiversRegistered = true
                logI("System receivers successfully registered in system_server")

                configHandler.post {
                    try {
                        Settings.Global.putString(ctx.contentResolver, Constants.GLOBAL_SETTING_KEY, null)
                    } catch (_: Throwable) {}
                    reloadFromApp(ctx)
                }
            } catch (t: Throwable) {
                logI("Warning: could not register system receivers: ${t.message}")
            }
        }
    }

    private fun applyConfig(newConfig: GhostConfig) {
        if (!newConfig.resolveShortLinks) {
            clipSequence.incrementAndGet()
        }
        config = newConfig
        newConfig.applyToCleaner()
        logI("Config applied: perApp=${newConfig.perAppEnabled}(${newConfig.perAppPackages.size}) bypass=${newConfig.bypassEnabled}(${newConfig.bypassPackages.size}) redirect=${newConfig.redirectUnwrap} shortLinks=${newConfig.resolveShortLinks} shareClean=${newConfig.cleanSharedLinks} params=+${newConfig.addedParameters.size}/-${newConfig.removedParameters.size} exceptions=${newConfig.exceptionDomains.size}")
    }

    private fun reloadFromApp(ctx: Context) {
        try {
            showRestoreNotification = loadSettingsFromApp(ctx)
            applyConfig(loadConfigFromApp(ctx) ?: config)
        } catch (t: Throwable) {
            logE("Failed to reload config: ${t.message}")
        }
    }

    private fun loadConfigFromApp(ctx: Context): GhostConfig? {
        for (pkg in listOf(Constants.APP_PACKAGE)) {
            try {
                val appCtx = ctx.createPackageContext(pkg, Context.CONTEXT_IGNORE_SECURITY)
                val sp = appCtx.getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE)
                if (GhostConfig.hasStoredValues(sp)) return GhostConfig.fromPrefs(sp)
            } catch (_: Throwable) {}

            try {
                val paths = listOf(
                    "/data/user/0/$pkg/shared_prefs/${Constants.PREFS_NAME}.xml",
                    "/data/data/$pkg/shared_prefs/${Constants.PREFS_NAME}.xml"
                )
                for (path in paths) {
                    val file = File(path)
                    if (file.exists() && file.canRead()) {
                        val parsed = GhostConfig.fromPrefsXml(file.readText())
                        if (parsed != null) return parsed
                    }
                }
            } catch (_: Throwable) {}
        }
        return null
    }

    private fun loadSettingsFromApp(ctx: Context): Boolean {
        for (pkg in listOf(Constants.APP_PACKAGE)) {
            try {
                val appCtx = ctx.createPackageContext(pkg, Context.CONTEXT_IGNORE_SECURITY)
                val sp = appCtx.getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE)
                if (sp.contains(Constants.PREF_SHOW_RESTORE_NOTIFICATION)) {
                    return sp.getBoolean(Constants.PREF_SHOW_RESTORE_NOTIFICATION, true)
                }
            } catch (_: Throwable) {}

            try {
                val paths = listOf(
                    "/data/user/0/$pkg/shared_prefs/${Constants.PREFS_NAME}.xml",
                    "/data/data/$pkg/shared_prefs/${Constants.PREFS_NAME}.xml"
                )
                for (path in paths) {
                    val file = File(path)
                    if (file.exists() && file.canRead()) {
                        val text = file.readText()
                        if (text.contains("name=\"${Constants.PREF_SHOW_RESTORE_NOTIFICATION}\" value=\"false\"")) {
                            return false
                        }
                        if (text.contains("name=\"${Constants.PREF_SHOW_RESTORE_NOTIFICATION}\" value=\"true\"")) {
                            return true
                        }
                    }
                }
            } catch (_: Throwable) {}
        }

        return true
    }

    private fun ensureSystemContext(thisObject: Any?) {
        if (systemContext != null) return

        if (thisObject != null) {
            try {
                if (thisObject is Context) {
                    systemContext = thisObject
                    return
                }
                var target: Any = thisObject
                for (field in thisObject.javaClass.declaredFields) {
                    if (field.name.startsWith("this$")) {
                        field.isAccessible = true
                        val outer = field.get(thisObject)
                        if (outer != null) {
                            target = outer
                            break
                        }
                    }
                }
                val getContextMethod = target.javaClass.methods.firstOrNull {
                    it.name == "getContext" && it.parameterTypes.isEmpty()
                }
                val ctx = getContextMethod?.invoke(target) as? Context
                if (ctx != null) {
                    systemContext = ctx
                    return
                }
            } catch (_: Throwable) {}
        }

        try {
            val atClass = Class.forName("android.app.ActivityThread")
            val at = atClass.getMethod("currentActivityThread").invoke(null)
            if (at != null) {
                val ctx = atClass.getMethod("getSystemContext").invoke(at) as? Context
                if (ctx != null) {
                    systemContext = ctx
                    return
                }
            }
        } catch (_: Throwable) {}
    }
}
