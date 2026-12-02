package com.solvrikhq.media

import android.Manifest
import android.app.AlertDialog
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.MimeTypeMap
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class MainActivity : AppCompatActivity() {

    private lateinit var contentContainer: LinearLayout
    private lateinit var dlTabBtn: Button
    private lateinit var studioTabBtn: Button
    private lateinit var savedTabBtn: Button
    private lateinit var menuTabBtn: Button
    private lateinit var engineBadge: TextView
    private lateinit var primaryFilePicker: ActivityResultLauncher<String>
    private lateinit var secondaryAudioPicker: ActivityResultLauncher<String>

    private val executor = Executors.newCachedThreadPool()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val currentMediaVersionCode = 18
    private val currentVersionLabel = "v2.4.3"
    private val storeJsonUrl = "https://solvrikhq.github.io/store.json"
    private val storePwaUrl = "https://solvrikhq.github.io/app.html"
    private val websiteUrl = "https://solvrikhq.github.io/"
    private val mediaPwaUrl = "https://solvrikhq.github.io/media.html"
    private val studioWebUrl = "https://solvrikhq.github.io/studio.html"
    private val defaultVerifyUrl = "https://solvrikhq.github.io/verify.html"

    private var engineReady = false
    @Volatile private var isDlBusy = false
    @Volatile private var isStudioBusy = false
    @Volatile private var activeFFmpegProcess: Process? = null
    private val cancelDirectDl = AtomicBoolean(false)
    private val dlProcessId = "solvrik_dl_task"
    private val notifChannelId = "solvrik_media_channel"
    private val notifId = 2026

    // Rich Media Metadata State
    private var savedUrlInput = ""
    private var fetchedTitle = ""
    private var fetchedChannel = ""
    private var fetchedDuration = ""
    private var fetchedTypeBadge = "🎬 Video"
    private var dlStatusMessage = "Link paste karke 'Fetch Details & Size' dabayein"
    private var dlProgressPct = 0
    private var lastDownloadedFile: File? = null

    private var resolvedStreams = linkedMapOf<String, Triple<String, String, String>>()
    private var isDirectStreamMode = false

    private var liveDlProgress: ProgressBar? = null
    private var liveDlStatus: TextView? = null
    private var liveDlCancelBtn: Button? = null
    private var liveDlOpenBtn: Button? = null

    // Studio Workspace State
    private var activeToolId: String? = null
    private var activeToolTitle: String = ""
    private var activeToolDesc: String = ""
    private var activeToolMime: String = "*/*"
    private var selectedFileUri: Uri? = null
    private var selectedFileName: String = ""
    private var selectedSecondAudioUri: Uri? = null
    private var selectedSecondAudioName: String = ""
    private var chosenOption1: String = ""
    private var chosenOption2: String = ""

    // System Theme Colors
    private var cBg = 0; private var cSurface = 0; private var cCard = 0; private var cInput = 0
    private var cStroke = 0; private var cText = 0; private var cMuted = 0; private var cTabActiveBg = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        primaryFilePicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            if (uri != null) {
                selectedFileUri = uri
                selectedFileName = getFileNameFromUri(uri)
                if (activeToolId != null) renderToolWorkspace()
            }
        }

        secondaryAudioPicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            if (uri != null) {
                selectedSecondAudioUri = uri
                selectedSecondAudioName = getFileNameFromUri(uri)
                if (activeToolId != null) renderToolWorkspace()
            }
        }

        applySystemColors()
        setupNotificationChannel()
        requestNotificationPermissionIfNeeded()
        checkAppSelfUpdatePopup()
        handleIncomingKeyIntent(intent)

        executor.execute {
            try {
                YoutubeDL.getInstance().init(applicationContext)
                FFmpeg.getInstance().init(applicationContext)
                engineReady = true
                mainHandler.post { engineBadge.text = "$currentVersionLabel • Engine Ready" }
                val prefs = getSharedPreferences("solvrik_prefs", MODE_PRIVATE)
                val lastUpd = prefs.getLong("last_yt_upd", 0L)
                if (System.currentTimeMillis() - lastUpd > 86_400_000L) {
                    try {
                        YoutubeDL.getInstance().updateYoutubeDL(applicationContext, YoutubeDL.UpdateChannel.NIGHTLY)
                        prefs.edit().putLong("last_yt_upd", System.currentTimeMillis()).apply()
                    } catch (_: Exception) {
                    }
                }
            } catch (_: Throwable) {
                engineReady = false
                mainHandler.post { engineBadge.text = "Engine Init Failed" }
            }
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(cBg)
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(cSurface)
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }

        val logoBadge = TextView(this).apply {
            text = "S"
            setTextColor(Color.WHITE); textSize = 18f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#059669"), Color.parseColor("#2563EB"))
            ).apply { cornerRadius = dp(10).toFloat() }
            layoutParams = LinearLayout.LayoutParams(dp(38), dp(38))
        }

        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(12) }
        }
        titleCol.addView(TextView(this).apply {
            text = "Solvrik Media Studio ⚡"
            setTextColor(cText); textSize = 16.5f; typeface = Typeface.DEFAULT_BOLD
        })
        engineBadge = TextView(this).apply {
            text = "Initializing engine..."
            setTextColor(Color.parseColor("#10B981")); textSize = 11.5f
        }
        titleCol.addView(engineBadge)

        val bellBtn = Button(this).apply {
            text = "🔔"; textSize = 16f
            background = cardDrawable(cCard, cStroke)
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
            setOnClickListener { showNotificationsDialog() }
        }

        topBar.addView(logoBadge); topBar.addView(titleCol); topBar.addView(bellBtn)
        root.addView(topBar)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            setPadding(dp(14), dp(12), dp(14), dp(16))
        }
        contentContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        scroll.addView(contentContainer)
        root.addView(scroll)

        val bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(cSurface)
            setPadding(dp(6), dp(8), dp(6), dp(10))
        }
        dlTabBtn = makeBottomTab("📥 Save") { showDownloaderTab() }
        studioTabBtn = makeBottomTab("🎛️ Studio") {
            if (activeToolId != null) renderToolWorkspace() else showStudioTab()
        }
        savedTabBtn = makeBottomTab("📁 Files") { showSavedTab() }
        menuTabBtn = makeBottomTab("👤 Menu") { showMenuTab() }

        bottomBar.addView(dlTabBtn); bottomBar.addView(studioTabBtn)
        bottomBar.addView(savedTabBtn); bottomBar.addView(menuTabBtn)
        root.addView(bottomBar)

        setContentView(root)
        showDownloaderTab()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingKeyIntent(intent)
    }

    private fun handleIncomingKeyIntent(intent: Intent?) {
        val data: Uri = intent?.data ?: return
        if (data.scheme.equals("solvrikmedia", true) && data.host.equals("key", true)) {
            val token = (data.getQueryParameter("token") ?: "").trim()
            val prefs = getSharedPreferences("solvrik_prefs", MODE_PRIVATE)
            val expectedToken = prefs.getString("pending_app_key_token", "") ?: ""
            val usedTokens = prefs.getStringSet("used_app_key_tokens", mutableSetOf())?.toMutableSet() ?: mutableSetOf()

            if (token.isNotBlank() && !usedTokens.contains(token) && (expectedToken.isBlank() || token == expectedToken)) {
                val untilMs = System.currentTimeMillis() + 86_400_000L
                usedTokens.add(token)
                prefs.edit()
                    .putLong("app_key_until_ms", untilMs)
                    .remove("pending_app_key_token")
                    .putStringSet("used_app_key_tokens", usedTokens)
                    .apply()
                mainHandler.post {
                    toast("🔑 24-Hour Key Activated!")
                    AlertDialog.Builder(this)
                        .setTitle("🔑 24-Hour Key Activated")
                        .setMessage("Aapki 24-Hour Key activate ho gayi hai! Ab aap 24 ghante tak Solvrik Media use kar sakte hain.")
                        .setPositiveButton("OK", null)
                        .show()
                }
            } else if (token.isNotBlank()) {
                mainHandler.post {
                    toast("⚠️ Key link invalid ya pehle use ho chuka hai.")
                }
            }
        }
    }

    private fun isAppKeyModeEnabled(): Boolean {
        return getSharedPreferences("solvrik_prefs", MODE_PRIVATE).getBoolean("appKeyMode", false)
    }

    private fun hasActive24hKey(): Boolean {
        val untilMs = getSharedPreferences("solvrik_prefs", MODE_PRIVATE).getLong("app_key_until_ms", 0L)
        return untilMs > System.currentTimeMillis()
    }

    private fun getKeyRemainingText(): String {
        val untilMs = getSharedPreferences("solvrik_prefs", MODE_PRIVATE).getLong("app_key_until_ms", 0L)
        val remMs = untilMs - System.currentTimeMillis()
        if (remMs <= 0L) return "Expired / Not Active"
        val hours = remMs / 3_600_000L
        val mins = (remMs % 3_600_000L) / 60_000L
        return "Active (${hours}h ${mins}m left)"
    }

    private fun buildAppKeyVerifyUrl(): String {
        val prefs = getSharedPreferences("solvrik_prefs", MODE_PRIVATE)
        val token = UUID.randomUUID().toString().replace("-", "").take(12)
        prefs.edit().putString("pending_app_key_token", token).apply()
        val baseUrl = (prefs.getString("keyVerifyUrl", defaultVerifyUrl) ?: defaultVerifyUrl).trim().ifBlank { defaultVerifyUrl }
        val sep = if (baseUrl.contains("?")) "&" else "?"
        val encTok = URLEncoder.encode(token, "UTF-8")
        return "${baseUrl}${sep}app=media&token=${encTok}"
    }

    private fun require24hKeyIfEnabled(onAllowed: () -> Unit) {
        if (!isAppKeyModeEnabled() || hasActive24hKey()) {
            onAllowed()
            return
        }
        val keyUrl = buildAppKeyVerifyUrl()
        AlertDialog.Builder(this)
            .setTitle("🔑 24-Hour Key Required")
            .setMessage("Direct 24-Hour Key activate karne ke liye neeche Get 24-Hour Key dabayein.")
            .setPositiveButton("🔑 Get 24-Hour Key") { _, _ ->
                openUrl(keyUrl)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun checkAppSelfUpdatePopup() {
        executor.execute {
            try {
                val conn = URL("$storeJsonUrl?t=${System.currentTimeMillis()}").openConnection() as HttpURLConnection
                conn.connectTimeout = 6000; conn.readTimeout = 6000
                val json = JSONObject(conn.inputStream.bufferedReader().readText())
                val apps = json.optJSONArray("apps") ?: return@execute
                for (i in 0 until apps.length()) {
                    val app = apps.getJSONObject(i)
                    if (app.optString("packageName") == packageName || app.optString("id") == "media") {
                        val appKeyMode = app.optBoolean("appKeyMode", false)
                        val keyVerifyUrl = app.optString("keyVerifyUrl", defaultVerifyUrl)
                        getSharedPreferences("solvrik_prefs", MODE_PRIVATE).edit()
                            .putBoolean("appKeyMode", appKeyMode)
                            .putString("keyVerifyUrl", keyVerifyUrl)
                            .apply()

                        val remoteCode = app.optInt("versionCode", currentMediaVersionCode)
                        val remoteVer = app.optString("versionName", currentVersionLabel.removePrefix("v"))
                        val apkUrl = app.optString("apkUrl", "")
                        if (remoteCode > currentMediaVersionCode && apkUrl.isNotBlank()) {
                            mainHandler.post {
                                AlertDialog.Builder(this)
                                    .setTitle("🚀 Solvrik Media Update (v$remoteVer)")
                                    .setMessage("Solvrik Media ka naya update (v$remoteVer) aa gaya hai! Direct download karke install karein.")
                                    .setPositiveButton("⬇️ Update Now") { _, _ ->
                                        showDownloaderTab()
                                        startDirectStreamDownload("Solvrik-Media-v$remoteVer", apkUrl, "apk")
                                    }
                                    .setNegativeButton("Later", null)
                                    .show()
                            }
                        }
                        break
                    }
                }
            } catch (_: Throwable) {
            }
        }
    }

    private fun applySystemColors() {
        val isDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        if (isDark) {
            cBg = Color.parseColor("#050811"); cSurface = Color.parseColor("#090F1C"); cCard = Color.parseColor("#121C33")
            cInput = Color.parseColor("#090F1C"); cStroke = Color.parseColor("#1E293B"); cText = Color.parseColor("#F8FAFC")
            cMuted = Color.parseColor("#94A3B8"); cTabActiveBg = Color.parseColor("#0D2E25")
        } else {
            cBg = Color.parseColor("#F1F5F9"); cSurface = Color.parseColor("#FFFFFF"); cCard = Color.parseColor("#FFFFFF")
            cInput = Color.parseColor("#F8FAFC"); cStroke = Color.parseColor("#CBD5E1"); cText = Color.parseColor("#0F172A")
            cMuted = Color.parseColor("#475569"); cTabActiveBg = Color.parseColor("#D1FAE5")
        }
    }

    // ==================== TAB 1: CRASH-PROOF FAST DOWNLOADER ====================
    private fun showDownloaderTab() {
        highlightTab(dlTabBtn)
        contentContainer.removeAllViews()
        contentContainer.addView(sectionHeading("SOLVRIK FAST MEDIA SAVER"))

        val dlCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardDrawable(cCard, Color.parseColor("#10B981"))
            setPadding(dp(16), dp(16), dp(16), dp(16))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) }
        }

        dlCard.addView(TextView(this).apply {
            text = "YouTube, Shorts, Reels & Music Saver"
            setTextColor(cText); textSize = 15.5f; typeface = Typeface.DEFAULT_BOLD
        })
        dlCard.addView(TextView(this).apply {
            text = "Folder: Downloads/${getCustomFolderName()}"
            setTextColor(cMuted); textSize = 11.5f; setPadding(0, dp(4), 0, dp(10))
        })

        val urlInput = EditText(this).apply {
            hint = "Paste YouTube / Shorts / Reels link here..."
            setText(savedUrlInput); setHintTextColor(cMuted); setTextColor(cText); textSize = 13.5f
            background = cardDrawable(cInput, cStroke); setPadding(dp(12), dp(12), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) }
        }
        dlCard.addView(urlInput)

        val topBtns = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) }
        }
        val pasteBtn = Button(this).apply {
            text = "📋 Paste"; setTextColor(Color.parseColor("#2563EB")); textSize = 12f; typeface = Typeface.DEFAULT_BOLD
            background = cardDrawable(cInput, cStroke)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
            setOnClickListener {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val clip = cm.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
                if (clip.isNotBlank()) { urlInput.setText(clip); savedUrlInput = clip } else toast("Clipboard khali hai")
            }
        }
        val fetchBtn = Button(this).apply {
            text = "⚡ Fetch Details & Size"; setTextColor(Color.WHITE); textSize = 12.5f; typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply { setColor(Color.parseColor("#2563EB")); cornerRadius = dp(10).toFloat() }
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.5f).apply { marginStart = dp(6) }
        }
        topBtns.addView(pasteBtn); topBtns.addView(fetchBtn); dlCard.addView(topBtns)

        val resultBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (fetchedTitle.isNotBlank()) View.VISIBLE else View.GONE
            setPadding(0, dp(6), 0, dp(6))
        }
        dlCard.addView(resultBox)

        val progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100; progress = dlProgressPct
            visibility = if (isDlBusy) View.VISIBLE else View.GONE
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(8)).apply { bottomMargin = dp(8) }
        }
        val statusText = TextView(this).apply {
            text = dlStatusMessage; setTextColor(Color.parseColor("#10B981")); textSize = 12f; setPadding(0, dp(2), 0, dp(8))
        }
        val cancelBtn = Button(this).apply {
            text = "✖ Cancel Task"; setTextColor(Color.WHITE); textSize = 12f; typeface = Typeface.DEFAULT_BOLD
            visibility = if (isDlBusy) View.VISIBLE else View.GONE
            background = GradientDrawable().apply { setColor(Color.parseColor("#EF4444")); cornerRadius = dp(9).toFloat() }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) }
            setOnClickListener {
                cancelDirectDl.set(true)
                try { YoutubeDL.getInstance().destroyProcessById(dlProcessId) } catch (_: Throwable) {}
                isDlBusy = false; dlProgressPct = 0
                dlStatusMessage = "Task cancelled"; progressBar.visibility = View.GONE; visibility = View.GONE
                statusText.text = dlStatusMessage; clearNotification()
            }
        }
        val openDownloadedBtn = Button(this).apply {
            val f = lastDownloadedFile
            text = if (f != null) "▶️ Open ${f.name.take(26)}" else "▶️ Open File"
            setTextColor(Color.WHITE); textSize = 12.5f; typeface = Typeface.DEFAULT_BOLD
            visibility = if (f != null && f.exists()) View.VISIBLE else View.GONE
            background = GradientDrawable().apply { setColor(Color.parseColor("#10B981")); cornerRadius = dp(9).toFloat() }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4) }
            setOnClickListener { lastDownloadedFile?.let { openSavedFile(it) } }
        }

        liveDlProgress = progressBar; liveDlStatus = statusText; liveDlCancelBtn = cancelBtn; liveDlOpenBtn = openDownloadedBtn
        if (fetchedTitle.isNotBlank()) populateQualityButtons(resultBox, savedUrlInput)

        dlCard.addView(progressBar); dlCard.addView(statusText); dlCard.addView(cancelBtn); dlCard.addView(openDownloadedBtn)
        contentContainer.addView(dlCard)

        fetchBtn.setOnClickListener {
            val link = urlInput.text.toString().trim()
            if (link.isBlank() || !link.startsWith("http")) { toast("Pehle sahi link paste karein"); return@setOnClickListener }
            require24hKeyIfEnabled {
                savedUrlInput = link
                fetchVideoInfo(link, resultBox)
            }
        }
    }

    private fun extractYouTubeVideoId(url: String): String? {
        val m = Regex("""(?:youtube\.com/watch\?v=|youtu\.be/|youtube\.com/shorts/|youtube\.com/embed/)([A-Za-z0-9_-]{11})""").find(url)
        return m?.groupValues?.get(1)
    }

    private fun formatBytes(bytes: Long): String {
        if (bytes <= 0) return "Auto MB"
        val mb = bytes / (1024.0 * 1024.0)
        return String.format("~%.1f MB", mb)
    }

    private fun fetchViaParallelMirrors(videoId: String): Boolean {
        val nodes = listOf(
            "https://pipedapi.kavin.rocks",
            "https://pipedapi.tokhmi.xyz",
            "https://api.piped.yt",
            "https://pipedapi.adminforge.de"
        )
        val pool = Executors.newFixedThreadPool(nodes.size)
        try {
            val tasks = nodes.map { base ->
                Callable<JSONObject?> {
                    try {
                        val conn = URL("$base/streams/$videoId").openConnection() as HttpURLConnection
                        conn.connectTimeout = 4500
                        conn.readTimeout = 4500
                        conn.setRequestProperty("User-Agent", "Mozilla/5.0")
                        if (conn.responseCode == 200) JSONObject(conn.inputStream.bufferedReader().readText()) else null
                    } catch (_: Throwable) {
                        null
                    }
                }
            }
            val futures = pool.invokeAll(tasks, 5500, TimeUnit.MILLISECONDS)
            for (f in futures) {
                val json = try { if (!f.isCancelled) f.get() else null } catch (_: Throwable) { null }
                if (json != null && json.has("title")) {
                    val title = json.optString("title", "YouTube Media")
                    val uploader = json.optString("uploader", "YouTube")
                    val dur = json.optInt("duration", 0)
                    val category = json.optString("category", "")
                    val isMusic = category.equals("Music", true) || title.contains("song", true) || title.contains("audio", true) || title.contains("remix", true)

                    val map = linkedMapOf<String, Triple<String, String, String>>()
                    val videoStreams = json.optJSONArray("videoStreams") ?: JSONArray()
                    for (i in 0 until videoStreams.length()) {
                        val s = videoStreams.getJSONObject(i)
                        if (!s.optBoolean("videoOnly", true) && s.optString("mimeType").contains("mp4")) {
                            val quality = s.optString("quality", "HD")
                            val url = s.optString("url", "")
                            val sz = formatBytes(s.optLong("contentLength", 0L))
                            if (url.startsWith("http")) {
                                val label = "🎬 $quality MP4 • $sz"
                                if (!map.containsKey(label)) map[label] = Triple(url, "mp4", sz)
                            }
                        }
                    }

                    val audioStreams = json.optJSONArray("audioStreams") ?: JSONArray()
                    for (i in 0 until audioStreams.length()) {
                        val s = audioStreams.getJSONObject(i)
                        val br = s.optInt("bitrate", 128000) / 1000
                        val url = s.optString("url", "")
                        val sz = formatBytes(s.optLong("contentLength", 0L))
                        if (url.startsWith("http") && map.size < 6) {
                            val label = "🎵 Music / Audio ${br}kbps • $sz"
                            if (!map.containsKey(label)) map[label] = Triple(url, "m4a", sz)
                        }
                    }

                    if (map.isNotEmpty()) {
                        fetchedTitle = title
                        fetchedChannel = uploader
                        fetchedDuration = if (dur > 0) "${dur / 60}m ${dur % 60}s" else "Live/Ready"
                        fetchedTypeBadge = if (isMusic) "🎵 Music / Song" else "🎬 Video"
                        resolvedStreams = map
                        isDirectStreamMode = true
                        return true
                    }
                }
            }
        } catch (_: Throwable) {
        } finally {
            try { pool.shutdownNow() } catch (_: Throwable) {}
        }
        return false
    }

    private fun populateQualityButtons(resultBox: LinearLayout, url: String) {
        resultBox.removeAllViews()
        resultBox.visibility = View.VISIBLE

        val infoBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardDrawable(cInput, cStroke)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
        }
        infoBox.addView(TextView(this).apply {
            text = "$fetchedTypeBadge  •  ⏱️ $fetchedDuration"
            setTextColor(Color.parseColor("#10B981")); textSize = 11.5f; typeface = Typeface.DEFAULT_BOLD
        })
        infoBox.addView(TextView(this).apply {
            text = fetchedTitle
            setTextColor(cText); textSize = 13.5f; typeface = Typeface.DEFAULT_BOLD; setPadding(0, dp(3), 0, dp(2))
        })
        if (fetchedChannel.isNotBlank()) {
            infoBox.addView(TextView(this).apply {
                text = "📺 Channel: $fetchedChannel"
                setTextColor(cMuted); textSize = 11.5f
            })
        }
        resultBox.addView(infoBox)

        for ((label, triple) in resolvedStreams) {
            val isAudio = triple.second == "m4a" || triple.second == "opus"
            resultBox.addView(Button(this).apply {
                text = label; setTextColor(Color.WHITE); textSize = 12f; typeface = Typeface.DEFAULT_BOLD
                background = GradientDrawable().apply {
                    setColor(if (isAudio) Color.parseColor("#10B981") else Color.parseColor("#2563EB"))
                    cornerRadius = dp(9).toFloat()
                }
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) }
                setOnClickListener {
                    require24hKeyIfEnabled {
                        if (isDirectStreamMode) {
                            startDirectStreamDownload(fetchedTitle, triple.first, triple.second)
                        } else {
                            startYtDlpDownload(url, triple.first, isAudio)
                        }
                    }
                }
            })
        }
    }

    private fun buildYtDlpRequest(url: String, clientProfile: String = "android,tv,web"): YoutubeDLRequest {
        val req = YoutubeDLRequest(url)
        req.addOption("--no-playlist")
        req.addOption("--no-check-certificates")
        req.addOption("--no-warnings")
        if (url.contains("youtu", true)) {
            req.addOption("--extractor-args", "youtube:player_client=$clientProfile")
        }
        return req
    }

    private fun fetchVideoInfo(url: String, resultBox: LinearLayout) {
        if (isDlBusy) {
            cancelDirectDl.set(true)
            try { YoutubeDL.getInstance().destroyProcessById(dlProcessId) } catch (_: Throwable) {}
        }
        isDlBusy = true
        cancelDirectDl.set(false)
        fetchedTitle = ""
        resolvedStreams.clear()
        isDirectStreamMode = false
        lastDownloadedFile = null
        resultBox.removeAllViews(); resultBox.visibility = View.GONE; liveDlOpenBtn?.visibility = View.GONE
        liveDlCancelBtn?.visibility = View.VISIBLE
        dlStatusMessage = "⚡ Fetching title, duration & file sizes..."
        liveDlStatus?.setTextColor(Color.parseColor("#2563EB")); liveDlStatus?.text = dlStatusMessage

        executor.execute {
            try {
                val vidId = extractYouTubeVideoId(url)
                var ok = (vidId != null && fetchViaParallelMirrors(vidId))

                if (!ok) {
                    if (!engineReady) {
                        YoutubeDL.getInstance().init(applicationContext)
                        FFmpeg.getInstance().init(applicationContext)
                        engineReady = true
                    }
                    val infoReq = buildYtDlpRequest(url, "android,tv,web").apply {
                        addOption("--ignore-no-formats-error")
                        addOption("-f", "b/bv*+ba/best")
                    }
                    val info = YoutubeDL.getInstance().getInfo(infoReq)
                    fetchedTitle = info.title ?: "Media File"
                    fetchedChannel = info.uploader ?: "Direct Link"
                    val durSec = info.duration
                    fetchedDuration = if (durSec > 0) "${durSec / 60}m ${durSec % 60}s" else "Ready"
                    fetchedTypeBadge = if (fetchedTitle.contains("song", true) || fetchedTitle.contains("audio", true)) "🎵 Music / Audio" else "🎬 Video"

                    val estMin = (durSec.coerceAtLeast(30)) / 60.0
                    val map = linkedMapOf<String, Triple<String, String, String>>()
                    map["🎬 1080p Full HD (MP4) • ~${String.format("%.1f", estMin * 12)} MB"] = Triple("bv*[height<=1080]+ba/b[height<=1080]/b", "mp4", "")
                    map["🎬 720p HD (MP4) • ~${String.format("%.1f", estMin * 6.5)} MB"] = Triple("b[height<=720]/bv*[height<=720]+ba/b", "mp4", "")
                    map["🎬 480p SD (MP4) • ~${String.format("%.1f", estMin * 3.5)} MB"] = Triple("b[height<=480]/b", "mp4", "")
                    map["🎬 360p Fast (MP4) • ~${String.format("%.1f", estMin * 2.0)} MB"] = Triple("b[height<=360]/b", "mp4", "")
                    map["🎵 Music / Audio (M4A) • ~${String.format("%.1f", estMin * 1.1)} MB"] = Triple("m4a", "m4a", "")
                    map["🎧 Music / Audio (OPUS) • ~${String.format("%.1f", estMin * 0.9)} MB"] = Triple("opus", "opus", "")
                    resolvedStreams = map
                    isDirectStreamMode = false
                    ok = true
                }

                if (!ok) throw Exception("Unable to fetch link details")

                mainHandler.post {
                    isDlBusy = false
                    liveDlCancelBtn?.visibility = View.GONE
                    dlStatusMessage = "✅ Ready! Neeche se quality & size choose karein:"
                    liveDlStatus?.setTextColor(Color.parseColor("#10B981")); liveDlStatus?.text = dlStatusMessage
                    populateQualityButtons(resultBox, url)
                }
            } catch (t: Throwable) {
                mainHandler.post {
                    isDlBusy = false
                    liveDlCancelBtn?.visibility = View.GONE
                    dlStatusMessage = "❌ ${t.message?.take(130) ?: "Fetch failed"}"
                    liveDlStatus?.setTextColor(Color.parseColor("#EF4444")); liveDlStatus?.text = dlStatusMessage
                }
            }
        }
    }

    private fun startDirectStreamDownload(title: String, streamUrl: String, ext: String) {
        if (isDlBusy) {
            toast("Ek download pehle se chal raha hai — Cancel dabayein")
            return
        }
        isDlBusy = true
        cancelDirectDl.set(false)
        dlProgressPct = 0
        lastDownloadedFile = null
        dlStatusMessage = "Connecting stream..."

        liveDlOpenBtn?.visibility = View.GONE
        liveDlProgress?.visibility = View.VISIBLE
        liveDlProgress?.progress = 0
        liveDlCancelBtn?.visibility = View.VISIBLE
        liveDlStatus?.setTextColor(Color.parseColor("#2563EB"))
        liveDlStatus?.text = dlStatusMessage
        showProgressNotification("Solvrik Media", "Downloading...", 0)

        executor.execute {
            var inputStream: java.io.InputStream? = null
            var outputStream: FileOutputStream? = null
            var stageFile: File? = null
            try {
                val safeName = title.replace(Regex("[^a-zA-Z0-9 _-]"), "").trim().take(45).ifBlank { "Solvrik_Media_${System.currentTimeMillis() / 1000}" } + ".$ext"
                stageFile = File(cacheDir, safeName)
                if (stageFile.exists()) stageFile.delete()

                val conn = URL(streamUrl).openConnection() as HttpURLConnection
                conn.instanceFollowRedirects = true
                conn.connectTimeout = 15000
                conn.readTimeout = 25000
                conn.setRequestProperty("User-Agent", "Mozilla/5.0")
                conn.connect()

                val total = conn.contentLengthLong
                inputStream = conn.inputStream
                outputStream = FileOutputStream(stageFile)
                val buf = ByteArray(16384)
                var read: Int
                var dl = 0L
                var lastUiUpdate = 0L

                while (inputStream.read(buf).also { read = it } != -1) {
                    if (cancelDirectDl.get()) {
                        throw Exception("Cancelled by user")
                    }
                    outputStream.write(buf, 0, read)
                    dl += read
                    val now = System.currentTimeMillis()
                    if (now - lastUiUpdate > 300) {
                        lastUiUpdate = now
                        val mbDone = String.format("%.1f", dl / (1024.0 * 1024.0))
                        if (total > 0) {
                            val p = ((dl * 100) / total).toInt().coerceIn(0, 100)
                            val mbTotal = String.format("%.1f", total / (1024.0 * 1024.0))
                            dlProgressPct = p
                            dlStatusMessage = "Downloading... $p% ($mbDone / $mbTotal MB)"
                            showProgressNotification("Downloading Media", "$p% ($mbDone / $mbTotal MB)", p)
                            mainHandler.post { liveDlProgress?.progress = p; liveDlStatus?.text = dlStatusMessage }
                        } else {
                            dlStatusMessage = "Downloading... $mbDone MB"
                            showProgressNotification("Downloading Media", "$mbDone MB", 0)
                            mainHandler.post { liveDlStatus?.text = dlStatusMessage }
                        }
                    }
                }
                outputStream.flush()
                outputStream.close(); outputStream = null
                inputStream.close(); inputStream = null

                if (ext == "apk") {
                    mainHandler.post {
                        isDlBusy = false; dlProgressPct = 100; liveDlCancelBtn?.visibility = View.GONE
                        dlStatusMessage = "✅ Opening Installer..."
                        liveDlStatus?.setTextColor(Color.parseColor("#10B981")); liveDlStatus?.text = dlStatusMessage
                        clearNotification()
                        openSavedFile(stageFile)
                    }
                    return@execute
                }

                val savedFile = exportToDownloads(stageFile, safeName)
                stageFile.delete()
                lastDownloadedFile = savedFile

                mainHandler.post {
                    isDlBusy = false; dlProgressPct = 100
                    dlStatusMessage = "✅ Saved in Downloads/${getCustomFolderName()}!"
                    liveDlProgress?.progress = 100; liveDlCancelBtn?.visibility = View.GONE
                    liveDlStatus?.setTextColor(Color.parseColor("#10B981")); liveDlStatus?.text = dlStatusMessage
                    showDoneNotification("Download Complete", savedFile.name)
                    liveDlOpenBtn?.visibility = View.VISIBLE
                    liveDlOpenBtn?.text = "▶️ Open ${savedFile.name.take(26)}"
                    liveDlOpenBtn?.setOnClickListener { openSavedFile(savedFile) }
                }
            } catch (t: Throwable) {
                try { outputStream?.close() } catch (_: Throwable) {}
                try { inputStream?.close() } catch (_: Throwable) {}
                try { stageFile?.delete() } catch (_: Throwable) {}
                mainHandler.post {
                    isDlBusy = false
                    dlStatusMessage = "❌ ${t.message?.take(120) ?: "Failed"}"
                    liveDlProgress?.visibility = View.GONE; liveDlCancelBtn?.visibility = View.GONE
                    liveDlStatus?.setTextColor(Color.parseColor("#EF4444")); liveDlStatus?.text = dlStatusMessage
                    clearNotification()
                }
            }
        }
    }

    private fun runSingleYtDlpAttempt(stageDir: File, url: String, formatCode: String, isAudio: Boolean, clientProfile: String): File {
        stageDir.listFiles()?.forEach { it.delete() }
        val request = buildYtDlpRequest(url, clientProfile)
        request.addOption("-o", "${stageDir.absolutePath}/%(title).50s.%(ext)s")
        if (isAudio) {
            request.addOption("-f", "ba/b")
            request.addOption("-x")
            request.addOption("--audio-format", formatCode)
        } else {
            request.addOption("-f", "$formatCode/b/best")
            request.addOption("--merge-output-format", "mp4")
        }
        YoutubeDL.getInstance().execute(request, dlProcessId) { progress, eta, _ ->
            val p = progress.toInt().coerceIn(0, 100)
            dlProgressPct = p; dlStatusMessage = "Downloading... $p% (ETA: ${eta}s)"
            showProgressNotification("Downloading Media", "$p% (ETA: ${eta}s)", p)
            mainHandler.post { liveDlProgress?.progress = p; liveDlStatus?.text = dlStatusMessage }
        }
        return stageDir.listFiles()?.maxByOrNull { it.lastModified() }
            ?: throw Exception("Output file not created")
    }

    private fun startYtDlpDownload(url: String, formatCode: String, isAudio: Boolean) {
        if (isDlBusy) {
            try { YoutubeDL.getInstance().destroyProcessById(dlProcessId) } catch (_: Throwable) {}
        }
        isDlBusy = true; dlProgressPct = 0; lastDownloadedFile = null
        dlStatusMessage = "Starting download..."

        liveDlOpenBtn?.visibility = View.GONE; liveDlProgress?.visibility = View.VISIBLE; liveDlProgress?.progress = 0
        liveDlCancelBtn?.visibility = View.VISIBLE; liveDlStatus?.setTextColor(Color.parseColor("#2563EB")); liveDlStatus?.text = dlStatusMessage
        showProgressNotification("Solvrik Media", "Starting download...", 0)

        executor.execute {
            try {
                val stageDir = File(cacheDir, "dl_stage").apply { if (!exists()) mkdirs() }
                val stagedFile = try {
                    runSingleYtDlpAttempt(stageDir, url, formatCode, isAudio, "android,tv,web")
                } catch (_: Throwable) {
                    runSingleYtDlpAttempt(stageDir, url, formatCode, isAudio, "web")
                }

                val savedFile = exportToDownloads(stagedFile, stagedFile.name)
                stagedFile.delete()
                lastDownloadedFile = savedFile

                mainHandler.post {
                    isDlBusy = false; dlProgressPct = 100
                    dlStatusMessage = "✅ Saved in Downloads/${getCustomFolderName()}!"
                    liveDlProgress?.progress = 100; liveDlCancelBtn?.visibility = View.GONE
                    liveDlStatus?.setTextColor(Color.parseColor("#10B981")); liveDlStatus?.text = dlStatusMessage
                    showDoneNotification("Download Complete", savedFile.name)
                    liveDlOpenBtn?.visibility = View.VISIBLE
                    liveDlOpenBtn?.text = "▶️ Open ${savedFile.name.take(26)}"
                    liveDlOpenBtn?.setOnClickListener { openSavedFile(savedFile) }
                }
            } catch (t: Throwable) {
                mainHandler.post {
                    isDlBusy = false
                    dlStatusMessage = "❌ Error: ${t.message?.take(120) ?: "Failed"}"
                    liveDlProgress?.visibility = View.GONE; liveDlCancelBtn?.visibility = View.GONE
                    liveDlStatus?.setTextColor(Color.parseColor("#EF4444")); liveDlStatus?.text = dlStatusMessage
                    clearNotification()
                }
            }
        }
    }

    // ==================== TAB 2: STUDIO WITH 1-TAP CHOICE CHIPS ====================
    private fun showStudioTab() {
        activeToolId = null
        highlightTab(studioTabBtn)
        contentContainer.removeAllViews()

        contentContainer.addView(sectionHeading("🎬 VIDEO STUDIO (10 ON-DEVICE TOOLS)"))
        val videoTools = listOf(
            ToolItem("v2mp3", "🎵", "Video → Audio", "Extract HD Opus/OGG", "video/*"),
            ToolItem("trim", "✂️", "Trim / Cutter", "15s / 30s / 60s / Custom", "video/*"),
            ToolItem("compress", "📦", "Compress Video", "720p / 480p / 360p / 240p", "video/*"),
            ToolItem("mute", "🔇", "Mute Video", "Remove audio", "video/*"),
            ToolItem("v2gif", "🎞️", "Video → GIF", "10s smooth GIF", "video/*"),
            ToolItem("convert", "🔄", "Format Convert", "MP4 / MKV / Rotate", "video/*"),
            ToolItem("ratio", "📐", "Crop Ratio", "9:16, 16:9, 1:1, 4:5, 4:3", "video/*"),
            ToolItem("vspeed", "⚡", "Video Speed", "0.5x to 2.0x speed", "video/*"),
            ToolItem("addsong", "🎶", "Add Song", "Mix or Replace audio", "video/*"),
            ToolItem("thumb", "🖼️", "Extract Frame", "Save HD JPG photo", "video/*")
        )
        addTwoColumnToolGrid(videoTools)

        contentContainer.addView(sectionHeading("🎧 AUDIO STUDIO (6 ON-DEVICE TOOLS)"))
        val audioTools = listOf(
            ToolItem("a2voice", "🎙️", "Audio → Voice", "OGG voice note", "audio/*"),
            ToolItem("voice2mp3", "🎵", "Voice → Audio", "Convert to HD OGG", "audio/*"),
            ToolItem("lofi", "🎧", "Slowed+Reverb", "Lo-Fi / Deep / Chill", "audio/*"),
            ToolItem("aspeed", "⚡", "Audio Speed", "0.5x to 2.0x speed", "audio/*"),
            ToolItem("boost", "🔊", "Volume Boost", "+150% to +400% boost", "audio/*"),
            ToolItem("mp3tag", "🏷️", "Audio Tag Edit", "Title & Artist", "audio/*")
        )
        addTwoColumnToolGrid(audioTools)
    }

    data class ToolItem(val id: String, val icon: String, val title: String, val sub: String, val mime: String)

    private fun addTwoColumnToolGrid(items: List<ToolItem>) {
        var i = 0
        while (i < items.size) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
            }
            row.addView(makeGridCard(items[i], marginEnd = dp(4)))
            if (i + 1 < items.size) {
                row.addView(makeGridCard(items[i + 1], marginStart = dp(4)))
            } else {
                row.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f).apply { marginStart = dp(4) } })
            }
            contentContainer.addView(row)
            i += 2
        }
    }

    private fun makeGridCard(item: ToolItem, marginStart: Int = 0, marginEnd: Int = 0): View {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardDrawable(cCard, cStroke)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                this.marginStart = marginStart; this.marginEnd = marginEnd
            }
            addView(TextView(this@MainActivity).apply { text = item.icon; textSize = 22f })
            addView(TextView(this@MainActivity).apply {
                text = item.title; setTextColor(cText); textSize = 13.5f; typeface = Typeface.DEFAULT_BOLD; setPadding(0, dp(4), 0, dp(2))
            })
            addView(TextView(this@MainActivity).apply { text = item.sub; setTextColor(cMuted); textSize = 11f })
            setOnClickListener {
                require24hKeyIfEnabled {
                    openToolWorkspace(item.id, "${item.icon} ${item.title}", item.sub, item.mime)
                }
            }
        }
    }

    private fun openToolWorkspace(id: String, title: String, desc: String, mime: String) {
        activeToolId = id; activeToolTitle = title; activeToolDesc = desc; activeToolMime = mime
        selectedFileUri = null; selectedFileName = ""; selectedSecondAudioUri = null; selectedSecondAudioName = ""
        chosenOption1 = when (id) {
            "trim" -> "0-15"
            "compress" -> "720"
            "ratio" -> "9:16"
            "convert" -> "mp4"
            "vspeed" -> "1.5"
            "aspeed" -> "1.5"
            "boost" -> "2.0"
            "lofi" -> "0.85"
            "addsong" -> "replace"
            else -> ""
        }
        chosenOption2 = ""
        renderToolWorkspace()
    }

    private fun addChoiceChipsRow(parent: LinearLayout, label: String, choices: List<Pair<String, String>>) {
        parent.addView(TextView(this).apply {
            text = label; setTextColor(cMuted); textSize = 12f; typeface = Typeface.DEFAULT_BOLD; setPadding(0, dp(4), 0, dp(6))
        })
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) }
        }
        for ((idx, pair) in choices.withIndex()) {
            val (btnText, value) = pair
            val isSelected = (chosenOption1 == value)
            row.addView(Button(this).apply {
                text = btnText
                setTextColor(if (isSelected) Color.WHITE else cText)
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
                background = GradientDrawable().apply {
                    setColor(if (isSelected) Color.parseColor("#2563EB") else cInput)
                    setStroke(dp(1), if (isSelected) Color.parseColor("#3B82F6") else cStroke)
                    cornerRadius = dp(9).toFloat()
                }
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx > 0) marginStart = dp(4)
                }
                setOnClickListener {
                    chosenOption1 = value
                    renderToolWorkspace()
                }
            })
        }
        parent.addView(row)
    }

    private fun renderToolWorkspace() {
        highlightTab(studioTabBtn)
        contentContainer.removeAllViews()

        val backBtn = Button(this).apply {
            text = "← Back to All Studio Tools"
            setTextColor(Color.parseColor("#2563EB")); textSize = 12.5f; typeface = Typeface.DEFAULT_BOLD
            background = cardDrawable(cCard, cStroke)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) }
            setOnClickListener {
                activeFFmpegProcess?.destroyForcibly()
                isStudioBusy = false
                showStudioTab()
            }
        }
        contentContainer.addView(backBtn)

        val wsCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardDrawable(cCard, Color.parseColor("#10B981"))
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }

        wsCard.addView(TextView(this).apply { text = activeToolTitle; setTextColor(cText); textSize = 17f; typeface = Typeface.DEFAULT_BOLD })
        wsCard.addView(TextView(this).apply { text = activeToolDesc; setTextColor(cMuted); textSize = 12.5f; setPadding(0, dp(4), 0, dp(14)) })

        val pickBtn = Button(this).apply {
            text = if (selectedFileName.isBlank()) "📂 Step 1: Choose File From Phone" else "✅ Selected: $selectedFileName"
            setTextColor(Color.WHITE); textSize = 13f; typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                setColor(if (selectedFileName.isBlank()) Color.parseColor("#2563EB") else Color.parseColor("#0D9488"))
                cornerRadius = dp(10).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) }
            setOnClickListener { primaryFilePicker.launch(activeToolMime) }
        }
        wsCard.addView(pickBtn)

        var optInput1: EditText? = null
        var optInput2: EditText? = null

        when (activeToolId) {
            "trim" -> {
                addChoiceChipsRow(wsCard, "Step 2: Choose Clip Duration", listOf("0s–15s" to "0-15", "0s–30s" to "0-30", "0s–60s" to "0-60"))
                optInput1 = EditText(this).apply {
                    hint = "Custom seconds (e.g. 25)"
                    setTextColor(cText); setHintTextColor(cMuted); background = cardDrawable(cInput, cStroke); setPadding(dp(12), dp(10), dp(12), dp(10))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) }
                }
                wsCard.addView(optInput1)
            }
            "compress" -> addChoiceChipsRow(wsCard, "Step 2: Choose Quality", listOf("720p" to "720", "480p" to "480", "360p" to "360", "240p" to "240"))
            "ratio" -> addChoiceChipsRow(wsCard, "Step 2: Choose Aspect Ratio", listOf("9:16" to "9:16", "16:9" to "16:9", "1:1" to "1:1", "4:5" to "4:5", "4:3" to "4:3"))
            "convert" -> addChoiceChipsRow(wsCard, "Step 2: Format / Rotate", listOf("MP4" to "mp4", "MKV" to "mkv", "Rot 90°" to "rot90", "Rot 180°" to "rot180"))
            "vspeed" -> addChoiceChipsRow(wsCard, "Step 2: Choose Speed", listOf("0.5x" to "0.5", "0.75x" to "0.75", "1.25x" to "1.25", "1.5x" to "1.5", "2.0x" to "2.0"))
            "aspeed" -> addChoiceChipsRow(wsCard, "Step 2: Choose Speed", listOf("0.5x" to "0.5", "0.8x" to "0.8", "1.25x" to "1.25", "1.5x" to "1.5", "2.0x" to "2.0"))
            "boost" -> addChoiceChipsRow(wsCard, "Step 2: Volume Boost", listOf("+150%" to "1.5", "+200%" to "2.0", "+300%" to "3.0", "+400%" to "4.0"))
            "lofi" -> addChoiceChipsRow(wsCard, "Step 2: Lo-Fi Tempo", listOf("Lo-Fi 0.85x" to "0.85", "Deep 0.75x" to "0.75", "Chill 0.90x" to "0.90"))
            "mp3tag" -> {
                optInput1 = EditText(this).apply {
                    hint = "Song Title"; setText("Solvrik Track")
                    setTextColor(cText); setHintTextColor(cMuted); background = cardDrawable(cInput, cStroke); setPadding(dp(12), dp(10), dp(12), dp(10))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
                }
                optInput2 = EditText(this).apply {
                    hint = "Artist Name"; setText("Solvrik Media")
                    setTextColor(cText); setHintTextColor(cMuted); background = cardDrawable(cInput, cStroke); setPadding(dp(12), dp(10), dp(12), dp(10))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) }
                }
                wsCard.addView(optInput1); wsCard.addView(optInput2)
            }
            "addsong" -> {
                addChoiceChipsRow(wsCard, "Step 2: Audio Mode", listOf("Replace" to "replace", "Mix" to "mix"))
                val pickAudioBtn = Button(this).apply {
                    text = if (selectedSecondAudioName.isBlank()) "🎵 Step 3: Choose Song / Audio" else "✅ Song: $selectedSecondAudioName"
                    setTextColor(Color.WHITE); textSize = 12.5f; typeface = Typeface.DEFAULT_BOLD
                    background = GradientDrawable().apply {
                        setColor(if (selectedSecondAudioName.isBlank()) Color.parseColor("#3B82F6") else Color.parseColor("#0D9488"))
                        cornerRadius = dp(10).toFloat()
                    }
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) }
                    setOnClickListener { secondaryAudioPicker.launch("audio/*") }
                }
                wsCard.addView(pickAudioBtn)
            }
        }

        val statusTxt = TextView(this).apply {
            text = "Ready to process"; setTextColor(Color.parseColor("#10B981")); textSize = 12.5f; setPadding(0, dp(4), 0, dp(10))
        }
        val cancelStudioBtn = Button(this).apply {
            text = "✖ Cancel Processing"; setTextColor(Color.WHITE); textSize = 12.5f; typeface = Typeface.DEFAULT_BOLD
            visibility = View.GONE
            background = GradientDrawable().apply { setColor(Color.parseColor("#EF4444")); cornerRadius = dp(10).toFloat() }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) }
            setOnClickListener {
                activeFFmpegProcess?.destroyForcibly()
                isStudioBusy = false
                visibility = View.GONE
                statusTxt.setTextColor(Color.parseColor("#EF4444"))
                statusTxt.text = "Cancelled"
                clearNotification()
            }
        }
        val openOutBtn = Button(this).apply {
            text = "▶️ Open Output File"; setTextColor(Color.WHITE); textSize = 13f; typeface = Typeface.DEFAULT_BOLD
            visibility = View.GONE
            background = GradientDrawable().apply { setColor(Color.parseColor("#10B981")); cornerRadius = dp(10).toFloat() }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) }
        }

        val runBtn = Button(this).apply {
            text = "⚡ Start Processing"; setTextColor(Color.WHITE); textSize = 13.5f; typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply { setColor(Color.parseColor("#10B981")); cornerRadius = dp(10).toFloat() }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setOnClickListener {
                val uri = selectedFileUri ?: run { toast("Pehle Step 1 mein file select karein"); return@setOnClickListener }
                if (activeToolId == "addsong" && selectedSecondAudioUri == null) { toast("Step 3 mein song/audio select karein"); return@setOnClickListener }
                require24hKeyIfEnabled {
                    val customTrim = optInput1?.text?.toString()?.trim() ?: ""
                    val p1 = if (activeToolId == "trim" && customTrim.toIntOrNull() != null && customTrim.toInt() > 0) {
                        "0-${customTrim.toInt()}"
                    } else {
                        optInput1?.text?.toString()?.trim()?.takeIf { activeToolId == "mp3tag" } ?: chosenOption1
                    }
                    val p2 = optInput2?.text?.toString()?.trim() ?: chosenOption2
                    executeNativeFFmpegTool(uri, activeToolId ?: "", p1, p2, statusTxt, cancelStudioBtn, openOutBtn)
                }
            }
        }

        wsCard.addView(statusTxt); wsCard.addView(runBtn); wsCard.addView(cancelStudioBtn); wsCard.addView(openOutBtn)
        contentContainer.addView(wsCard)
    }

    private fun buildDynamicLibPath(): String {
        val paths = linkedSetOf<String>()
        paths.add(applicationInfo.nativeLibraryDir)
        listOf(noBackupFilesDir, filesDir, cacheDir).forEach { rootDir ->
            rootDir?.walkTopDown()?.maxDepth(6)?.forEach { f ->
                if (f.isFile && (f.name == "libavdevice.so" || f.name == "libavcodec.so" || f.name == "libc++_shared.so")) {
                    f.parentFile?.absolutePath?.let { paths.add(it) }
                }
            }
        }
        return paths.joinToString(":")
    }

    private fun executeNativeFFmpegTool(
        uri: Uri,
        toolId: String,
        p1: String,
        p2: String,
        statusTxt: TextView,
        cancelBtn: Button,
        openOutBtn: Button
    ) {
        if (isStudioBusy) {
            try { activeFFmpegProcess?.destroyForcibly() } catch (_: Throwable) {}
            isStudioBusy = false
        }
        isStudioBusy = true
        openOutBtn.visibility = View.GONE
        cancelBtn.visibility = View.VISIBLE
        statusTxt.setTextColor(Color.parseColor("#2563EB"))
        statusTxt.text = "⏳ Processing on device..."
        showProgressNotification("Solvrik Studio", "Processing $activeToolTitle...", 50)

        executor.execute {
            try {
                if (!engineReady) {
                    YoutubeDL.getInstance().init(applicationContext)
                    FFmpeg.getInstance().init(applicationContext)
                    engineReady = true
                }

                val ffmpegBin = File(applicationInfo.nativeLibraryDir, "libffmpeg.so")
                if (!ffmpegBin.exists()) throw Exception("FFmpeg binary missing")

                val in1 = copyUriToCache(uri, "in1")
                val in2 = if (toolId == "addsong" && selectedSecondAudioUri != null) copyUriToCache(selectedSecondAudioUri!!, "in2") else null

                val ts = System.currentTimeMillis() / 1000
                val tempOutDir = File(cacheDir, "studio_out").apply { if (!exists()) mkdirs() }

                val (finalName, args) = when (toolId) {
                    "v2mp3" -> "Solvrik_Audio_$ts.ogg" to listOf("-y", "-i", in1.absolutePath, "-vn", "-c:a", "libopus", "-b:a", "128k")
                    "trim" -> {
                        val parts = p1.split("-")
                        val s = parts.getOrNull(0) ?: "0"
                        val e = parts.getOrNull(1) ?: "15"
                        "Solvrik_Trim_$ts.mp4" to listOf("-y", "-ss", s, "-to", e, "-i", in1.absolutePath, "-c", "copy")
                    }
                    "compress" -> {
                        val height = p1.ifBlank { "720" }
                        "Solvrik_Compressed_${height}p_$ts.mp4" to listOf("-y", "-i", in1.absolutePath, "-vf", "scale=-2:$height", "-c:v", "mpeg4", "-q:v", "8", "-c:a", "aac")
                    }
                    "mute" -> "Solvrik_Muted_$ts.mp4" to listOf("-y", "-i", in1.absolutePath, "-an", "-c:v", "copy")
                    "v2gif" -> "Solvrik_Gif_$ts.gif" to listOf("-y", "-t", "10", "-i", in1.absolutePath, "-vf", "fps=10,scale=360:-1:flags=lanczos")
                    "convert" -> {
                        when (p1) {
                            "mkv" -> "Solvrik_Converted_$ts.mkv" to listOf("-y", "-i", in1.absolutePath, "-c", "copy")
                            "rot90" -> "Solvrik_Rot90_$ts.mp4" to listOf("-y", "-i", in1.absolutePath, "-vf", "transpose=1", "-c:a", "copy")
                            "rot180" -> "Solvrik_Rot180_$ts.mp4" to listOf("-y", "-i", in1.absolutePath, "-vf", "transpose=1,transpose=1", "-c:a", "copy")
                            else -> "Solvrik_Converted_$ts.mp4" to listOf("-y", "-i", in1.absolutePath, "-c", "copy")
                        }
                    }
                    "ratio" -> {
                        val crop = when (p1) {
                            "1:1" -> "crop=min(iw\\,ih):min(iw\\,ih)"
                            "16:9" -> "crop=iw:iw*9/16"
                            "4:5" -> "crop=ih*4/5:ih"
                            "4:3" -> "crop=ih*4/3:ih"
                            else -> "crop=ih*9/16:ih"
                        }
                        "Solvrik_Crop_$ts.mp4" to listOf("-y", "-i", in1.absolutePath, "-vf", crop, "-c:a", "copy")
                    }
                    "vspeed" -> {
                        val spd = p1.toDoubleOrNull()?.coerceIn(0.5, 2.0) ?: 1.5
                        val pts = String.format("%.4f*PTS", 1.0 / spd)
                        "Solvrik_Speed_$ts.mp4" to listOf("-y", "-i", in1.absolutePath, "-filter:v", "setpts=$pts", "-an")
                    }
                    "addsong" -> {
                        if (chosenOption1 == "mix") {
                            "Solvrik_MixedSong_$ts.mp4" to listOf(
                                "-y", "-i", in1.absolutePath, "-i", in2!!.absolutePath,
                                "-filter_complex", "[0:a][1:a]amix=inputs=2:duration=shortest[aout]",
                                "-map", "0:v:0", "-map", "[aout]", "-c:v", "copy", "-c:a", "aac", "-shortest"
                            )
                        } else {
                            "Solvrik_WithSong_$ts.mp4" to listOf(
                                "-y", "-i", in1.absolutePath, "-i", in2!!.absolutePath,
                                "-map", "0:v:0", "-map", "1:a:0", "-c:v", "copy", "-c:a", "aac", "-shortest"
                            )
                        }
                    }
                    "thumb" -> "Solvrik_Frame_$ts.jpg" to listOf("-y", "-i", in1.absolutePath, "-ss", "00:00:01", "-vframes", "1")
                    "a2voice" -> "Solvrik_Voice_$ts.ogg" to listOf("-y", "-i", in1.absolutePath, "-c:a", "libopus", "-b:a", "64k")
                    "voice2mp3" -> "Solvrik_Audio_$ts.ogg" to listOf("-y", "-i", in1.absolutePath, "-c:a", "libopus", "-b:a", "128k")
                    "lofi" -> {
                        val rate = p1.toDoubleOrNull()?.coerceIn(0.6, 1.0) ?: 0.85
                        "Solvrik_LoFi_$ts.ogg" to listOf("-y", "-i", in1.absolutePath, "-af", "asetrate=44100*$rate,aresample=44100,aecho=0.8:0.88:60:0.4", "-c:a", "libopus", "-b:a", "128k")
                    }
                    "aspeed" -> {
                        val spd = p1.toDoubleOrNull()?.coerceIn(0.5, 2.0) ?: 1.5
                        "Solvrik_FastAudio_$ts.ogg" to listOf("-y", "-i", in1.absolutePath, "-af", "atempo=$spd", "-c:a", "libopus", "-b:a", "128k")
                    }
                    "boost" -> {
                        val vol = p1.ifBlank { "2.0" }
                        "Solvrik_Boosted_$ts.ogg" to listOf("-y", "-i", in1.absolutePath, "-af", "volume=$vol", "-c:a", "libopus", "-b:a", "128k")
                    }
                    "mp3tag" -> {
                        val title = p1.ifBlank { "Solvrik Track" }
                        val artist = p2.ifBlank { "Solvrik Media" }
                        "Solvrik_Tagged_$ts.ogg" to listOf("-y", "-i", in1.absolutePath, "-c:a", "libopus", "-metadata", "title=$title", "-metadata", "artist=$artist")
                    }
                    else -> "Solvrik_Out_$ts.mp4" to listOf("-y", "-i", in1.absolutePath)
                }

                val tempOutFile = File(tempOutDir, finalName)
                if (tempOutFile.exists()) tempOutFile.delete()

                val cmdList = mutableListOf(ffmpegBin.absolutePath)
                cmdList.addAll(args)
                cmdList.add(tempOutFile.absolutePath)

                val pb = ProcessBuilder(cmdList)
                pb.environment()["LD_LIBRARY_PATH"] = buildDynamicLibPath()
                pb.redirectErrorStream(true)
                val proc = pb.start()
                activeFFmpegProcess = proc
                val logOut = proc.inputStream.bufferedReader().readText()
                val exit = proc.waitFor()
                activeFFmpegProcess = null
                in1.delete(); in2?.delete()

                if (exit == 0 && tempOutFile.exists()) {
                    val savedFile = exportToDownloads(tempOutFile, finalName)
                    tempOutFile.delete()
                    mainHandler.post {
                        isStudioBusy = false
                        cancelBtn.visibility = View.GONE
                        statusTxt.setTextColor(Color.parseColor("#10B981"))
                        statusTxt.text = "✅ Saved: ${savedFile.name}"
                        showDoneNotification("Studio Complete", savedFile.name)
                        openOutBtn.visibility = View.VISIBLE
                        openOutBtn.text = "▶️ Open ${savedFile.name}"
                        openOutBtn.setOnClickListener { openSavedFile(savedFile) }
                    }
                } else {
                    mainHandler.post {
                        isStudioBusy = false
                        cancelBtn.visibility = View.GONE
                        statusTxt.setTextColor(Color.parseColor("#EF4444"))
                        statusTxt.text = "❌ Error ($exit): ${logOut.takeLast(120)}"
                        clearNotification()
                    }
                }
            } catch (t: Throwable) {
                mainHandler.post {
                    isStudioBusy = false
                    cancelBtn.visibility = View.GONE
                    statusTxt.setTextColor(Color.parseColor("#EF4444"))
                    statusTxt.text = "❌ Error: ${t.message}"
                    clearNotification()
                }
            }
        }
    }

    private fun exportToDownloads(sourceFile: File, displayName: String): File {
        val folder = getCustomFolderName()
        val ext = displayName.substringAfterLast('.', "").lowercase()
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, displayName)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$folder")
            }
            val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                contentResolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourceFile).use { inp -> inp.copyTo(out) }
                }
            }
        }

        val publicDir = getOutputDir()
        val destFile = File(publicDir, displayName)
        if (!destFile.exists()) {
            try {
                FileInputStream(sourceFile).use { inp ->
                    FileOutputStream(destFile).use { out -> inp.copyTo(out) }
                }
                scanMediaFile(destFile)
            } catch (_: Throwable) {
                val appDir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: filesDir
                val fallback = File(appDir, displayName)
                FileInputStream(sourceFile).use { inp ->
                    FileOutputStream(fallback).use { out -> inp.copyTo(out) }
                }
                return fallback
            }
        }
        return destFile
    }

    // ==================== TAB 3: SAVED FILES ====================
    private fun showSavedTab() {
        highlightTab(savedTabBtn); contentContainer.removeAllViews()
        contentContainer.addView(sectionHeading("SAVED FILES (DOWNLOADS/${getCustomFolderName().uppercase()})"))

        val publicFiles = getOutputDir().listFiles()?.toList() ?: emptyList()
        val appFiles = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)?.listFiles()?.toList() ?: emptyList()
        val files = (publicFiles + appFiles).distinctBy { it.name }.sortedByDescending { it.lastModified() }

        if (files.isEmpty()) {
            contentContainer.addView(infoCard("No Files Yet", "Downloaded ya Studio mein banayi gayi files yahan dikhengi."))
            return
        }

        for (file in files) {
            val sizeMb = String.format("%.2f MB", file.length() / (1024.0 * 1024.0))
            val ico = when {
                file.name.endsWith(".mp3", true) || file.name.endsWith(".m4a", true) || file.name.endsWith(".ogg", true) || file.name.endsWith(".opus", true) -> "🎵"
                file.name.endsWith(".jpg", true) || file.name.endsWith(".gif", true) -> "🖼️"
                else -> "🎬"
            }
            contentContainer.addView(toolRow(ico, file.name, "Size: $sizeMb • Tap to Open") { openSavedFile(file) })
        }
    }

    // ==================== TAB 4: MENU (STORE APK REMOVED + ECOSYSTEM SYNCED) ====================
    private fun showMenuTab() {
        highlightTab(menuTabBtn); contentContainer.removeAllViews()

        contentContainer.addView(sectionHeading("SOLVRIK STORE PWA & WEBSITE"))
        contentContainer.addView(menuAppBox(
            icon = "🏪",
            title = "Solvrik Store PWA",
            sub = "Installable Web Hub • Apps, PWAs, Mini Apps & Updates",
            btnText = "🏪 Open Solvrik Store PWA",
            btnColor = "#2563EB"
        ) { openUrl(storePwaUrl) })

        contentContainer.addView(menuAppBox(
            icon = "🌐",
            title = "Solvrik Ki Duniya (Website)",
            sub = "Official Website & Custom Bot/App/Web Orders",
            btnText = "🌐 Open Official Website",
            btnColor = "#10B981"
        ) { openUrl(websiteUrl) })

        contentContainer.addView(sectionHeading("SOLVRIK BOTS & WEB STUDIO"))
        contentContainer.addView(toolRow("🧰", "Solvrik ToolBox Bot", "@SolvrikToolsBot • 165+ Instant Utilities") { openTelegram("SolvrikToolsBot") })
        contentContainer.addView(toolRow("🎬", "Solvrik Media Bot", "@SolvrikMediaBot • Reels, Shorts & Audio") { openTelegram("SolvrikMediaBot") })
        contentContainer.addView(toolRow("📚", "Solvrik Notes Bot", "@SolvrikNotesBot • All-India Boards & JEE/NEET") { openTelegram("SolvrikNotesBot") })
        contentContainer.addView(toolRow("🎨", "Exam Photo & Doc Web Tool", "Exact KB Resize, Passport & QR Generator") { openUrl(studioWebUrl) })

        contentContainer.addView(sectionHeading("SETTINGS, KEY & ENGINE"))
        contentContainer.addView(toolRow(
            "🔑",
            "24-Hour Key Status",
            if (isAppKeyModeEnabled()) getKeyRemainingText() else "Off (Free Access)"
        ) {
            if (isAppKeyModeEnabled() && !hasActive24hKey()) {
                openUrl(buildAppKeyVerifyUrl())
            } else {
                toast("Key Status: ${if (isAppKeyModeEnabled()) getKeyRemainingText() else "Free Access"}")
            }
        })
        contentContainer.addView(toolRow("📁", "Custom Save Folder", "Current: Downloads/${getCustomFolderName()}") {
            val input = EditText(this).apply { setText(getCustomFolderName()) }
            AlertDialog.Builder(this).setTitle("📁 Set Save Folder Name").setView(input)
                .setPositiveButton("Save") { _, _ ->
                    val name = input.text.toString().replace(Regex("[^a-zA-Z0-9_-]"), "").ifBlank { "SolvrikMedia" }
                    getSharedPreferences("solvrik_prefs", MODE_PRIVATE).edit().putString("save_folder", name).apply()
                    toast("Folder updated: Downloads/$name"); showMenuTab()
                }.setNegativeButton("Cancel", null).show()
        })
        contentContainer.addView(toolRow("🔄", "Update Download Engine", "Latest nightly engine sync karein") {
            toast("Updating engine...")
            executor.execute {
                try {
                    YoutubeDL.getInstance().updateYoutubeDL(applicationContext, YoutubeDL.UpdateChannel.NIGHTLY)
                    mainHandler.post { toast("✅ Engine Updated!") }
                } catch (e: Throwable) {
                    mainHandler.post { toast("❌ Update failed: ${e.message}") }
                }
            }
        })

        contentContainer.addView(sectionHeading("OFFICIAL CHANNELS & SUPPORT"))
        contentContainer.addView(toolRow("💬", "Support & Order Desk", "@SolvrikSupportBot") { openTelegram("SolvrikSupportBot") })
        contentContainer.addView(toolRow("📢", "Official Channel", "@SolvrikHQ") { openTelegram("SolvrikHQ") })
        contentContainer.addView(toolRow("📸", "Instagram", "@solvrik.hq") { openUrl("https://www.instagram.com/solvrik.hq/") })
        contentContainer.addView(toolRow("▶️", "YouTube Shorts", "@SolvrikHQ") { openUrl("https://www.youtube.com/@SolvrikHQ") })
    }

    private fun menuAppBox(icon: String, title: String, sub: String, btnText: String, btnColor: String, onClick: () -> Unit): View {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardDrawable(cCard, cStroke)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) }

            val top = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            top.addView(TextView(this@MainActivity).apply { text = icon; textSize = 22f; layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)); gravity = Gravity.CENTER })
            val col = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(10) }
            }
            col.addView(TextView(this@MainActivity).apply { text = title; setTextColor(cText); textSize = 14.5f; typeface = Typeface.DEFAULT_BOLD })
            col.addView(TextView(this@MainActivity).apply { text = sub; setTextColor(cMuted); textSize = 11.5f })
            top.addView(col)
            addView(top)

            addView(Button(this@MainActivity).apply {
                text = btnText; setTextColor(Color.WHITE); textSize = 12f; typeface = Typeface.DEFAULT_BOLD
                background = GradientDrawable().apply { setColor(Color.parseColor(btnColor)); cornerRadius = dp(9).toFloat() }
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) }
                setOnClickListener { onClick() }
            })
        }
    }

    private fun showNotificationsDialog() {
        toast("Checking updates...")
        executor.execute {
            try {
                val conn = URL("$storeJsonUrl?t=${System.currentTimeMillis()}").openConnection() as HttpURLConnection
                conn.connectTimeout = 6000
                val json = JSONObject(conn.inputStream.bufferedReader().readText())
                val ann = json.optString("announcement", "Sabhi tools up-to-date hain!")
                mainHandler.post {
                    AlertDialog.Builder(this)
                        .setTitle("🔔 Solvrik Notifications")
                        .setMessage("• $ann\n\n• Solvrik Media $currentVersionLabel: Store PWA Synced + 16 Studio Tools.")
                        .setPositiveButton("OK", null).show()
                }
            } catch (_: Throwable) { mainHandler.post { toast("Notifications load nahi ho payi") } }
        }
    }

    private fun getFileNameFromUri(uri: Uri): String {
        var name = "Selected File"
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) name = cursor.getString(idx)
        }
        return name
    }

    private fun setupNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(notifChannelId, "Solvrik Media Tasks", NotificationManager.IMPORTANCE_LOW)
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(ch)
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
        }
    }

    private fun showProgressNotification(title: String, text: String, progress: Int) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val builder = NotificationCompat.Builder(this, notifChannelId)
            .setSmallIcon(android.R.drawable.stat_sys_download).setContentTitle(title).setContentText(text)
            .setOngoing(true).setOnlyAlertOnce(true).setProgress(100, progress, progress == 0)
        nm.notify(notifId, builder.build())
    }

    private fun showDoneNotification(title: String, text: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val builder = NotificationCompat.Builder(this, notifChannelId)
            .setSmallIcon(android.R.drawable.stat_sys_download_done).setContentTitle(title).setContentText(text).setAutoCancel(true)
        nm.notify(notifId, builder.build())
    }

    private fun clearNotification() { (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(notifId) }

    private fun getCustomFolderName(): String =
        getSharedPreferences("solvrik_prefs", MODE_PRIVATE).getString("save_folder", "SolvrikMedia") ?: "SolvrikMedia"

    private fun getOutputDir(): File {
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), getCustomFolderName())
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun scanMediaFile(file: File) { MediaScannerConnection.scanFile(this, arrayOf(file.absolutePath), null, null) }

    private fun openSavedFile(file: File) {
        try {
            val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
            val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase()) ?: "*/*"
            val intent = Intent(Intent.ACTION_VIEW).apply { setDataAndType(uri, mime); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            startActivity(Intent.createChooser(intent, "Open with"))
        } catch (e: Throwable) { toast("File open nahi ho payi: ${e.message}") }
    }

    private fun copyUriToCache(uri: Uri, prefix: String): File {
        val temp = File(cacheDir, "${prefix}_${System.currentTimeMillis()}.tmp")
        contentResolver.openInputStream(uri)?.use { input -> FileOutputStream(temp).use { output -> input.copyTo(output) } }
        return temp
    }

    private fun toolRow(icon: String, title: String, sub: String, onClick: () -> Unit): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        background = cardDrawable(cCard, cStroke); setPadding(dp(14), dp(12), dp(14), dp(12))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
        addView(TextView(this@MainActivity).apply { text = icon; textSize = 20f; gravity = Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(dp(38), dp(38)) })
        val col = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(10) }
        }
        col.addView(TextView(this@MainActivity).apply { text = title; setTextColor(cText); textSize = 14f; typeface = Typeface.DEFAULT_BOLD })
        col.addView(TextView(this@MainActivity).apply { text = sub; setTextColor(cMuted); textSize = 11.5f })
        addView(col)
        addView(TextView(this@MainActivity).apply { text = "›"; setTextColor(Color.parseColor("#10B981")); textSize = 20f; typeface = Typeface.DEFAULT_BOLD })
        setOnClickListener { onClick() }
    }

    private fun infoCard(title: String, desc: String): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; background = cardDrawable(cCard, cStroke); setPadding(dp(14), dp(12), dp(14), dp(12))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
        addView(TextView(this@MainActivity).apply { text = title; setTextColor(cText); textSize = 13.5f; typeface = Typeface.DEFAULT_BOLD })
        addView(TextView(this@MainActivity).apply { text = desc; setTextColor(cMuted); textSize = 11.5f; setPadding(0, dp(3), 0, 0) })
    }

    private fun sectionHeading(label: String): TextView = TextView(this).apply {
        text = label; setTextColor(cMuted); textSize = 11.5f; typeface = Typeface.DEFAULT_BOLD; setPadding(dp(2), dp(8), 0, dp(8))
    }

    private fun makeBottomTab(label: String, onClick: () -> Unit): Button = Button(this).apply {
        text = label; textSize = 11.5f; typeface = Typeface.DEFAULT_BOLD; layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f); setOnClickListener { onClick() }
    }

    private fun highlightTab(activeBtn: Button) {
        listOf(dlTabBtn, studioTabBtn, savedTabBtn, menuTabBtn).forEach { b ->
            val selected = (b == activeBtn)
            b.setTextColor(if (selected) Color.parseColor("#10B981") else cMuted)
            b.setBackgroundColor(if (selected) cTabActiveBg else Color.TRANSPARENT)
        }
    }

    private fun cardDrawable(bgColor: Int, strokeColor: Int): GradientDrawable = GradientDrawable().apply {
        setColor(bgColor); setStroke(dp(1), strokeColor); cornerRadius = dp(14).toFloat()
    }

    private fun openTelegram(username: String) {
        val clean = username.removePrefix("@")
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("tg://resolve?domain=$clean"))) }
        catch (_: Exception) { openUrl("https://telegram.me/$clean") }
    }

    private fun openUrl(url: String) { try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: Throwable) {} }
    private fun toast(msg: String) { Toast.makeText(this, msg, Toast.LENGTH_SHORT).show() }
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
