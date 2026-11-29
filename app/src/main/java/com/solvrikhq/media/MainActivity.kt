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
    private lateinit var filePicker: ActivityResultLauncher<String>

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var engineReady = false
    private var isBusy = false
    private val dlProcessId = "solvrik_dl_task"
    private val notifChannelId = "solvrik_media_channel"
    private val notifId = 2026

    // System Theme Colors
    private var cBg = 0
    private var cSurface = 0
    private var cCard = 0
    private var cInput = 0
    private var cStroke = 0
    private var cText = 0
    private var cMuted = 0
    private var cTabActiveBg = 0

    // Studio Pending Params
    private var pendingToolId = ""
    private var pendingTrimStart = "0"
    private var pendingTrimEnd = "15"
    private var pendingParam1 = ""
    private var pendingParam2 = ""
    private var pendingFirstFileUri: Uri? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        filePicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            if (uri != null && pendingToolId.isNotBlank()) {
                if (pendingToolId == "addsong_step1") {
                    pendingFirstFileUri = uri
                    pendingToolId = "addsong_step2"
                    toast("Ab Audio / Song file select karein")
                    filePicker.launch("audio/*")
                } else {
                    runStudioTool(uri, pendingToolId)
                }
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
                mainHandler.post { engineBadge.text = "Updating engine..." }
                try {
                    YoutubeDL.getInstance().updateYoutubeDL(applicationContext, YoutubeDL.UpdateChannel.NIGHTLY)
                } catch (_: Exception) {
                }
                mainHandler.post { engineBadge.text = "v1.2 • Engine Ready" }
            } catch (_: Exception) {
                engineReady = false
                mainHandler.post { engineBadge.text = "Engine Init Failed" }
            }
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(cBg)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        // Top Header with Bell Icon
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
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(12)
            }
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

        // Scrollable Body
        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            setPadding(dp(14), dp(12), dp(14), dp(16))
        }
        contentContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        scroll.addView(contentContainer)
        root.addView(scroll)

        // Bottom 4-Tab Bar
        val bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(cSurface)
            setPadding(dp(6), dp(8), dp(6), dp(10))
        }
        dlTabBtn = makeBottomTab("📥 Save") { showDownloaderTab() }
        studioTabBtn = makeBottomTab("🎛️ Studio") { showStudioTab() }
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
            cBg = Color.parseColor("#050811")
            cSurface = Color.parseColor("#090F1C")
            cCard = Color.parseColor("#121C33")
            cInput = Color.parseColor("#090F1C")
            cStroke = Color.parseColor("#1E293B")
            cText = Color.parseColor("#F8FAFC")
            cMuted = Color.parseColor("#94A3B8")
            cTabActiveBg = Color.parseColor("#0D2E25")
        } else {
            cBg = Color.parseColor("#F1F5F9")
            cSurface = Color.parseColor("#FFFFFF")
            cCard = Color.parseColor("#FFFFFF")
            cInput = Color.parseColor("#F8FAFC")
            cStroke = Color.parseColor("#CBD5E1")
            cText = Color.parseColor("#0F172A")
            cMuted = Color.parseColor("#475569")
            cTabActiveBg = Color.parseColor("#D1FAE5")
        }
    }

    // ==================== TAB 1: FETCH + QUALITY PICKER DOWNLOADER ====================
    private fun showDownloaderTab() {
        highlightTab(dlTabBtn)
        contentContainer.removeAllViews()

        contentContainer.addView(sectionHeading("SOLVRIK LINK DOWNLOADER"))

        val dlCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardDrawable(cCard, Color.parseColor("#10B981"))
            setPadding(dp(16), dp(16), dp(16), dp(16))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }

        dlCard.addView(TextView(this).apply {
            text = "YouTube, Shorts, Reels & Video Saver"
            setTextColor(cText)
            textSize = 15.5f
            typeface = Typeface.DEFAULT_BOLD
        })
        dlCard.addView(TextView(this).apply {
            text = "Folder: Downloads/${getCustomFolderName()} (Menu mein change kar sakte hain)"
            setTextColor(cMuted)
            textSize = 11.5f
            setPadding(0, dp(4), 0, dp(10))
        })

        val urlInput = EditText(this).apply {
            hint = "Paste YouTube / Shorts / Reels link here..."
            setHintTextColor(cMuted)
            setTextColor(cText)
            textSize = 13.5f
            background = cardDrawable(cInput, cStroke)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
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
            setTextColor(Color.parseColor("#2563EB"))
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            background = cardDrawable(cInput, cStroke)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
            setOnClickListener {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val clip = cm.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
                if (clip.isNotBlank()) urlInput.setText(clip) else toast("Clipboard khali hai")
            }
        }
        val fetchBtn = Button(this).apply {
            text = "🔍 Fetch Quality"
            setTextColor(Color.WHITE)
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#2563EB"))
                cornerRadius = dp(10).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f).apply { marginStart = dp(6) }
        }
        topBtns.addView(pasteBtn)
        topBtns.addView(fetchBtn)
        dlCard.addView(topBtns)

        // Result & Quality Picker Container
        val resultBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(0, dp(6), 0, dp(6))
        }
        dlCard.addView(resultBox)

        val progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(8)).apply { bottomMargin = dp(8) }
        }
        val statusText = TextView(this).apply {
            text = "Link paste karke 'Fetch Quality' dabayein"
            setTextColor(Color.parseColor("#10B981"))
            textSize = 12f
            setPadding(0, dp(2), 0, dp(8))
        }
        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            visibility = View.GONE
        }
        val cancelBtn = Button(this).apply {
            text = "✖ Cancel"
            setTextColor(Color.WHITE)
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#EF4444"))
                cornerRadius = dp(9).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                YoutubeDL.getInstance().destroyProcessById(dlProcessId)
                isBusy = false
                progressBar.visibility = View.GONE
                actionRow.visibility = View.GONE
                statusText.text = "Download cancelled"
                clearNotification()
            }
        }
        val openDownloadedBtn = Button(this).apply {
            text = "▶️ Open File"
            setTextColor(Color.WHITE)
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            visibility = View.GONE
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#10B981"))
                cornerRadius = dp(9).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(6)
            }
        }
        actionRow.addView(cancelBtn)

        dlCard.addView(progressBar)
        dlCard.addView(statusText)
        dlCard.addView(actionRow)
        dlCard.addView(openDownloadedBtn)
        contentContainer.addView(dlCard)

        fetchBtn.setOnClickListener {
            val link = urlInput.text.toString().trim()
            if (link.isBlank() || !link.startsWith("http")) {
                toast("Pehle sahi link paste karein")
                return@setOnClickListener
            }
            fetchVideoInfo(link, resultBox, progressBar, statusText, actionRow, openDownloadedBtn)
        }
    }

    private fun fetchVideoInfo(
        url: String,
        resultBox: LinearLayout,
        progressBar: ProgressBar,
        statusText: TextView,
        actionRow: LinearLayout,
        openBtn: Button
    ) {
        if (isBusy) {
            toast("Ek task pehle se chal raha hai — Cancel button use karein")
            return
        }
        isBusy = true
        resultBox.removeAllViews()
        resultBox.visibility = View.GONE
        openBtn.visibility = View.GONE
        statusText.setTextColor(Color.parseColor("#2563EB"))
        statusText.text = "🔍 Fetching video details & qualities..."

        executor.execute {
            try {
                if (!engineReady) {
                    YoutubeDL.getInstance().init(applicationContext)
                    FFmpeg.getInstance().init(applicationContext)
                    engineReady = true
                }
                val infoReq = YoutubeDLRequest(url)
                infoReq.addOption("--no-playlist")
                infoReq.addOption("--extractor-args", "youtube:player_client=android_vr,android,web")
                val info = YoutubeDL.getInstance().getInfo(infoReq)
                val title = info.title ?: "Video"
                val durSec = info.duration
                val durStr = if (durSec > 0) "${durSec / 60}m ${durSec % 60}s" else "Ready"

                mainHandler.post {
                    isBusy = false
                    statusText.setTextColor(Color.parseColor("#10B981"))
                    statusText.text = "✅ Found! Neeche se quality choose karein:"
                    resultBox.visibility = View.VISIBLE
                    resultBox.addView(TextView(this).apply {
                        text = "🎬 $title ($durStr)"
                        setTextColor(cText)
                        textSize = 13.5f
                        typeface = Typeface.DEFAULT_BOLD
                        setPadding(0, dp(4), 0, dp(8))
                    })

                    val qualities = listOf(
                        Triple("🎬 1080p HD (MP4)", "bestvideo[height<=1080][ext=mp4]+bestaudio[ext=m4a]/best[height<=1080][ext=mp4]/best", false),
                        Triple("🎬 720p HD (MP4)", "bestvideo[height<=720][ext=mp4]+bestaudio[ext=m4a]/best[height<=720][ext=mp4]/best", false),
                        Triple("🎬 480p SD (MP4)", "best[height<=480][ext=mp4]/best[height<=480]/best", false),
                        Triple("🎬 360p Fast (MP4)", "best[height<=360][ext=mp4]/best[height<=360]/best", false),
                        Triple("🎵 Best Audio (MP3)", "mp3", true),
                        Triple("🎧 Best Audio (M4A)", "m4a", true)
                    )

                    for ((label, fmt, isAudio) in qualities) {
                        resultBox.addView(Button(this).apply {
                            text = label
                            setTextColor(Color.WHITE)
                            textSize = 12f
                            typeface = Typeface.DEFAULT_BOLD
                            background = GradientDrawable().apply {
                                setColor(if (isAudio) Color.parseColor("#10B981") else Color.parseColor("#2563EB"))
                                cornerRadius = dp(9).toFloat()
                            }
                            layoutParams = LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT
                            ).apply { bottomMargin = dp(6) }
                            setOnClickListener {
                                startQualityDownload(url, fmt, isAudio, progressBar, statusText, actionRow, openBtn)
                            }
                        })
                    }
                }
            } catch (e: Exception) {
                mainHandler.post {
                    isBusy = false
                    statusText.setTextColor(Color.parseColor("#EF4444"))
                    statusText.text = "❌ Fetch failed: ${e.message?.take(120) ?: "Try Update Engine in Menu"}"
                }
            }
        }
    }

    private fun startQualityDownload(
        url: String,
        formatCode: String,
        isAudio: Boolean,
        progressBar: ProgressBar,
        statusText: TextView,
        actionRow: LinearLayout,
        openBtn: Button
    ) {
        if (isBusy) {
            toast("Ek task pehle se chal raha hai...")
            return
        }
        isBusy = true
        openBtn.visibility = View.GONE
        progressBar.visibility = View.VISIBLE
        progressBar.progress = 0
        actionRow.visibility = View.VISIBLE
        statusText.setTextColor(Color.parseColor("#2563EB"))
        statusText.text = "Starting download..."
        showProgressNotification("Solvrik Media", "Starting download...", 0)

        executor.execute {
            try {
                val outDir = getOutputDir()
                val beforeFiles = outDir.listFiles()?.map { it.name }?.toSet() ?: emptySet()

                val request = YoutubeDLRequest(url)
                request.addOption("--no-playlist")
                request.addOption("--extractor-args", "youtube:player_client=android_vr,android,web")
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
                    showProgressNotification("Downloading Media", "$p% (ETA: ${eta}s)", p)
                    mainHandler.post {
                        progressBar.progress = p
                        statusText.text = "Downloading... $p% (ETA: ${eta}s)"
                    }
                }

                val newFile = outDir.listFiles()?.firstOrNull { it.name !in beforeFiles }
                    ?: outDir.listFiles()?.maxByOrNull { it.lastModified() }

                if (newFile != null) scanMediaFile(newFile)

                mainHandler.post {
                    isBusy = false
                    progressBar.progress = 100
                    actionRow.visibility = View.GONE
                    statusText.setTextColor(Color.parseColor("#10B981"))
                    statusText.text = "✅ Saved in Downloads/${getCustomFolderName()}!"
                    showDoneNotification("Download Complete", newFile?.name ?: "Saved in Downloads/${getCustomFolderName()}")
                    if (newFile != null) {
                        openBtn.visibility = View.VISIBLE
                        openBtn.text = "▶️ Open ${newFile.name.take(28)}"
                        openBtn.setOnClickListener { openSavedFile(newFile) }
                    }
                }
            } catch (e: Exception) {
                mainHandler.post {
                    isBusy = false
                    progressBar.visibility = View.GONE
                    actionRow.visibility = View.GONE
                    statusText.setTextColor(Color.parseColor("#EF4444"))
                    statusText.text = "❌ Error: ${e.message?.take(120) ?: "Failed"}"
                    clearNotification()
                }
            }
        }
    }

    // ==================== TAB 2: ALL 17 VIDEO & AUDIO STUDIO TOOLS ====================
    private fun showStudioTab() {
        highlightTab(studioTabBtn)
        contentContainer.removeAllViews()

        contentContainer.addView(sectionHeading("VIDEO STUDIO (11 ON-DEVICE TOOLS)"))
        contentContainer.addView(toolRow("🎵", "Video → MP3", "Kisi bhi video se HD MP3 audio nikalein") { pickFileForTool("v2mp3", "video/*") })
        contentContainer.addView(toolRow("✂️", "Trim / Cutter", "Start–End seconds dekar video cut karein") { askTrimRangeAndPick() })
        contentContainer.addView(toolRow("📦", "Compress Video", "Video ka size (MB) kam karein") { pickFileForTool("compress", "video/*") })
        contentContainer.addView(toolRow("🔇", "Mute Video", "Video se background sound hatayein") { pickFileForTool("mute", "video/*") })
        contentContainer.addView(toolRow("🎞️", "Video → GIF", "Video clip ko animated GIF banayein") { pickFileForTool("v2gif", "video/*") })
        contentContainer.addView(toolRow("🔄", "Format Converter", "Video ko MP4 ya MKV format mein badlein") { askFormatAndPick() })
        contentContainer.addView(toolRow("📐", "Crop Video as Ratio", "9:16 Reels, 1:1 Square, ya 16:9 YouTube") { askRatioAndPick() })
        contentContainer.addView(toolRow("✂️", "Auto Crop Video", "Video ko clean 1:1 square center crop karein") {
            pendingParam1 = "1:1"
            pickFileForTool("ratio", "video/*")
        })
        contentContainer.addView(toolRow("⚡", "Video Speed", "Video ko 1.5x Fast ya 0.5x Slow-Mo karein") { askVideoSpeedAndPick() })
        contentContainer.addView(toolRow("🎶", "Add Song to Video", "Video mein apna pasandida song lagayein") {
            toast("Step 1: Video file select karein")
            pickFileForTool("addsong_step1", "video/*")
        })
        contentContainer.addView(toolRow("🖼️", "Extract HD Frame", "Video ka HD photo/thumbnail save karein") { pickFileForTool("thumb", "video/*") })

        contentContainer.addView(sectionHeading("AUDIO STUDIO (6 ON-DEVICE TOOLS)"))
        contentContainer.addView(toolRow("🎙️", "Audio → Voice Note", "MP3/Audio ko Telegram/WhatsApp OGG Voice banayein") { pickFileForTool("a2voice", "audio/*") })
        contentContainer.addView(toolRow("🎵", "Voice Note → MP3", "OGG/Voice Note ko standard MP3 banayein") { pickFileForTool("voice2mp3", "audio/*") })
        contentContainer.addView(toolRow("🎧", "Slowed + Reverb (Lo-Fi)", "Song ko Lo-Fi slowed + echo banayein") { pickFileForTool("lofi", "audio/*") })
        contentContainer.addView(toolRow("⚡", "Audio Speed (1.5x)", "Audio/lecture ki speed 1.5x fast karein") { pickFileForTool("aspeed", "audio/*") })
        contentContainer.addView(toolRow("🔊", "Volume Booster (+200%)", "Low audio/song ki awaaz double karein") { pickFileForTool("boost", "audio/*") })
        contentContainer.addView(toolRow("🏷️", "MP3 Tag Editor", "Song ka Title aur Artist name edit karein") { askMp3TagsAndPick() })
    }

    private fun pickFileForTool(toolId: String, mime: String) {
        if (isBusy) {
            toast("Ek process pehle se chal raha hai...")
            return
        }
        pendingToolId = toolId
        filePicker.launch(mime)
    }

    private fun askTrimRangeAndPick() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(10), dp(18), dp(4)) }
        val s = EditText(this).apply { hint = "Start sec (e.g. 0)"; setText("0"); inputType = InputType.TYPE_CLASS_NUMBER }
        val e = EditText(this).apply { hint = "End sec (e.g. 15)"; setText("15"); inputType = InputType.TYPE_CLASS_NUMBER }
        box.addView(s); box.addView(e)
        AlertDialog.Builder(this).setTitle("✂️ Trim Video (Seconds)").setView(box)
            .setPositiveButton("Select Video") { _, _ ->
                pendingTrimStart = s.text.toString().ifBlank { "0" }
                pendingTrimEnd = e.text.toString().ifBlank { "15" }
                pickFileForTool("trim", "video/*")
            }.setNegativeButton("Cancel", null).show()
    }

    private fun askRatioAndPick() {
        val options = arrayOf("9:16 (Reels / Shorts)", "1:1 (Square)", "16:9 (YouTube)")
        AlertDialog.Builder(this).setTitle("📐 Select Aspect Ratio")
            .setItems(options) { _, which ->
                pendingParam1 = when (which) { 0 -> "9:16"; 1 -> "1:1"; else -> "16:9" }
                pickFileForTool("ratio", "video/*")
            }.show()
    }

    private fun askFormatAndPick() {
        val options = arrayOf("Convert to MP4", "Convert to MKV")
        AlertDialog.Builder(this).setTitle("🔄 Select Output Format")
            .setItems(options) { _, which ->
                pendingParam1 = if (which == 0) "mp4" else "mkv"
                pickFileForTool("convert", "video/*")
            }.show()
    }

    private fun askVideoSpeedAndPick() {
        val options = arrayOf("1.5x Fast", "2.0x Super Fast", "0.5x Slow-Mo")
        AlertDialog.Builder(this).setTitle("⚡ Select Video Speed")
            .setItems(options) { _, which ->
                pendingParam1 = when (which) { 0 -> "1.5"; 1 -> "2.0"; else -> "0.5" }
                pickFileForTool("vspeed", "video/*")
            }.show()
    }

    private fun askMp3TagsAndPick() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(10), dp(18), dp(4)) }
        val t = EditText(this).apply { hint = "Song Title" }
        val a = EditText(this).apply { hint = "Artist Name" }
        box.addView(t); box.addView(a)
        AlertDialog.Builder(this).setTitle("🏷️ MP3 Tag Editor").setView(box)
            .setPositiveButton("Select MP3") { _, _ ->
                pendingParam1 = t.text.toString().ifBlank { "Solvrik Track" }
                pendingParam2 = a.text.toString().ifBlank { "Solvrik Media" }
                pickFileForTool("mp3tag", "audio/*")
            }.setNegativeButton("Cancel", null).show()
    }

    private fun runStudioTool(uri: Uri, toolId: String) {
        isBusy = true
        toast("Processing started...")
        showProgressNotification("Solvrik Studio", "Processing media...", 50)

        executor.execute {
            try {
                val inputFile = copyUriToCache(uri, "in1")
                val ts = System.currentTimeMillis() / 1000
                val outDir = getOutputDir()
                val ffmpegBin = File(applicationInfo.nativeLibraryDir, "libffmpeg.so")
                if (!ffmpegBin.exists()) throw Exception("Media engine binary not found")

                var secondFile: File? = null
                val (outFile, args) = when (toolId) {
                    "v2mp3" -> File(outDir, "Solvrik_Audio_$ts.mp3") to listOf("-y", "-i", inputFile.absolutePath, "-vn", "-ab", "192k")
                    "trim" -> File(outDir, "Solvrik_Trim_$ts.mp4") to listOf("-y", "-ss", pendingTrimStart, "-to", pendingTrimEnd, "-i", inputFile.absolutePath, "-c", "copy")
                    "compress" -> File(outDir, "Solvrik_Compressed_$ts.mp4") to listOf("-y", "-i", inputFile.absolutePath, "-vf", "scale=-2:720", "-c:v", "mpeg4", "-q:v", "8", "-c:a", "aac")
                    "mute" -> File(outDir, "Solvrik_Muted_$ts.mp4") to listOf("-y", "-i", inputFile.absolutePath, "-an", "-c:v", "copy")
                    "v2gif" -> File(outDir, "Solvrik_Gif_$ts.gif") to listOf("-y", "-t", "10", "-i", inputFile.absolutePath, "-vf", "fps=10,scale=360:-1:flags=lanczos")
                    "convert" -> File(outDir, "Solvrik_Converted_$ts.$pendingParam1") to listOf("-y", "-i", inputFile.absolutePath, "-c", "copy")
                    "ratio" -> {
                        val cropFilter = when (pendingParam1) {
                            "9:16" -> "crop=ih*9/16:ih"
                            "1:1" -> "crop=min(iw\\,ih):min(iw\\,ih)"
                            else -> "crop=iw:iw*9/16"
                        }
                        File(outDir, "Solvrik_Crop_$ts.mp4") to listOf("-y", "-i", inputFile.absolutePath, "-vf", cropFilter, "-c:a", "copy")
                    }
                    "vspeed" -> {
                        val pts = when (pendingParam1) { "1.5" -> "0.67*PTS"; "2.0" -> "0.5*PTS"; else -> "2.0*PTS" }
                        File(outDir, "Solvrik_Speed_$ts.mp4") to listOf("-y", "-i", inputFile.absolutePath, "-filter:v", "setpts=$pts", "-an")
                    }
                    "addsong_step2" -> {
                        val vidUri = pendingFirstFileUri ?: throw Exception("Video file missing")
                        secondFile = copyUriToCache(vidUri, "vid")
                        File(outDir, "Solvrik_WithSong_$ts.mp4") to listOf("-y", "-i", secondFile.absolutePath, "-i", inputFile.absolutePath, "-map", "0:v:0", "-map", "1:a:0", "-c:v", "copy", "-shortest")
                    }
                    "thumb" -> File(outDir, "Solvrik_Frame_$ts.jpg") to listOf("-y", "-i", inputFile.absolutePath, "-ss", "00:00:01", "-vframes", "1")
                    "a2voice" -> File(outDir, "Solvrik_Voice_$ts.ogg") to listOf("-y", "-i", inputFile.absolutePath, "-c:a", "libopus", "-b:a", "64k")
                    "voice2mp3" -> File(outDir, "Solvrik_MP3_$ts.mp3") to listOf("-y", "-i", inputFile.absolutePath, "-ab", "192k")
                    "lofi" -> File(outDir, "Solvrik_LoFi_$ts.mp3") to listOf("-y", "-i", inputFile.absolutePath, "-af", "asetrate=44100*0.85,aresample=44100,aecho=0.8:0.88:60:0.4")
                    "aspeed" -> File(outDir, "Solvrik_FastAudio_$ts.mp3") to listOf("-y", "-i", inputFile.absolutePath, "-af", "atempo=1.5")
                    "boost" -> File(outDir, "Solvrik_Boosted_$ts.mp3") to listOf("-y", "-i", inputFile.absolutePath, "-af", "volume=2.0")
                    "mp3tag" -> File(outDir, "Solvrik_Tagged_$ts.mp3") to listOf("-y", "-i", inputFile.absolutePath, "-c", "copy", "-metadata", "title=$pendingParam1", "-metadata", "artist=$pendingParam2")
                    else -> File(outDir, "Solvrik_Out_$ts.mp4") to listOf("-y", "-i", inputFile.absolutePath)
                }

                val cmd = mutableListOf(ffmpegBin.absolutePath)
                cmd.addAll(args)
                cmd.add(outFile.absolutePath)

                val pb = ProcessBuilder(cmd)
                pb.environment()["LD_LIBRARY_PATH"] = applicationInfo.nativeLibraryDir
                pb.redirectErrorStream(true)
                val proc = pb.start()
                proc.inputStream.bufferedReader().readText()
                val exit = proc.waitFor()
                inputFile.delete()
                secondFile?.delete()

                if (exit == 0 && outFile.exists()) scanMediaFile(outFile)

                mainHandler.post {
                    isBusy = false
                    if (exit == 0 && outFile.exists()) {
                        showDoneNotification("Studio Task Complete", outFile.name)
                        AlertDialog.Builder(this)
                            .setTitle("✅ Saved Successfully")
                            .setMessage("File: ${outFile.name}\nFolder: Downloads/${getCustomFolderName()}")
                            .setPositiveButton("▶️ Open File") { _, _ -> openSavedFile(outFile) }
                            .setNegativeButton("OK", null)
                            .show()
                    } else {
                        clearNotification()
                        toast("❌ Processing failed (code $exit)")
                    }
                }
            } catch (e: Exception) {
                mainHandler.post {
                    isBusy = false
                    clearNotification()
                    toast("❌ Error: ${e.message}")
                }
            }
        }
    }

    // ==================== TAB 3: SAVED FILES WITH DIRECT OPEN ====================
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
            contentContainer.addView(toolRow(ico, file.name, "Size: $sizeMb • Tap to Open") {
                openSavedFile(file)
            })
        }
    }

    // ==================== TAB 4: MENU, CUSTOM FOLDER & ENGINE ====================
    private fun showMenuTab() {
        highlightTab(menuTabBtn)
        contentContainer.removeAllViews()
        contentContainer.addView(infoCard("🔒 Solvrik Media v1.2", "17 On-Device Tools • Quality Picker • Background Progress • Auto System Theme."))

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

    // ==================== IN-APP NOTIFICATIONS DIALOG (BELL ICON) ====================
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
                        .setMessage("• $ann\n\n• Solvrik Media v1.2.0: 17 Tools + Quality Picker + Custom Save Folder active.")
                        .setPositiveButton("OK", null)
                        .show()
                }
            } catch (_: Exception) {
                mainHandler.post { toast("Notifications load nahi ho payi") }
            }
        }
    }

    // ==================== SYSTEM NOTIFICATIONS & FILE HELPERS ====================
    private fun setupNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(notifChannelId, "Solvrik Media Tasks", NotificationManager.IMPORTANCE_LOW)
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(ch)
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
            }
        }
    }

    private fun showProgressNotification(title: String, text: String, progress: Int) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val builder = NotificationCompat.Builder(this, notifChannelId)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, progress, progress == 0)
        nm.notify(notifId, builder.build())
    }

    private fun showDoneNotification(title: String, text: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val builder = NotificationCompat.Builder(this, notifChannelId)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
        nm.notify(notifId, builder.build())
    }

    private fun clearNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(notifId)
    }

    private fun getCustomFolderName(): String {
        return getSharedPreferences("solvrik_prefs", MODE_PRIVATE).getString("save_folder", "SolvrikMedia") ?: "SolvrikMedia"
    }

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
            val ext = file.extension.lowercase()
            val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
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

            addView(TextView(this@MainActivity).apply {
                text = icon
                textSize = 20f
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(dp(38), dp(38))
            })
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

    private fun infoCard(title: String, desc: String): View {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardDrawable(cCard, cStroke)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
            addView(TextView(this@MainActivity).apply { text = title; setTextColor(cText); textSize = 13.5f; typeface = Typeface.DEFAULT_BOLD })
            addView(TextView(this@MainActivity).apply { text = desc; setTextColor(cMuted); textSize = 11.5f; setPadding(0, dp(3), 0, 0) })
        }
    }

    private fun sectionHeading(label: String): TextView {
        return TextView(this).apply {
            text = label
            setTextColor(cMuted)
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(2), dp(8), 0, dp(8))
        }
    }

    private fun makeBottomTab(label: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { onClick() }
        }
    }

    private fun highlightTab(activeBtn: Button) {
        listOf(dlTabBtn, studioTabBtn, savedTabBtn, menuTabBtn).forEach { b ->
            val selected = (b == activeBtn)
            b.setTextColor(if (selected) Color.parseColor("#10B981") else cMuted)
            b.setBackgroundColor(if (selected) cTabActiveBg else Color.TRANSPARENT)
        }
    }

    private fun cardDrawable(bgColor: Int, strokeColor: Int): GradientDrawable {
        return GradientDrawable().apply {
            setColor(bgColor)
            setStroke(dp(1), strokeColor)
            cornerRadius = dp(14).toFloat()
        }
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
