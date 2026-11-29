package com.solvrikhq.media

import android.Manifest
import android.app.AlertDialog
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ClipboardManager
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
import android.provider.OpenableColumns
import android.text.InputType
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
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var contentContainer: LinearLayout
    private lateinit var dlTabBtn: Button
    private lateinit var studioTabBtn: Button
    private lateinit var savedTabBtn: Button
    private lateinit var menuTabBtn: Button
    private lateinit var engineBadge: TextView
    private lateinit var primaryFilePicker: ActivityResultLauncher<String>
    private lateinit var secondaryAudioPicker: ActivityResultLauncher<String>

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var engineReady = false
    private var isBusy = false
    private val dlProcessId = "solvrik_dl_task"
    private val notifChannelId = "solvrik_media_channel"
    private val notifId = 2026

    // Persistent Downloader State
    private var savedUrlInput = ""
    private var fetchedTitle = ""
    private var fetchedDuration = ""
    private var dlStatusMessage = "Link paste karke 'Fetch Quality' dabayein"
    private var dlProgressPct = 0
    private var isDownloadingNow = false
    private var lastDownloadedFile: File? = null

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

    // System Theme Colors
    private var cBg = 0
    private var cSurface = 0
    private var cCard = 0
    private var cInput = 0
    private var cStroke = 0
    private var cText = 0
    private var cMuted = 0
    private var cTabActiveBg = 0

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

        executor.execute {
            try {
                YoutubeDL.getInstance().init(applicationContext)
                FFmpeg.getInstance().init(applicationContext)
                engineReady = true
                mainHandler.post { engineBadge.text = "v1.3 • Engine Ready" }
            } catch (_: Exception) {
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
            text = "M"
            setTextColor(Color.WHITE)
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#059669"), Color.parseColor("#10B981"))
            ).apply { cornerRadius = dp(10).toFloat() }
            layoutParams = LinearLayout.LayoutParams(dp(38), dp(38))
        }

        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(12) }
        }
        titleCol.addView(TextView(this).apply {
            text = "Solvrik Media"
            setTextColor(cText)
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
        })
        engineBadge = TextView(this).apply {
            text = "Initializing engine..."
            setTextColor(Color.parseColor("#10B981"))
            textSize = 11.5f
        }
        titleCol.addView(engineBadge)

        val bellBtn = Button(this).apply {
            text = "🔔"
            textSize = 16f
            background = cardDrawable(cCard, cStroke)
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
            setOnClickListener { showNotificationsDialog() }
        }

        topBar.addView(logoBadge)
        topBar.addView(titleCol)
        topBar.addView(bellBtn)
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

        bottomBar.addView(dlTabBtn)
        bottomBar.addView(studioTabBtn)
        bottomBar.addView(savedTabBtn)
        bottomBar.addView(menuTabBtn)
        root.addView(bottomBar)

        setContentView(root)
        showDownloaderTab()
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

    // ==================== TAB 1: PERSISTENT DOWNLOADER ====================
    private fun showDownloaderTab() {
        highlightTab(dlTabBtn)
        contentContainer.removeAllViews()
        contentContainer.addView(sectionHeading("SOLVRIK LINK DOWNLOADER"))

        val dlCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardDrawable(cCard, Color.parseColor("#10B981"))
            setPadding(dp(16), dp(16), dp(16), dp(16))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            }
        }

        dlCard.addView(TextView(this).apply {
            text = "YouTube, Shorts, Reels & Video Saver"
            setTextColor(cText); textSize = 15.5f; typeface = Typeface.DEFAULT_BOLD
        })
        dlCard.addView(TextView(this).apply {
            text = "Folder: Downloads/${getCustomFolderName()}"
            setTextColor(cMuted); textSize = 11.5f; setPadding(0, dp(4), 0, dp(10))
        })

        val urlInput = EditText(this).apply {
            hint = "Paste YouTube / Shorts / Reels link here..."
            setText(savedUrlInput)
            setHintTextColor(cMuted); setTextColor(cText); textSize = 13.5f
            background = cardDrawable(cInput, cStroke)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
        }
        dlCard.addView(urlInput)

        val topBtns = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
        }
        val pasteBtn = Button(this).apply {
            text = "📋 Paste"
            setTextColor(Color.parseColor("#2563EB")); textSize = 12f; typeface = Typeface.DEFAULT_BOLD
            background = cardDrawable(cInput, cStroke)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
            setOnClickListener {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val clip = cm.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
                if (clip.isNotBlank()) {
                    urlInput.setText(clip)
                    savedUrlInput = clip
                } else toast("Clipboard khali hai")
            }
        }
        val fetchBtn = Button(this).apply {
            text = "🔍 Fetch Quality"
            setTextColor(Color.WHITE); textSize = 12.5f; typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply { setColor(Color.parseColor("#2563EB")); cornerRadius = dp(10).toFloat() }
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f).apply { marginStart = dp(6) }
        }
        topBtns.addView(pasteBtn)
        topBtns.addView(fetchBtn)
        dlCard.addView(topBtns)

        val resultBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (fetchedTitle.isNotBlank()) View.VISIBLE else View.GONE
            setPadding(0, dp(6), 0, dp(6))
        }
        dlCard.addView(resultBox)

        val progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = dlProgressPct
            visibility = if (isDownloadingNow) View.VISIBLE else View.GONE
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(8)).apply { bottomMargin = dp(8) }
        }
        val statusText = TextView(this).apply {
            text = dlStatusMessage
            setTextColor(Color.parseColor("#10B981"))
            textSize = 12f
            setPadding(0, dp(2), 0, dp(8))
        }
        val cancelBtn = Button(this).apply {
            text = "✖ Cancel Task"
            setTextColor(Color.WHITE); textSize = 12f; typeface = Typeface.DEFAULT_BOLD
            visibility = if (isDownloadingNow) View.VISIBLE else View.GONE
            background = GradientDrawable().apply { setColor(Color.parseColor("#EF4444")); cornerRadius = dp(9).toFloat() }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(6)
            }
            setOnClickListener {
                YoutubeDL.getInstance().destroyProcessById(dlProcessId)
                isBusy = false
                isDownloadingNow = false
                dlProgressPct = 0
                dlStatusMessage = "Task cancelled"
                progressBar.visibility = View.GONE
                visibility = View.GONE
                statusText.text = dlStatusMessage
                clearNotification()
            }
        }
        val openDownloadedBtn = Button(this).apply {
            val f = lastDownloadedFile
            text = if (f != null) "▶️ Open ${f.name.take(26)}" else "▶️ Open File"
            setTextColor(Color.WHITE); textSize = 12.5f; typeface = Typeface.DEFAULT_BOLD
            visibility = if (f != null && f.exists()) View.VISIBLE else View.GONE
            background = GradientDrawable().apply { setColor(Color.parseColor("#10B981")); cornerRadius = dp(9).toFloat() }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(4)
            }
            setOnClickListener { lastDownloadedFile?.let { openSavedFile(it) } }
        }

        liveDlProgress = progressBar
        liveDlStatus = statusText
        liveDlCancelBtn = cancelBtn
        liveDlOpenBtn = openDownloadedBtn

        if (fetchedTitle.isNotBlank()) {
            populateQualityButtons(resultBox, savedUrlInput)
        }

        dlCard.addView(progressBar)
        dlCard.addView(statusText)
        dlCard.addView(cancelBtn)
        dlCard.addView(openDownloadedBtn)
        contentContainer.addView(dlCard)

        fetchBtn.setOnClickListener {
            val link = urlInput.text.toString().trim()
            if (link.isBlank() || !link.startsWith("http")) {
                toast("Pehle sahi link paste karein")
                return@setOnClickListener
            }
            savedUrlInput = link
            fetchVideoInfo(link, resultBox)
        }
    }

    private fun populateQualityButtons(resultBox: LinearLayout, url: String) {
        resultBox.removeAllViews()
        resultBox.visibility = View.VISIBLE
        resultBox.addView(TextView(this).apply {
            text = "🎬 $fetchedTitle ($fetchedDuration)"
            setTextColor(cText); textSize = 13.5f; typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(4), 0, dp(8))
        })

        val qualities = listOf(
            Triple("🎬 1080p HD (MP4)", "bestvideo[height<=1080]+bestaudio/best[height<=1080]/best", false),
            Triple("🎬 720p HD (MP4)", "bestvideo[height<=720]+bestaudio/best[height<=720]/best", false),
            Triple("🎬 480p SD (MP4)", "best[height<=480]/best", false),
            Triple("🎬 360p Fast (MP4)", "best[height<=360]/best", false),
            Triple("🎵 Best Audio (MP3)", "mp3", true),
            Triple("🎧 Best Audio (M4A)", "m4a", true)
        )

        for ((label, fmt, isAudio) in qualities) {
            resultBox.addView(Button(this).apply {
                text = label
                setTextColor(Color.WHITE); textSize = 12f; typeface = Typeface.DEFAULT_BOLD
                background = GradientDrawable().apply {
                    setColor(if (isAudio) Color.parseColor("#10B981") else Color.parseColor("#2563EB"))
                    cornerRadius = dp(9).toFloat()
                }
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(6)
                }
                setOnClickListener { startQualityDownload(url, fmt, isAudio) }
            })
        }
    }

    private fun fetchVideoInfo(url: String, resultBox: LinearLayout) {
        if (isBusy) {
            toast("Ek task pehle se chal raha hai — Cancel button use karein")
            return
        }
        isBusy = true
        fetchedTitle = ""
        lastDownloadedFile = null
        resultBox.removeAllViews()
        resultBox.visibility = View.GONE
        liveDlOpenBtn?.visibility = View.GONE
        dlStatusMessage = "🔍 Fetching video details..."
        liveDlStatus?.setTextColor(Color.parseColor("#2563EB"))
        liveDlStatus?.text = dlStatusMessage

        executor.execute {
            try {
                if (!engineReady) {
                    YoutubeDL.getInstance().init(applicationContext)
                    FFmpeg.getInstance().init(applicationContext)
                    engineReady = true
                }
                val infoReq = YoutubeDLRequest(url)
                infoReq.addOption("--no-playlist")
                infoReq.addOption("--no-check-certificates")
                val info = YoutubeDL.getInstance().getInfo(infoReq)
                fetchedTitle = info.title ?: "Video"
                val durSec = info.duration
                fetchedDuration = if (durSec > 0) "${durSec / 60}m ${durSec % 60}s" else "Ready"

                mainHandler.post {
                    isBusy = false
                    dlStatusMessage = "✅ Found! Neeche se quality choose karein:"
                    liveDlStatus?.setTextColor(Color.parseColor("#10B981"))
                    liveDlStatus?.text = dlStatusMessage
                    populateQualityButtons(resultBox, url)
                }
            } catch (e: Exception) {
                mainHandler.post {
                    isBusy = false
                    dlStatusMessage = "❌ Fetch failed: ${e.message?.take(120) ?: "Try Update Engine in Menu"}"
                    liveDlStatus?.setTextColor(Color.parseColor("#EF4444"))
                    liveDlStatus?.text = dlStatusMessage
                }
            }
        }
    }

    private fun startQualityDownload(url: String, formatCode: String, isAudio: Boolean) {
        if (isBusy) {
            toast("Ek task pehle se chal raha hai — Cancel button use karein")
            return
        }
        isBusy = true
        isDownloadingNow = true
        dlProgressPct = 0
        lastDownloadedFile = null
        dlStatusMessage = "Starting download..."

        liveDlOpenBtn?.visibility = View.GONE
        liveDlProgress?.visibility = View.VISIBLE
        liveDlProgress?.progress = 0
        liveDlCancelBtn?.visibility = View.VISIBLE
        liveDlStatus?.setTextColor(Color.parseColor("#2563EB"))
        liveDlStatus?.text = dlStatusMessage
        showProgressNotification("Solvrik Media", "Starting download...", 0)

        executor.execute {
            try {
                val outDir = getOutputDir()
                val beforeFiles = outDir.listFiles()?.map { it.name }?.toSet() ?: emptySet()

                val request = YoutubeDLRequest(url)
                request.addOption("--no-playlist")
                request.addOption("--no-check-certificates")
                request.addOption("-o", "${outDir.absolutePath}/%(title).50s.%(ext)s")
                if (isAudio) {
                    request.addOption("-x")
                    request.addOption("--audio-format", formatCode)
                } else {
                    request.addOption("-f", formatCode)
                    request.addOption("--merge-output-format", "mp4")
                }

                YoutubeDL.getInstance().execute(request, dlProcessId) { progress, eta, _ ->
                    val p = progress.toInt().coerceIn(0, 100)
                    dlProgressPct = p
                    dlStatusMessage = "Downloading... $p% (ETA: ${eta}s)"
                    showProgressNotification("Downloading Media", "$p% (ETA: ${eta}s)", p)
                    mainHandler.post {
                        liveDlProgress?.progress = p
                        liveDlStatus?.text = dlStatusMessage
                    }
                }

                val newFile = outDir.listFiles()?.firstOrNull { it.name !in beforeFiles }
                    ?: outDir.listFiles()?.maxByOrNull { it.lastModified() }

                if (newFile != null) scanMediaFile(newFile)
                lastDownloadedFile = newFile

                mainHandler.post {
                    isBusy = false
                    isDownloadingNow = false
                    dlProgressPct = 100
                    dlStatusMessage = "✅ Saved in Downloads/${getCustomFolderName()}!"
                    liveDlProgress?.progress = 100
                    liveDlCancelBtn?.visibility = View.GONE
                    liveDlStatus?.setTextColor(Color.parseColor("#10B981"))
                    liveDlStatus?.text = dlStatusMessage
                    showDoneNotification("Download Complete", newFile?.name ?: "Saved")
                    if (newFile != null) {
                        liveDlOpenBtn?.visibility = View.VISIBLE
                        liveDlOpenBtn?.text = "▶️ Open ${newFile.name.take(26)}"
                        liveDlOpenBtn?.setOnClickListener { openSavedFile(newFile) }
                    }
                }
            } catch (e: Exception) {
                mainHandler.post {
                    isBusy = false
                    isDownloadingNow = false
                    dlStatusMessage = "❌ Error: ${e.message?.take(120) ?: "Failed"}"
                    liveDlProgress?.visibility = View.GONE
                    liveDlCancelBtn?.visibility = View.GONE
                    liveDlStatus?.setTextColor(Color.parseColor("#EF4444"))
                    liveDlStatus?.text = dlStatusMessage
                    clearNotification()
                }
            }
        }
    }

    // ==================== TAB 2: MINI-APP STYLE STUDIO & WORKSPACE ====================
    private fun showStudioTab() {
        activeToolId = null
        highlightTab(studioTabBtn)
        contentContainer.removeAllViews()

        contentContainer.addView(sectionHeading("VIDEO STUDIO (TAP TOOL TO OPEN WORKSPACE)"))
        contentContainer.addView(toolRow("🎵", "Video → MP3", "Kisi bhi video se HD MP3 audio nikalein") {
            openToolWorkspace("v2mp3", "🎵 Video → MP3", "Video file select karein aur HD MP3 audio nikalein.", "video/*")
        })
        contentContainer.addView(toolRow("✂️", "Trim / Cutter", "Start–End seconds dekar video cut karein") {
            openToolWorkspace("trim", "✂️ Trim / Cutter", "Video select karke start aur end seconds daalein.", "video/*")
        })
        contentContainer.addView(toolRow("📦", "Compress Video", "Video ka size (MB) kam karein") {
            openToolWorkspace("compress", "📦 Compress Video", "Video file select karein aur size compress karein.", "video/*")
        })
        contentContainer.addView(toolRow("🔇", "Mute Video", "Video se background sound hatayein") {
            openToolWorkspace("mute", "🔇 Mute Video", "Video ka sound completely remove karein.", "video/*")
        })
        contentContainer.addView(toolRow("🎞️", "Video → GIF", "Video clip ko animated GIF banayein") {
            openToolWorkspace("v2gif", "🎞️ Video → GIF", "First 10 seconds ko smooth GIF mein badlein.", "video/*")
        })
        contentContainer.addView(toolRow("🔄", "Format Converter", "Video ko MP4 ya MKV format mein badlein") {
            openToolWorkspace("convert", "🔄 Format Converter", "Output format choose karke video convert karein.", "video/*")
        })
        contentContainer.addView(toolRow("📐", "Crop Video as Ratio", "9:16 Reels, 1:1 Square, ya 16:9 YouTube") {
            openToolWorkspace("ratio", "📐 Crop Video as Ratio", "Reels (9:16), Square (1:1), ya YouTube (16:9) crop.", "video/*")
        })
        contentContainer.addView(toolRow("⚡", "Video Speed", "Video ko 1.5x Fast ya 0.5x Slow-Mo karein") {
            openToolWorkspace("vspeed", "⚡ Video Speed", "Fast motion ya Slow motion apply karein.", "video/*")
        })
        contentContainer.addView(toolRow("🎶", "Add Song to Video", "Video mein apna pasandida song lagayein") {
            openToolWorkspace("addsong", "🎶 Add Song to Video", "Video aur Audio dono select karke merge karein.", "video/*")
        })
        contentContainer.addView(toolRow("🖼️", "Extract HD Frame", "Video ka HD photo/thumbnail save karein") {
            openToolWorkspace("thumb", "🖼️ Extract HD Frame", "Video se high-quality JPG photo nikalein.", "video/*")
        })

        contentContainer.addView(sectionHeading("AUDIO STUDIO (TAP TOOL TO OPEN WORKSPACE)"))
        contentContainer.addView(toolRow("🎙️", "Audio → Voice Note", "MP3/Audio ko Telegram/WhatsApp OGG Voice banayein") {
            openToolWorkspace("a2voice", "🎙️ Audio → Voice Note", "Audio ko OGG Opus voice note format mein badlein.", "audio/*")
        })
        contentContainer.addView(toolRow("🎵", "Voice Note → MP3", "OGG/Voice Note ko standard MP3 banayein") {
            openToolWorkspace("voice2mp3", "🎵 Voice Note → MP3", "Voice note ya OGG audio ko MP3 banayein.", "audio/*")
        })
        contentContainer.addView(toolRow("🎧", "Slowed + Reverb (Lo-Fi)", "Song ko Lo-Fi slowed + echo banayein") {
            openToolWorkspace("lofi", "🎧 Slowed + Reverb (Lo-Fi)", "Song ko aesthetic Lo-Fi slowed + reverb banayein.", "audio/*")
        })
        contentContainer.addView(toolRow("⚡", "Audio Speed (1.5x)", "Audio/lecture ki speed 1.5x fast karein") {
            openToolWorkspace("aspeed", "⚡ Audio Speed", "Lecture ya audio speed badhayein.", "audio/*")
        })
        contentContainer.addView(toolRow("🔊", "Volume Booster (+200%)", "Low audio/song ki awaaz double karein") {
            openToolWorkspace("boost", "🔊 Volume Booster", "Low sound audio ko 200% boost karein.", "audio/*")
        })
        contentContainer.addView(toolRow("🏷️", "MP3 Tag Editor", "Song ka Title aur Artist name edit karein") {
            openToolWorkspace("mp3tag", "🏷️ MP3 Tag Editor", "Song ka Title aur Artist name save karein.", "audio/*")
        })
    }

    private fun openToolWorkspace(id: String, title: String, desc: String, mime: String) {
        activeToolId = id
        activeToolTitle = title
        activeToolDesc = desc
        activeToolMime = mime
        selectedFileUri = null
        selectedFileName = ""
        selectedSecondAudioUri = null
        selectedSecondAudioName = ""
        renderToolWorkspace()
    }

    private fun renderToolWorkspace() {
        highlightTab(studioTabBtn)
        contentContainer.removeAllViews()

        val backBtn = Button(this).apply {
            text = "← Back to All Studio Tools"
            setTextColor(Color.parseColor("#38BDF8"))
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            background = cardDrawable(cCard, cStroke)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            }
            setOnClickListener { showStudioTab() }
        }
        contentContainer.addView(backBtn)

        val wsCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardDrawable(cCard, Color.parseColor("#10B981"))
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }

        wsCard.addView(TextView(this).apply {
            text = activeToolTitle
            setTextColor(cText); textSize = 17f; typeface = Typeface.DEFAULT_BOLD
        })
        wsCard.addView(TextView(this).apply {
            text = activeToolDesc
            setTextColor(cMuted); textSize = 12.5f
            setPadding(0, dp(4), 0, dp(14))
        })

        val pickBtn = Button(this).apply {
            text = if (selectedFileName.isBlank()) "📂 Step 1: Choose File From Phone" else "✅ Selected: $selectedFileName"
            setTextColor(Color.WHITE); textSize = 13f; typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                setColor(if (selectedFileName.isBlank()) Color.parseColor("#2563EB") else Color.parseColor("#0D9488"))
                cornerRadius = dp(10).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            }
            setOnClickListener { primaryFilePicker.launch(activeToolMime) }
        }
        wsCard.addView(pickBtn)

        var optInput1: EditText? = null
        var optInput2: EditText? = null

        when (activeToolId) {
            "trim" -> {
                optInput1 = EditText(this).apply {
                    hint = "Start Second (e.g. 0)"; setText("0")
                    inputType = InputType.TYPE_CLASS_NUMBER; setTextColor(cText); setHintTextColor(cMuted)
                    background = cardDrawable(cInput, cStroke); setPadding(dp(12), dp(10), dp(12), dp(10))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
                }
                optInput2 = EditText(this).apply {
                    hint = "End Second (e.g. 15)"; setText("15")
                    inputType = InputType.TYPE_CLASS_NUMBER; setTextColor(cText); setHintTextColor(cMuted)
                    background = cardDrawable(cInput, cStroke); setPadding(dp(12), dp(10), dp(12), dp(10))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) }
                }
                wsCard.addView(optInput1); wsCard.addView(optInput2)
            }
            "ratio" -> {
                optInput1 = EditText(this).apply {
                    hint = "Ratio: 9:16, 1:1, or 16:9"; setText("9:16")
                    setTextColor(cText); setHintTextColor(cMuted)
                    background = cardDrawable(cInput, cStroke); setPadding(dp(12), dp(10), dp(12), dp(10))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) }
                }
                wsCard.addView(optInput1)
            }
            "convert" -> {
                optInput1 = EditText(this).apply {
                    hint = "Format: mp4 or mkv"; setText("mp4")
                    setTextColor(cText); setHintTextColor(cMuted)
                    background = cardDrawable(cInput, cStroke); setPadding(dp(12), dp(10), dp(12), dp(10))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) }
                }
                wsCard.addView(optInput1)
            }
            "vspeed", "aspeed" -> {
                optInput1 = EditText(this).apply {
                    hint = "Speed: 1.5, 2.0, or 0.5"; setText("1.5")
                    setTextColor(cText); setHintTextColor(cMuted)
                    background = cardDrawable(cInput, cStroke); setPadding(dp(12), dp(10), dp(12), dp(10))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) }
                }
                wsCard.addView(optInput1)
            }
            "mp3tag" -> {
                optInput1 = EditText(this).apply {
                    hint = "Song Title"; setText("Solvrik Track")
                    setTextColor(cText); setHintTextColor(cMuted)
                    background = cardDrawable(cInput, cStroke); setPadding(dp(12), dp(10), dp(12), dp(10))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
                }
                optInput2 = EditText(this).apply {
                    hint = "Artist Name"; setText("Solvrik Media")
                    setTextColor(cText); setHintTextColor(cMuted)
                    background = cardDrawable(cInput, cStroke); setPadding(dp(12), dp(10), dp(12), dp(10))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) }
                }
                wsCard.addView(optInput1); wsCard.addView(optInput2)
            }
            "addsong" -> {
                val pickAudioBtn = Button(this).apply {
                    text = if (selectedSecondAudioName.isBlank()) "🎵 Step 2: Choose Song / Audio" else "✅ Song: $selectedSecondAudioName"
                    setTextColor(Color.WHITE); textSize = 12.5f; typeface = Typeface.DEFAULT_BOLD
                    background = GradientDrawable().apply {
                        setColor(if (selectedSecondAudioName.isBlank()) Color.parseColor("#3B82F6") else Color.parseColor("#0D9488"))
                        cornerRadius = dp(10).toFloat()
                    }
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(12)
                    }
                    setOnClickListener { secondaryAudioPicker.launch("audio/*") }
                }
                wsCard.addView(pickAudioBtn)
            }
        }

        val statusTxt = TextView(this).apply {
            text = "Ready to process"
            setTextColor(Color.parseColor("#10B981"))
            textSize = 12.5f
            setPadding(0, dp(4), 0, dp(10))
        }
        val openOutBtn = Button(this).apply {
            text = "▶️ Open Output File"
            setTextColor(Color.WHITE); textSize = 13f; typeface = Typeface.DEFAULT_BOLD
            visibility = View.GONE
            background = GradientDrawable().apply { setColor(Color.parseColor("#10B981")); cornerRadius = dp(10).toFloat() }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8)
            }
        }

        val runBtn = Button(this).apply {
            text = "⚡ Start Processing"
            setTextColor(Color.WHITE); textSize = 13.5f; typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply { setColor(Color.parseColor("#10B981")); cornerRadius = dp(10).toFloat() }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setOnClickListener {
                val uri = selectedFileUri
                if (uri == null) {
                    toast("Pehle Step 1 mein file select karein")
                    return@setOnClickListener
                }
                if (activeToolId == "addsong" && selectedSecondAudioUri == null) {
                    toast("Step 2 mein song/audio select karein")
                    return@setOnClickListener
                }
                executeNativeFFmpegTool(
                    uri = uri,
                    toolId = activeToolId ?: "",
                    p1 = optInput1?.text?.toString()?.trim() ?: "",
                    p2 = optInput2?.text?.toString()?.trim() ?: "",
                    statusTxt = statusTxt,
                    openOutBtn = openOutBtn
                )
            }
        }

        wsCard.addView(statusTxt)
        wsCard.addView(runBtn)
        wsCard.addView(openOutBtn)
        contentContainer.addView(wsCard)
    }

    private fun findExtractedFFmpegBinary(): File? {
        val candidates = listOf(
            File(filesDir, "youtubedl-android/packages/ffmpeg/usr/bin/ffmpeg"),
            File(filesDir, "youtubedl-android/ffmpeg/ffmpeg"),
            File(applicationInfo.nativeLibraryDir, "libffmpeg.so")
        )
        return candidates.firstOrNull { it.exists() }
    }

    private fun executeNativeFFmpegTool(
        uri: Uri,
        toolId: String,
        p1: String,
        p2: String,
        statusTxt: TextView,
        openOutBtn: Button
    ) {
        if (isBusy) {
            toast("Ek process pehle se chal raha hai...")
            return
        }
        isBusy = true
        openOutBtn.visibility = View.GONE
        statusTxt.setTextColor(Color.parseColor("#38BDF8"))
        statusTxt.text = "⏳ Processing on device..."
        showProgressNotification("Solvrik Studio", "Processing $activeToolTitle...", 50)

        executor.execute {
            try {
                if (!engineReady) {
                    YoutubeDL.getInstance().init(applicationContext)
                    FFmpeg.getInstance().init(applicationContext)
                    engineReady = true
                }

                val ffmpegBin = findExtractedFFmpegBinary() ?: throw Exception("FFmpeg engine not initialized yet")
                ffmpegBin.setExecutable(true)

                val in1 = copyUriToCache(uri, "in1")
                val in2 = if (toolId == "addsong" && selectedSecondAudioUri != null) {
                    copyUriToCache(selectedSecondAudioUri!!, "in2")
                } else null

                val ts = System.currentTimeMillis() / 1000
                val outDir = getOutputDir()

                val (outFile, args) = when (toolId) {
                    "v2mp3" -> File(outDir, "Solvrik_Audio_$ts.mp3") to listOf("-y", "-i", in1.absolutePath, "-vn", "-ab", "192k")
                    "trim" -> {
                        val s = p1.ifBlank { "0" }; val e = p2.ifBlank { "15" }
                        File(outDir, "Solvrik_Trim_$ts.mp4") to listOf("-y", "-ss", s, "-to", e, "-i", in1.absolutePath, "-c", "copy")
                    }
                    "compress" -> File(outDir, "Solvrik_Compressed_$ts.mp4") to listOf("-y", "-i", in1.absolutePath, "-vf", "scale=-2:720", "-c:v", "mpeg4", "-q:v", "8", "-c:a", "aac")
                    "mute" -> File(outDir, "Solvrik_Muted_$ts.mp4") to listOf("-y", "-i", in1.absolutePath, "-an", "-c:v", "copy")
                    "v2gif" -> File(outDir, "Solvrik_Gif_$ts.gif") to listOf("-y", "-t", "10", "-i", in1.absolutePath, "-vf", "fps=10,scale=360:-1:flags=lanczos")
                    "convert" -> {
                        val ext = if (p1.equals("mkv", true)) "mkv" else "mp4"
                        File(outDir, "Solvrik_Converted_$ts.$ext") to listOf("-y", "-i", in1.absolutePath, "-c", "copy")
                    }
                    "ratio" -> {
                        val crop = when (p1) {
                            "1:1" -> "crop=min(iw\\,ih):min(iw\\,ih)"
                            "16:9" -> "crop=iw:iw*9/16"
                            else -> "crop=ih*9/16:ih"
                        }
                        File(outDir, "Solvrik_Crop_$ts.mp4") to listOf("-y", "-i", in1.absolutePath, "-vf", crop, "-c:a", "copy")
                    }
                    "vspeed" -> {
                        val pts = when (p1) { "2.0" -> "0.5*PTS"; "0.5" -> "2.0*PTS"; else -> "0.67*PTS" }
                        File(outDir, "Solvrik_Speed_$ts.mp4") to listOf("-y", "-i", in1.absolutePath, "-filter:v", "setpts=$pts", "-an")
                    }
                    "addsong" -> File(outDir, "Solvrik_WithSong_$ts.mp4") to listOf("-y", "-i", in1.absolutePath, "-i", in2!!.absolutePath, "-map", "0:v:0", "-map", "1:a:0", "-c:v", "copy", "-shortest")
                    "thumb" -> File(outDir, "Solvrik_Frame_$ts.jpg") to listOf("-y", "-i", in1.absolutePath, "-ss", "00:00:01", "-vframes", "1")
                    "a2voice" -> File(outDir, "Solvrik_Voice_$ts.ogg") to listOf("-y", "-i", in1.absolutePath, "-c:a", "libopus", "-b:a", "64k")
                    "voice2mp3" -> File(outDir, "Solvrik_MP3_$ts.mp3") to listOf("-y", "-i", in1.absolutePath, "-ab", "192k")
                    "lofi" -> File(outDir, "Solvrik_LoFi_$ts.mp3") to listOf("-y", "-i", in1.absolutePath, "-af", "asetrate=44100*0.85,aresample=44100,aecho=0.8:0.88:60:0.4")
                    "aspeed" -> {
                        val spd = p1.toDoubleOrNull()?.coerceIn(0.5, 2.0) ?: 1.5
                        File(outDir, "Solvrik_FastAudio_$ts.mp3") to listOf("-y", "-i", in1.absolutePath, "-af", "atempo=$spd")
                    }
                    "boost" -> File(outDir, "Solvrik_Boosted_$ts.mp3") to listOf("-y", "-i", in1.absolutePath, "-af", "volume=2.0")
                    "mp3tag" -> {
                        val title = p1.ifBlank { "Solvrik Track" }
                        val artist = p2.ifBlank { "Solvrik Media" }
                        File(outDir, "Solvrik_Tagged_$ts.mp3") to listOf("-y", "-i", in1.absolutePath, "-c", "copy", "-metadata", "title=$title", "-metadata", "artist=$artist")
                    }
                    else -> File(outDir, "Solvrik_Out_$ts.mp4") to listOf("-y", "-i", in1.absolutePath)
                }

                val cmdList = mutableListOf(ffmpegBin.absolutePath)
                cmdList.addAll(args)
                cmdList.add(outFile.absolutePath)

                val pb = ProcessBuilder(cmdList)
                val libDirs = listOf(
                    File(filesDir, "youtubedl-android/packages/ffmpeg/usr/lib").absolutePath,
                    applicationInfo.nativeLibraryDir
                ).joinToString(":")
                pb.environment()["LD_LIBRARY_PATH"] = libDirs
                pb.redirectErrorStream(true)
                val proc = pb.start()
                val logOut = proc.inputStream.bufferedReader().readText()
                val exit = proc.waitFor()
                in1.delete()
                in2?.delete()

                val ok = exit == 0 && outFile.exists()
                if (ok) scanMediaFile(outFile)

                mainHandler.post {
                    isBusy = false
                    if (ok) {
                        statusTxt.setTextColor(Color.parseColor("#10B981"))
                        statusTxt.text = "✅ Saved: ${outFile.name}"
                        showDoneNotification("Studio Complete", outFile.name)
                        openOutBtn.visibility = View.VISIBLE
                        openOutBtn.text = "▶️ Open ${outFile.name}"
                        openOutBtn.setOnClickListener { openSavedFile(outFile) }
                    } else {
                        statusTxt.setTextColor(Color.parseColor("#EF4444"))
                        statusTxt.text = "❌ Error ($exit): ${logOut.takeLast(120)}"
                        clearNotification()
                    }
                }
            } catch (e: Exception) {
                mainHandler.post {
                    isBusy = false
                    statusTxt.setTextColor(Color.parseColor("#EF4444"))
                    statusTxt.text = "❌ Error: ${e.message}"
                    clearNotification()
                }
            }
        }
    }

    // ==================== TAB 3: SAVED FILES ====================
    private fun showSavedTab() {
        highlightTab(savedTabBtn)
        contentContainer.removeAllViews()
        contentContainer.addView(sectionHeading("SAVED FILES (DOWNLOADS/${getCustomFolderName().uppercase()})"))

        val files = getOutputDir().listFiles()?.sortedByDescending { it.lastModified() } ?: emptyList()
        if (files.isEmpty()) {
            contentContainer.addView(infoCard("No Files Yet", "Downloaded ya Studio mein banayi gayi files yahan dikhengi."))
            return
        }

        for (file in files) {
            val sizeMb = String.format("%.2f MB", file.length() / (1024.0 * 1024.0))
            val ico = when {
                file.name.endsWith(".mp3", true) || file.name.endsWith(".m4a", true) || file.name.endsWith(".ogg", true) -> "🎵"
                file.name.endsWith(".jpg", true) || file.name.endsWith(".gif", true) -> "🖼️"
                else -> "🎬"
            }
            contentContainer.addView(toolRow(ico, file.name, "Size: $sizeMb • Tap to Open") { openSavedFile(file) })
        }
    }

    // ==================== TAB 4: MENU ====================
    private fun showMenuTab() {
        highlightTab(menuTabBtn)
        contentContainer.removeAllViews()
        contentContainer.addView(infoCard("🔒 Solvrik Media v1.3", "Mini-App Style Workspaces • Persistent Downloads • Auto System Theme."))

        contentContainer.addView(sectionHeading("SETTINGS & ENGINE"))
        contentContainer.addView(toolRow("📁", "Custom Save Folder", "Current: Downloads/${getCustomFolderName()}") {
            val input = EditText(this).apply { setText(getCustomFolderName()) }
            AlertDialog.Builder(this).setTitle("📁 Set Save Folder Name").setView(input)
                .setPositiveButton("Save") { _, _ ->
                    val name = input.text.toString().replace(Regex("[^a-zA-Z0-9_-]"), "").ifBlank { "SolvrikMedia" }
                    getSharedPreferences("solvrik_prefs", MODE_PRIVATE).edit().putString("save_folder", name).apply()
                    toast("Folder updated: Downloads/$name")
                    showMenuTab()
                }.setNegativeButton("Cancel", null).show()
        })
        contentContainer.addView(toolRow("🔄", "Update Download Engine", "YouTube error aaye toh latest engine update karein") {
            toast("Updating engine...")
            executor.execute {
                try {
                    YoutubeDL.getInstance().updateYoutubeDL(applicationContext, YoutubeDL.UpdateChannel.NIGHTLY)
                    mainHandler.post { toast("✅ Engine Updated!") }
                } catch (e: Exception) {
                    mainHandler.post { toast("❌ Update failed: ${e.message}") }
                }
            }
        })

        contentContainer.addView(sectionHeading("SUPPORT & OFFICIAL LINKS"))
        contentContainer.addView(toolRow("💬", "Support Desk", "@SolvrikSupportBot") { openTelegram("SolvrikSupportBot") })
        contentContainer.addView(toolRow("📢", "Official Channel", "@SolvrikHQ") { openTelegram("SolvrikHQ") })
        contentContainer.addView(toolRow("🌐", "Solvrik Web", "solvrikhq.github.io") { openUrl("https://solvrikhq.github.io/") })
    }

    private fun showNotificationsDialog() {
        toast("Checking updates...")
        executor.execute {
            try {
                val conn = URL("https://solvrikhq.github.io/store.json?t=${System.currentTimeMillis()}").openConnection() as HttpURLConnection
                conn.connectTimeout = 6000
                val json = JSONObject(conn.inputStream.bufferedReader().readText())
                val ann = json.optString("announcement", "Sabhi tools up-to-date hain!")
                mainHandler.post {
                    AlertDialog.Builder(this)
                        .setTitle("🔔 Solvrik Notifications")
                        .setMessage("• $ann\n\n• Solvrik Media v1.3.0: Dedicated Tool Workspaces + Fixed YouTube Engine active.")
                        .setPositiveButton("OK", null)
                        .show()
                }
            } catch (_: Exception) {
                mainHandler.post { toast("Notifications load nahi ho payi") }
            }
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
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title).setContentText(text)
            .setOngoing(true).setOnlyAlertOnce(true)
            .setProgress(100, progress, progress == 0)
        nm.notify(notifId, builder.build())
    }

    private fun showDoneNotification(title: String, text: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val builder = NotificationCompat.Builder(this, notifChannelId)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title).setContentText(text).setAutoCancel(true)
        nm.notify(notifId, builder.build())
    }

    private fun clearNotification() {
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(notifId)
    }

    private fun getCustomFolderName(): String =
        getSharedPreferences("solvrik_prefs", MODE_PRIVATE).getString("save_folder", "SolvrikMedia") ?: "SolvrikMedia"

    private fun getOutputDir(): File {
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), getCustomFolderName())
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun scanMediaFile(file: File) {
        MediaScannerConnection.scanFile(this, arrayOf(file.absolutePath), null, null)
    }

    private fun openSavedFile(file: File) {
        try {
            val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
            val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase()) ?: "*/*"
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "Open with"))
        } catch (e: Exception) {
            toast("File open nahi ho payi: ${e.message}")
        }
    }

    private fun copyUriToCache(uri: Uri, prefix: String): File {
        val temp = File(cacheDir, "${prefix}_${System.currentTimeMillis()}.tmp")
        contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(temp).use { output -> input.copyTo(output) }
        }
        return temp
    }

    private fun toolRow(icon: String, title: String, sub: String, onClick: () -> Unit): View {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = cardDrawable(cCard, cStroke)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
            addView(TextView(this@MainActivity).apply { text = icon; textSize = 20f; gravity = Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(dp(38), dp(38)) })
            val col = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(10) }
            }
            col.addView(TextView(this@MainActivity).apply { text = title; setTextColor(cText); textSize = 14f; typeface = Typeface.DEFAULT_BOLD })
            col.addView(TextView(this@MainActivity).apply { text = sub; setTextColor(cMuted); textSize = 11.5f })
            addView(col)
            addView(TextView(this@MainActivity).apply { text = "›"; setTextColor(Color.parseColor("#10B981")); textSize = 20f; typeface = Typeface.DEFAULT_BOLD })
            setOnClickListener { onClick() }
        }
    }

    private fun infoCard(title: String, desc: String): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = cardDrawable(cCard, cStroke)
        setPadding(dp(14), dp(12), dp(14), dp(12))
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

    private fun openUrl(url: String) {
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: Exception) {}
    }

    private fun toast(msg: String) { Toast.makeText(this, msg, Toast.LENGTH_SHORT).show() }
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
