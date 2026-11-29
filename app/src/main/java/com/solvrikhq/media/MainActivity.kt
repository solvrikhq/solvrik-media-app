package com.solvrikhq.media

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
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
import androidx.appcompat.app.AppCompatActivity
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var contentContainer: LinearLayout
    private lateinit var dlTabBtn: Button
    private lateinit var historyTabBtn: Button
    private lateinit var menuTabBtn: Button

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var engineReady = false
    private var isDownloading = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        executor.execute {
            try {
                YoutubeDL.getInstance().init(applicationContext)
                FFmpeg.getInstance().init(applicationContext)
                engineReady = true
            } catch (_: Exception) {
                engineReady = false
            }
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#050811"))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        // Top Header
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#090F1C"))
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
            setTextColor(Color.WHITE)
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
        })
        titleCol.addView(TextView(this).apply {
            text = "Direct On-Device Media Engine"
            setTextColor(Color.parseColor("#34D399"))
            textSize = 11.5f
        })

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

        // Bottom 3-Tab Bar
        val bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#090F1C"))
            setPadding(dp(8), dp(8), dp(8), dp(10))
        }
        dlTabBtn = makeBottomTab("📥 Download") { showDownloaderTab() }
        historyTabBtn = makeBottomTab("📁 Saved") { showSavedTab() }
        menuTabBtn = makeBottomTab("👤 Menu") { showMenuTab() }

        bottomBar.addView(dlTabBtn)
        bottomBar.addView(historyTabBtn)
        bottomBar.addView(menuTabBtn)
        root.addView(bottomBar)

        setContentView(root)
        showDownloaderTab()
    }

    private fun showDownloaderTab() {
        highlightTab(dlTabBtn)
        contentContainer.removeAllViews()

        contentContainer.addView(sectionHeading("SOLVRIK DIRECT DOWNLOADER"))

        val dlCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardDrawable("#121C33", "#10B981")
            setPadding(dp(16), dp(16), dp(16), dp(16))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(14) }
        }

        dlCard.addView(TextView(this).apply {
            text = "YouTube, Shorts, Reels & Video Saver"
            setTextColor(Color.WHITE)
            textSize = 15.5f
            typeface = Typeface.DEFAULT_BOLD
        })
        dlCard.addView(TextView(this).apply {
            text = "Aapke phone ke internet se seedha Downloads/SolvrikMedia mein save hoga — zero server block."
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 12f
            setPadding(0, dp(4), 0, dp(12))
        })

        val urlInput = EditText(this).apply {
            hint = "Paste YouTube / Shorts / Reels link here..."
            setHintTextColor(Color.parseColor("#64748B"))
            setTextColor(Color.WHITE)
            textSize = 13.5f
            background = cardDrawable("#090F1C", "#334155")
            setPadding(dp(12), dp(12), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        dlCard.addView(urlInput)

        val pasteBtn = Button(this).apply {
            text = "📋 Paste Link"
            setTextColor(Color.parseColor("#93C5FD"))
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            background = cardDrawable("#0F172A", "#334155")
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
            setOnClickListener {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val clip = cm.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
                if (clip.isNotBlank()) urlInput.setText(clip)
                else toast("Clipboard khali hai")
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
            setTextColor(Color.parseColor("#34D399"))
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
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(6)
            }
            setOnClickListener {
                startDownload(urlInput.text.toString().trim(), false, progressBar, statusText)
            }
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
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(6)
            }
            setOnClickListener {
                startDownload(urlInput.text.toString().trim(), true, progressBar, statusText)
            }
        }

        btnRow.addView(mp4Btn)
        btnRow.addView(mp3Btn)

        dlCard.addView(progressBar)
        dlCard.addView(statusText)
        dlCard.addView(btnRow)
        contentContainer.addView(dlCard)
    }

    private fun startDownload(
        url: String,
        audioOnly: Boolean,
        progressBar: ProgressBar,
        statusText: TextView
    ) {
        if (url.isBlank() || !url.startsWith("http")) {
            toast("Pehle sahi link paste karein")
            return
        }
        if (isDownloading) {
            toast("Ek download pehle se chal raha hai...")
            return
        }

        isDownloading = true
        progressBar.visibility = View.VISIBLE
        progressBar.progress = 0
        statusText.setTextColor(Color.parseColor("#38BDF8"))
        statusText.text = "Starting Solvrik Media Engine..."

        executor.execute {
            try {
                if (!engineReady) {
                    YoutubeDL.getInstance().init(applicationContext)
                    FFmpeg.getInstance().init(applicationContext)
                    engineReady = true
                }

                val outDir = getOutputDir()
                val request = YoutubeDLRequest(url)
                request.addOption("-o", "${outDir.absolutePath}/%(title).60s.%(ext)s")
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
                    isDownloading = false
                    progressBar.progress = 100
                    statusText.setTextColor(Color.parseColor("#34D399"))
                    statusText.text = "✅ Saved in Downloads/SolvrikMedia!"
                    toast("Download Complete!")
                }
            } catch (e: Exception) {
                mainHandler.post {
                    isDownloading = false
                    progressBar.visibility = View.GONE
                    statusText.setTextColor(Color.parseColor("#F87171"))
                    statusText.text = "❌ Error: ${e.message ?: "Download failed"}"
                }
            }
        }
    }

    private fun showSavedTab() {
        highlightTab(historyTabBtn)
        contentContainer.removeAllViews()
        contentContainer.addView(sectionHeading("SAVED FILES (DOWNLOADS/SOLVRIKMEDIA)"))

        val files = getOutputDir().listFiles()?.sortedByDescending { it.lastModified() } ?: emptyList()
        if (files.isEmpty()) {
            contentContainer.addView(infoCard("No Downloads Yet", "Jo bhi video ya MP3 download karenge, woh yahan dikhega."))
            return
        }

        for (file in files) {
            val sizeMb = String.format("%.2f MB", file.length() / (1024.0 * 1024.0))
            val ico = if (file.name.endsWith(".mp3", true)) "🎵" else "🎬"
            contentContainer.addView(infoCard("$ico ${file.name}", "Size: $sizeMb • Saved on device"))
        }
    }

    private fun showMenuTab() {
        highlightTab(menuTabBtn)
        contentContainer.removeAllViews()
        contentContainer.addView(infoCard("🔒 Solvrik Media v1.0", "100% On-Device Media Engine. Zero ads, zero trackers."))
        contentContainer.addView(sectionHeading("SUPPORT & LINKS"))
        contentContainer.addView(actionRow("💬 Support Desk", "@SolvrikSupportBot") { openTelegram("SolvrikSupportBot") })
        contentContainer.addView(actionRow("📢 Official Channel", "@SolvrikHQ") { openTelegram("SolvrikHQ") })
        contentContainer.addView(actionRow("🌐 Solvrik Web", "solvrikhq.github.io") { openUrl("https://solvrikhq.github.io/") })
    }

    private fun getOutputDir(): File {
        val dir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "SolvrikMedia"
        )
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun actionRow(title: String, sub: String, onClick: () -> Unit): View {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = cardDrawable("#121C33", "#1E293B")
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            }
            val col = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            col.addView(TextView(this@MainActivity).apply {
                text = title
                setTextColor(Color.WHITE)
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
            })
            col.addView(TextView(this@MainActivity).apply {
                text = sub
                setTextColor(Color.parseColor("#94A3B8"))
                textSize = 11.5f
            })
            addView(col)
            addView(TextView(this@MainActivity).apply {
                text = "↗"
                setTextColor(Color.parseColor("#34D399"))
                textSize = 16f
                typeface = Typeface.DEFAULT_BOLD
            })
            setOnClickListener { onClick() }
        }
    }

    private fun infoCard(title: String, desc: String): View {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardDrawable("#121C33", "#1E293B")
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            }
            addView(TextView(this@MainActivity).apply {
                text = title
                setTextColor(Color.WHITE)
                textSize = 13.5f
                typeface = Typeface.DEFAULT_BOLD
            })
            addView(TextView(this@MainActivity).apply {
                text = desc
                setTextColor(Color.parseColor("#94A3B8"))
                textSize = 11.5f
                setPadding(0, dp(3), 0, 0)
            })
        }
    }

    private fun sectionHeading(label: String): TextView {
        return TextView(this).apply {
            text = label
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(2), dp(8), 0, dp(8))
        }
    }

    private fun makeBottomTab(label: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { onClick() }
        }
    }

    private fun highlightTab(activeBtn: Button) {
        listOf(dlTabBtn, historyTabBtn, menuTabBtn).forEach { b ->
            val selected = (b == activeBtn)
            b.setTextColor(if (selected) Color.parseColor("#34D399") else Color.parseColor("#94A3B8"))
            b.setBackgroundColor(if (selected) Color.parseColor("#0D2E25") else Color.TRANSPARENT)
        }
    }

    private fun cardDrawable(bgHex: String, strokeHex: String): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.parseColor(bgHex))
            setStroke(dp(1), Color.parseColor(strokeHex))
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
