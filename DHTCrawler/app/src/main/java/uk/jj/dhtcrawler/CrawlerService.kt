// SPDX-License-Identifier: GPL-3.0-only
// DHT Crawler – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.dhtcrawler

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/** User-chosen crawler settings, stored with the app's other settings on this device. */
object CrawlerSettings {
    val networkModes = linkedMapOf("wifi" to "Wi-Fi only", "any" to "Any allowed connection", "wifi_charging" to "Wi-Fi and charging")
    val speeds = linkedMapOf("slow" to "Gentle", "normal" to "Normal", "fast" to "Fast", "extra" to "Extra fast")
    val limits = listOf(50_000, 100_000, 250_000, 500_000, 1_000_000)
    val dataLimits = linkedMapOf(100 to "100 MB", 250 to "250 MB", 500 to "500 MB", 1024 to "1 GB", 2048 to "2 GB", 0 to "No limit")
    private fun p(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE)
    fun enabled(c: Context) = p(c).getBoolean("crawlEnabled", false)
    fun setEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("crawlEnabled", v).apply()
    fun network(c: Context) = p(c).getString("crawlNetwork", "wifi").takeIf { it in networkModes } ?: "wifi"
    fun speed(c: Context) = p(c).getString("crawlSpeed", "normal").takeIf { it in speeds } ?: "normal"
    fun requireVpn(c: Context) = p(c).getBoolean("crawlVpnOnly", false)
    fun pauseSaver(c: Context) = p(c).getBoolean("crawlPauseSaver", true)
    fun skipAdult(c: Context) = p(c).getBoolean("crawlSkipAdult", true)
    fun skipBlocked(c: Context) = p(c).getBoolean("crawlSkipBlocked", true)
    fun limit(c: Context) = p(c).getInt("crawlLimit", 250_000).takeIf { it in limits } ?: 250_000
    /** Daily limit for mobile (metered) data only. Wi-Fi is not limited. */
    fun dailyMb(c: Context) = p(c).getInt("crawlDailyMb", 250).takeIf { it in dataLimits } ?: 250
    fun allowMetered(c: Context) = p(c).getBoolean("metered", false)
    /** Slider stops for how many DHT nodes the crawler keeps and samples. */
    val nodeSteps = listOf(1_000, 2_000, 4_000, 6_000, 8_000, 10_000, 15_000, 20_000, 25_000, 30_000, 40_000, 50_000)
    fun nodes(c: Context) = p(c).getInt("crawlNodes", CrawlEngine.DEFAULT_NODES).let { v -> nodeSteps.minByOrNull { kotlin.math.abs(it - v) } ?: CrawlEngine.DEFAULT_NODES }
    fun engineSpeed(c: Context) = when (speed(c)) { "slow" -> CrawlEngine.SLOW; "fast" -> CrawlEngine.FAST; "extra" -> CrawlEngine.EXTRA_FAST; else -> CrawlEngine.NORMAL }
}

