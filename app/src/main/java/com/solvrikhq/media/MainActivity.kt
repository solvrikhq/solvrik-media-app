package com.solvrikhq.media

import android.app.AlertDialog
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var contentContainer: LinearLayout
    private lateinit var dlTabBtn: Button
    private lateinit var studioTabBtn: Button
    private lateinit var savedTabBtn: Button
    private lateinit var menuTabBtn: Button
    private lateinit var engineBadge: TextView

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var engineReady = false
    private var isBusy = false

    // Dynamic System Theme Colors
    private var cBg = 0
    private var cSurface = 0
    private var cCard = 0
    private var cInput = 0
    private var cStroke = 0
    private var cText = 0
    private var cMuted = 0
    private var cTabActiveBg = 0

    // Pending Studio Tool Action
    private var pendingToolId = ""
    private var pendingTrimStart = "0"
    private var pendingTrimEnd = "15"

    private val filePicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null && pendingToolId.isNotBlank()) {
            runStudioTool(uri, pendingToolId)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applySystemColors()

        // Init + Auto-Update Media Engine in Background (Fixes YouTube 400/Sign-in)
        executor.execute {
            try {
                YoutubeDL.getInstance().init(applicationContext)
                FFmpeg.getInstance().init(applicationContext)
                engineReady = true
                mainHandler.post { engineBadge.text = "Updating engine..." }
                try {
                    YoutubeDL.getInstance().updateYoutubeDL(
                        applicationContext,
                        YoutubeDL.UpdateChannel.NIGHTLY
                    )
                } catch (_: Exception) {
                }
                mainHandler.post { engineBadge.text = "v1.1 • Engine Ready" }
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

        // Top Header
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

        topBar.addView(logoBadge)
        topBar.addView(titleCol)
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

    // ==================== TAB 1: DIRECT DOWNLOADER ====================
    private fun showDownloaderTab() {
        highlightTab(dlTabBtn)
        contentContainer.removeAllViews()

        contentContainer.addView(sectionHeading("SOLVRIK DIRECT DOWNLOADER"))

        val dlCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardDrawable(cCard, Color.parseColor("#10B981"))
            setPadding(dp(16), dp(16), dp(16), dp(16))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(14) }
        }

        dlCard.addView(TextView(this).apply {
            text = "YouTube, Shorts, Reels & Video Saver"
            setTextColor(cText)
            textSize = 15.5f
            typeface = Typeface.DEFAULT_BOLD
        })
        dlCard.addView(TextView(this).apply {
            text = "Auto-updating engine ke saath direct Downloads/SolvrikMedia mein save hoga."
            setTextColor(cMuted)
            textSize = 12f
            setPadding(0, dp(4), 0, dp(12))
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

        val pasteBtn = Button(this).apply {
            text = "📋 Paste Link"
            setTextColor(Color.parseColor("#2563EB"))
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            background = cardDrawable(cInput, cStroke)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
            setOnClickListener {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val clip = cm.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
                if (clip.isNotBlank()) urlInput.setText(clip) else toast("Clipboard khali hai")
            }
        }
        dlCard.addView(pasteBtn)

        val progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(8)).apply {
                bottomMargin = dp(8)
            }
        }
        val statusText = TextView(this).apply {
            text = "Ready"
            setTextColor(Color.parseColor("#10B981"))
            textSize = 12f
            setPadding(0, dp(2), 0, dp(10))
        }

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        val mp4Btn = Button(this).apply {
            text = "🎬 Video (MP4)"
            setTextColor(Color.WHITE)
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#2563EB"))
                cornerRadius = dp(10).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
            setOnClickListener { startDownload(urlInput.text.toString().trim(), false, progressBar, statusText) }
        }

        val mp3Btn = Button(this).apply {
            text = "🎵 Audio (MP3)"
            setTextColor(Color.WHITE)
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#10B981"))
                cornerRadius = dp(10).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(6) }
            setOnClickListener { startDownload(urlInput.text.toString().trim(), true, progressBar, statusText) }
        }

        btnRow.addView(mp4Btn)
        btnRow.addView(mp3Btn)

        dlCard.addView(progressBar)
        dlCard.addView(statusText)
        dlCard.addView(btnRow)
        contentContainer.addView(dlCard)
    }

    private fun startDownload(url: String, audioOnly: Boolean, progressBar: ProgressBar, statusText: TextView) {
        if (url.isBlank() || !url.startsWith("http")) {
            toast("Pehle sahi link paste karein")
            return
        }
        if (isBusy) {
            toast("Ek task pehle se chal raha hai...")
            return
        }

        isBusy = true
        progressBar.visibility = View.VISIBLE
        progressBar.progress = 0
        statusText.setTextColor(Color.parseColor("#2563EB"))
        statusText.text = "Fetching video..."

        executor.execute {
            try {
                if (!engineReady) {
                    YoutubeDL.getInstance().init(applicationContext)
                    FFmpeg.getInstance().init(applicationContext)
                    engineReady = true
                }

                val outDir = getOutputDir()
                val request = YoutubeDLRequest(url)
                request.addOption("--no-playlist")
                request.addOption("--extractor-args", "youtube:player_client=android_vr,android,web")
                request.addOption("-o", "${outDir.absolutePath}/%(title).55s.%(ext)s")
                if (audioOnly) {
                    request.addOption("-x")
                    request.addOption("--audio-format", "mp3")
                } else {
                    request.addOption("-f", "best[ext=mp4]/best")
                }

                YoutubeDL.getInstance().execute(request) { progress, eta, _ ->
                    mainHandler.post {
                        val p = progress.toInt().coerceIn(0, 100)
                        progressBar.progress = p
                        statusText.text = "Downloading... $p% (ETA: ${eta}s)"
                    }
                }

                mainHandler.post {
                    isBusy = false
                    progressBar.progress = 100
                    statusText.setTextColor(Color.parseColor("#10B981"))
                    statusText.text = "✅ Saved in Downloads/SolvrikMedia!"
                    toast("Download Complete!")
                }
            } catch (e: Exception) {
                mainHandler.post {
                    isBusy = false
                    progressBar.visibility = View.GONE
                    statusText.setTextColor(Color.parseColor("#EF4444"))
                    statusText.text = "❌ Failed: ${e.message?.take(140) ?: "Try Update Engine in Menu"}"
                }
            }
        }
    }

    // ==================== TAB 2: ON-DEVICE MEDIA STUDIO (8 TOOLS) ====================
    private fun showStudioTab() {
        highlightTab(studioTabBtn)
        contentContainer.removeAllViews()

        contentContainer.addView(sectionHeading("VIDEO TOOLS (ON-DEVICE ENGINE)"))
        contentContainer.addView(toolRow("🎵", "Video to MP3 Audio", "Kisi bhi video se HD MP3 audio nikalein") {
            pickFileForTool("v2mp3", "video/*")
        })
        contentContainer.addView(toolRow("✂️", "Video / Audio Trimmer", "Start aur End seconds dekar clip cut karein") {
            askTrimRangeAndPick()
        })
        contentContainer.addView(toolRow("📦", "Video Compressor", "WhatsApp/Telegram ke liye video MB kam karein") {
            pickFileForTool("compress", "video/*")
        })
        contentContainer.addView(toolRow("🔇", "Mute Video", "Video se background sound/audio hatayein") {
            pickFileForTool("mute", "video/*")
        })
        contentContainer.addView(toolRow("🖼️", "Extract HD Frame", "Video ka HD photo/thumbnail save karein") {
            pickFileForTool("thumb", "video/*")
        })

        contentContainer.addView(sectionHeading("AUDIO TOOLS (ON-DEVICE ENGINE)"))
        contentContainer.addView(toolRow("🔊", "Volume Booster (+200%)", "Low audio/song ki awaaz double karein") {
            pickFileForTool("boost", "audio/*")
        })
        contentContainer.addView(toolRow("🎧", "Slowed + Reverb (Lo-Fi)", "Kisi bhi song ko Lo-Fi slowed + echo banayein") {
            pickFileForTool("lofi", "audio/*")
        })
        contentContainer.addView(toolRow("⚡", "Speed Changer (1.5x)", "Audio/lecture ki speed 1.5x fast karein") {
            pickFileForTool("speed", "audio/*")
        })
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
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(10), dp(18), dp(4))
        }
        val startIn = EditText(this).apply {
            hint = "Start second (e.g. 0)"
            setText("0")
            inputType = InputType.TYPE_CLASS_NUMBER
        }
        val endIn = EditText(this).apply {
            hint = "End second (e.g. 15)"
            setText("15")
            inputType = InputType.TYPE_CLASS_NUMBER
        }
        box.addView(startIn)
        box.addView(endIn)
        AlertDialog.Builder(this)
            .setTitle("✂️ Trim Video (Seconds)")
            .setView(box)
            .setPositiveButton("Select Video") { _, _ ->
                pendingTrimStart = startIn.text.toString().ifBlank { "0" }
                pendingTrimEnd = endIn.text.toString().ifBlank { "15" }
                pickFileForTool("trim", "video/*")
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun runStudioTool(uri: Uri, toolId: String) {
        isBusy = true
        toast("Processing started... please wait")

        executor.execute {
            try {
                val inputFile = copyUriToCache(uri)
                val ts = System.currentTimeMillis() / 1000
                val outDir = getOutputDir()
                val ffmpegBin = File(applicationInfo.nativeLibraryDir, "libffmpeg.so")

                if (!ffmpegBin.exists()) {
                    throw Exception("Media engine binary not found")
                }

                val (outFile, args) = when (toolId) {
                    "v2mp3" -> File(outDir, "Solvrik_Audio_$ts.mp3") to listOf("-y", "-i", inputFile.absolutePath, "-vn", "-ab", "192k")
                    "trim" -> File(outDir, "Solvrik_Trim_$ts.mp4") to listOf("-y", "-ss", pendingTrimStart, "-to", pendingTrimEnd, "-i", inputFile.absolutePath, "-c", "copy")
                    "compress" -> File(outDir, "Solvrik_Compressed_$ts.mp4") to listOf("-y", "-i", inputFile.absolutePath, "-vf", "scale=-2:720", "-c:v", "mpeg4", "-q:v", "8", "-c:a", "aac")
                    "mute" -> File(outDir, "Solvrik_Muted_$ts.mp4") to listOf("-y", "-i", inputFile.absolutePath, "-an", "-c:v", "copy")
                    "thumb" -> File(outDir, "Solvrik_Frame_$ts.jpg") to listOf("-y", "-i", inputFile.absolutePath, "-ss", "00:00:01", "-vframes", "1")
                    "boost" -> File(outDir, "Solvrik_Boosted_$ts.mp3") to listOf("-y", "-i", inputFile.absolutePath, "-af", "volume=2.0")
                    "lofi" -> File(outDir, "Solvrik_LoFi_$ts.mp3") to listOf("-y", "-i", inputFile.absolutePath, "-af", "asetrate=44100*0.85,aresample=44100,aecho=0.8:0.88:60:0.4")
                    "speed" -> File(outDir, "Solvrik_Fast_$ts.mp3") to listOf("-y", "-i", inputFile.absolutePath, "-af", "atempo=1.5")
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

                mainHandler.post {
                    isBusy = false
                    if (exit == 0 && outFile.exists()) {
                        toast("✅ Saved: ${outFile.name}")
                    } else {
                        toast("❌ Processing failed (code $exit)")
                    }
                }
            } catch (e: Exception) {
                mainHandler.post {
                    isBusy = false
                    toast("❌ Error: ${e.message}")
                }
            }
        }
    }

    private fun copyUriToCache(uri: Uri): File {
        val temp = File(cacheDir, "in_${System.currentTimeMillis()}.tmp")
        contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(temp).use { output -> input.copyTo(output) }
        }
        return temp
    }

    // ==================== TAB 3: SAVED FILES ====================
    private fun showSavedTab() {
        highlightTab(savedTabBtn)
        contentContainer.removeAllViews()
        contentContainer.addView(sectionHeading("SAVED FILES (DOWNLOADS/SOLVRIKMEDIA)"))

        val files = getOutputDir().listFiles()?.sortedByDescending { it.lastModified() } ?: emptyList()
        if (files.isEmpty()) {
            contentContainer.addView(infoCard("No Files Yet", "Downloaded ya Studio mein banayi gayi files yahan dikhengi."))
            return
        }

        for (file in files) {
            val sizeMb = String.format("%.2f MB", file.length() / (1024.0 * 1024.0))
            val ico = when {
                file.name.endsWith(".mp3", true) -> "🎵"
                file.name.endsWith(".jpg", true) -> "🖼️"
                else -> "🎬"
            }
            contentContainer.addView(infoCard("$ico ${file.name}", "Size: $sizeMb • Downloads/SolvrikMedia"))
        }
    }

    // ==================== TAB 4: MENU & ENGINE UPDATE ====================
    private fun showMenuTab() {
        highlightTab(menuTabBtn)
        contentContainer.removeAllViews()
        contentContainer.addView(infoCard("🔒 Solvrik Media v1.1", "System Theme + Auto-Updating Engine + 8 On-Device Tools."))

        contentContainer.addView(sectionHeading("ENGINE CONTROLS"))
        contentContainer.addView(toolRow("🔄", "Update Download Engine", "YouTube error aaye toh latest engine update karein") {
            toast("Updating engine...")
            executor.execute {
                try {
                    YoutubeDL.getInstance().updateYoutubeDL(applicationContext, YoutubeDL.UpdateChannel.NIGHTLY)
                    mainHandler.post { toast("✅ Engine Updated! Ab dobara try karein.") }
                } catch (e: Exception) {
                    mainHandler.post { toast("❌ Update failed: ${e.message}") }
                }
            }
        })

        contentContainer.addView(sectionHeading("SUPPORT & LINKS"))
        contentContainer.addView(toolRow("💬", "Support Desk", "@SolvrikSupportBot") { openTelegram("SolvrikSupportBot") })
        contentContainer.addView(toolRow("📢", "Official Channel", "@SolvrikHQ") { openTelegram("SolvrikHQ") })
        contentContainer.addView(toolRow("🌐", "Solvrik Web", "solvrikhq.github.io") { openUrl("https://solvrikhq.github.io/") })
    }

    private fun getOutputDir(): File {
        val dir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "SolvrikMedia"
        )
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun toolRow(icon: String, title: String, sub: String, onClick: () -> Unit): View {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = cardDrawable(cCard, cStroke)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }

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
            col.addView(TextView(this@MainActivity).apply {
                text = title
                setTextColor(cText)
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
            })
            col.addView(TextView(this@MainActivity).apply {
                text = sub
                setTextColor(cMuted)
                textSize = 11.5f
            })
            addView(col)
            addView(TextView(this@MainActivity).apply {
                text = "›"
                setTextColor(Color.parseColor("#10B981"))
                textSize = 20f
                typeface = Typeface.DEFAULT_BOLD
            })
            setOnClickListener { onClick() }
        }
    }

    private fun infoCard(title: String, desc: String): View {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardDrawable(cCard, cStroke)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
            addView(TextView(this@MainActivity).apply {
                text = title
                setTextColor(cText)
                textSize = 13.5f
                typeface = Typeface.DEFAULT_BOLD
            })
            addView(TextView(this@MainActivity).apply {
                text = desc
                setTextColor(cMuted)
                textSize = 11.5f
                setPadding(0, dp(3), 0, 0)
            })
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
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("tg://resolve?domain=$clean")))
        } catch (_: Exception) {
            openUrl("https://telegram.me/$clean")
        }
    }

    private fun openUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
        }
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
