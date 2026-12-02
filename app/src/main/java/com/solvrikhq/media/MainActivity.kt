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
        return "Active (${hours}h${mins}m left)"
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
            visibility = if (isDlBusy) View.VISIBLE