/** Live crawler status shared with the interface, plus per-day counters kept on this device. */
object CrawlerState {
    @Volatile var status = "Off"
    @Volatile var crawling = false
    @Volatile var stats: CrawlEngine.Stats? = null
    @Volatile var savedThisRun = 0L
    @Volatile var skippedThisRun = 0L
    private fun p(c: Context) = c.getSharedPreferences("crawler_stats", Context.MODE_PRIVATE)
    private fun today() = SimpleDateFormat("yyyyMMdd", Locale.UK).format(Date())
    @Synchronized fun rollDay(c: Context) { val prefs = p(c); if (prefs.getString("day", "") != today()) prefs.edit().putString("day", today()).putLong("bytes", 0).putLong("mobile", 0).putLong("saved", 0).apply() }
    fun bytesToday(c: Context): Long { rollDay(c); return p(c).getLong("bytes", 0) }
    fun mobileToday(c: Context): Long { rollDay(c); return p(c).getLong("mobile", 0) }
    fun savedToday(c: Context): Long { rollDay(c); return p(c).getLong("saved", 0) }
    fun savedTotal(c: Context) = p(c).getLong("total", 0)
    @Synchronized fun addBytes(c: Context, n: Long, mobile: Boolean) { if (n <= 0) return; rollDay(c); val prefs = p(c); prefs.edit().putLong("bytes", prefs.getLong("bytes", 0) + n).putLong("mobile", prefs.getLong("mobile", 0) + if (mobile) n else 0).apply() }
    @Synchronized fun addSaved(c: Context, n: Int) { if (n <= 0) return; rollDay(c); val prefs = p(c); prefs.edit().putLong("saved", prefs.getLong("saved", 0) + n).putLong("total", prefs.getLong("total", 0) + n).apply() }
    fun line(c: Context): String {
        if (!CrawlerSettings.enabled(c)) return "Off · switch on to discover public torrents automatically"
        val s = stats
        return if (crawling && s != null) "Crawling · %,d DHT nodes · %,d queued · %,d fetching".format(Locale.UK, s.nodes, s.queued, s.activeFetches) else status
    }
    fun numbers(c: Context) = "Found today %,d · this run %,d · data today %s".format(Locale.UK, savedToday(c), savedThisRun, size(bytesToday(c)))
    fun size(n: Long): String = when { n < 1024 * 1024 -> "%.0f KB".format(Locale.UK, n / 1024.0); n < 1024L * 1024 * 1024 -> "%.1f MB".format(Locale.UK, n / 1048576.0); else -> "%.2f GB".format(Locale.UK, n / 1073741824.0) }
}

/**
 * Runs the crawler as a visible foreground service. It waits, without using the network, whenever the
 * user's conditions (Wi-Fi, charger, VPN, Battery Saver, data limit) are not met, and resumes by itself.
 */
class CrawlerService : Service() {
    companion object {
        const val ACTION_STOP = "uk.jj.dhtcrawler.action.STOP_CRAWLER"
        private const val CHANNEL = "crawler"
        private const val NOTIFICATION = 7
        @Volatile var alive = false
        fun start(c: Context) { CrawlerSettings.setEnabled(c, true); c.startForegroundService(Intent(c, CrawlerService::class.java)) }
        @android.annotation.SuppressLint("ImplicitSamInstance") fun stop(c: Context) { CrawlerSettings.setEnabled(c, false); CrawlerState.status = "Off"; CrawlerState.crawling = false; c.stopService(Intent(c, CrawlerService::class.java)) }
        private val adult = Regex("\\b(xxx|porn\\w*|nsfw|hentai|milf|nude|naked|erotic\\w*|onlyfans|fetish|brazzers|camgirl\\w*|sex\\w*)\\b", RegexOption.IGNORE_CASE)
    }

    private val handler = Handler(Looper.getMainLooper())
    private val control = Executors.newSingleThreadExecutor()
    private val io = Executors.newSingleThreadExecutor()
    private lateinit var engine: CrawlEngine
    private lateinit var db: Catalogue
    private val buffer = ArrayList<Triple<Entry, Int, Int>>()
    private var wake: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var network: Network? = null
    private var engineNetwork: Network? = null
    private var countedBytes = 0L
    private var lastNotice = ""
    private var ticks = 0
    private var charging = false
    private var battery = 100
    @Volatile private var metered = false

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL || i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
            val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1); val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            if (level >= 0 && scale > 0) battery = level * 100 / scale
        }
    }
    private val netCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(n: Network) { network = n }
        override fun onLost(n: Network) { if (network == n) network = null }
    }

    private val sink = object : CrawlEngine.Sink {
        override fun known(hash: String) = db.known(hash) || synchronized(buffer) { buffer.any { it.first.hash == hash } }
        override fun found(entry: Entry, peers: Int, seeds: Int) {
            val text = entry.title + "\n" + entry.files.take(4000)
            if (CrawlerSettings.skipAdult(this@CrawlerService) && adult.containsMatchIn(text)) { CrawlerState.skippedThisRun++; return }
            if (CrawlerSettings.skipBlocked(this@CrawlerService)) {
                val blocked = getSharedPreferences("settings", MODE_PRIVATE).getString("blocked", "").orEmpty().lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.take(30).toList()
                if (blocked.any { text.contains(it, true) }) { CrawlerState.skippedThisRun++; return }
            }
            synchronized(buffer) { buffer += Triple(entry, peers, seeds) }
        }
    }

    private val tick = object : Runnable { override fun run() { try { evaluate() } catch (_: Exception) { }; handler.postDelayed(this, 2000) } }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        alive = true
        db = Catalogue.get(this)
        SearchIndexer.kick(this)
        engine = CrawlEngine(sink)
        CrawlerState.stats = engine.stats; CrawlerState.savedThisRun = 0; CrawlerState.skippedThisRun = 0
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, "Background crawler", NotificationManager.IMPORTANCE_LOW).apply { description = "Shown while DHT Crawler is discovering public torrents"; setShowBadge(false) })
        startInForeground("Starting…")
        registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val cm = getSystemService(ConnectivityManager::class.java)
        network = cm.activeNetwork
        cm.registerDefaultNetworkCallback(netCallback)
        handler.post(tick)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP || !CrawlerSettings.enabled(this)) {
            CrawlerSettings.setEnabled(this, false)
            CrawlerState.status = "Off"; CrawlerState.crawling = false
            stopSelf(); return START_NOT_STICKY
        }
        startInForeground(lastNotice.ifEmpty { "Starting…" })
        return START_STICKY
    }

    override fun onDestroy() {
        alive = false
        handler.removeCallbacksAndMessages(null)
        try { unregisterReceiver(batteryReceiver) } catch (_: Exception) { }
        try { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(netCallback) } catch (_: Exception) { }
        CrawlerState.crawling = false
        if (!CrawlerSettings.enabled(this)) CrawlerState.status = "Off"
        control.execute { engine.stop(); countBytes(); flush(); releaseLocks() }
        control.shutdown(); io.shutdown()
        super.onDestroy()
    }

    private fun startInForeground(text: String) {
        val n = notification(text)
        if (Build.VERSION.SDK_INT >= 34) startForeground(NOTIFICATION, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(NOTIFICATION, n)
    }

    private fun notification(text: String): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stop = PendingIntent.getService(this, 1, Intent(this, CrawlerService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.launcher_mono)
            .setContentTitle(if (CrawlerState.crawling) "Crawling the DHT" else "Background crawler")
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "Stop crawler", stop).build())
            .build()
    }

    /** Works out whether crawling is allowed right now and why not, in plain words. */
    private fun blocker(): String? {
        val cm = getSystemService(ConnectivityManager::class.java)
        val n = network ?: cm.activeNetwork ?: return "Waiting for an internet connection"
        val caps = cm.getNetworkCapabilities(n) ?: return "Waiting for an internet connection"
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return "Waiting for an internet connection"
        val unmetered = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        metered = !unmetered
        when (CrawlerSettings.network(this)) {
            "wifi" -> if (!unmetered) return "Waiting for Wi-Fi"
            "wifi_charging" -> { if (!unmetered) return "Waiting for Wi-Fi and the charger"; if (!charging) return "Waiting for the charger" }
            else -> if (!unmetered && !CrawlerSettings.allowMetered(this)) return "Waiting for Wi-Fi · mobile data is off in Settings"
        }
        if (CrawlerSettings.requireVpn(this) && !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return "Waiting for a VPN"
        if (!charging && CrawlerSettings.pauseSaver(this) && getSystemService(PowerManager::class.java).isPowerSaveMode) return "Paused while Battery Saver is on"
        if (!charging && battery < 15) return "Paused · battery below 15%"
        val mb = CrawlerSettings.dailyMb(this)
        if (metered && mb > 0 && CrawlerState.mobileToday(this) >= mb * 1_048_576L) return "Paused · today's ${CrawlerSettings.dataLimits[mb]} mobile data limit reached"
        return null
    }

    private fun evaluate() {
        if (!CrawlerSettings.enabled(this)) { stopSelf(); return }
        ticks++
        engine.speed = CrawlerSettings.engineSpeed(this)
        engine.maxNodes = CrawlerSettings.nodes(this)
        val reason = blocker()
        val current = network
        if (reason == null) {
            if (!engine.running || engineNetwork != current) {
                val restart = engine.running
                engineNetwork = current
                CrawlerState.crawling = true
                control.execute {
                    try { if (restart) engine.stop(); engine.start(); acquireLocks() }
                    catch (_: Exception) { CrawlerState.crawling = false; CrawlerState.status = "Waiting · the network is not ready" }
                }
            }
        } else {
            CrawlerState.status = reason
            if (engine.running || CrawlerState.crawling) { CrawlerState.crawling = false; control.execute { engine.stop(); releaseLocks() } }
        }
        if (CrawlerState.crawling && ticks % 300 == 0) control.execute { acquireLocks() }
        control.execute { countBytes() }
        if (ticks % 2 == 0) io.execute { flush() }
        val text = if (CrawlerState.crawling) "%,d found this run · %,d queued · %s today".format(Locale.UK, CrawlerState.savedThisRun, engine.stats.queued, CrawlerState.size(CrawlerState.bytesToday(this))) else reason ?: "Starting…"
        if (text != lastNotice && (ticks % 3 == 0 || !CrawlerState.crawling)) { lastNotice = text; try { getSystemService(NotificationManager::class.java).notify(NOTIFICATION, notification(text)) } catch (_: Exception) { } }
    }

    private fun countBytes() {
        val total = engine.stats.bytesIn.get() + engine.stats.bytesOut.get()
        if (total > countedBytes) { CrawlerState.addBytes(this, total - countedBytes, metered); countedBytes = total }
    }

    private fun flush() {
        val batch = synchronized(buffer) { if (buffer.isEmpty()) return; ArrayList(buffer).also { buffer.clear() } }
        try {
            val added = db.saveCrawled(batch)
            if (added > 0) { TranslationWorker.kick(this); try { SearchAlerts.check(this) } catch (_: Exception) { } }
            CrawlerState.savedThisRun += added
            CrawlerState.addSaved(this, added)
            db.pruneCrawled(CrawlerSettings.limit(this))
        } catch (_: Exception) { synchronized(buffer) { if (buffer.size < 2000) buffer.addAll(batch) } }
    }

    @Suppress("DEPRECATION")
    private fun acquireLocks() {
        if (wake == null) wake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "DHTCrawler:crawl").apply { setReferenceCounted(false) }
        wake?.acquire(60 * 60 * 1000L)
        try {
            if (wifiLock == null) wifiLock = (applicationContext.getSystemService(WIFI_SERVICE) as WifiManager).createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "DHTCrawler:crawl").apply { setReferenceCounted(false) }
            wifiLock?.acquire()
        } catch (_: Exception) { }
    }

    private fun releaseLocks() {
        try { if (wake?.isHeld == true) wake?.release() } catch (_: Exception) { }
        try { if (wifiLock?.isHeld == true) wifiLock?.release() } catch (_: Exception) { }
    }
}

/** Restarts the crawler after a reboot or an app update, only if the user left it switched on. */
class CrawlerBootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action != Intent.ACTION_BOOT_COMPLETED && i.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        if (!CrawlerSettings.enabled(c)) return
        try { c.startForegroundService(Intent(c, CrawlerService::class.java)) } catch (_: Exception) { }
    }
}
