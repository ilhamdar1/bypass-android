package com.bypass.app

import android.animation.LayoutTransition
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val executor = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    // Palette dari design token dark.
    private val bg = Color.parseColor("#0F1012")
    private val containerLow = Color.parseColor("#16181B")
    private val containerLowest = Color.parseColor("#090A0B")
    private val container = Color.parseColor("#1C1F23")
    private val containerHigh = Color.parseColor("#25282D")
    private val outline = Color.parseColor("#2B2E34")
    private val onSurface = Color.parseColor("#ECECEF")
    private val onSurfaceVariant = Color.parseColor("#9498A0")
    private val primary = Color.parseColor("#ECECEF")
    private val primaryPressed = Color.parseColor("#D4D6DC")
    private val onPrimary = Color.parseColor("#0F1012")
    private val successContainer = Color.parseColor("#0D2B1F")
    private val onSuccessContainer = Color.parseColor("#86EFAC")
    private val errorContainer = Color.parseColor("#331414")
    private val onError = Color.parseColor("#FCA5A5")

    private lateinit var input: EditText
    private lateinit var bypassBtn: TextView
    private lateinit var statusView: TextView

    private lateinit var idleView: LinearLayout
    private lateinit var loadingView: LinearLayout
    private lateinit var successView: LinearLayout
    private lateinit var errorView: LinearLayout

    private lateinit var loadingStep: TextView
    private lateinit var loadingTimer: TextView
    private lateinit var loadingBar: ProgressBar

    private lateinit var successTitle: TextView
    private lateinit var successTime: TextView
    private lateinit var resultUrl: TextView
    private lateinit var copyBtn: TextView

    private lateinit var errorTitle: TextView
    private lateinit var errorMessage: TextView
    private lateinit var errorAction: TextView

    private lateinit var historySection: LinearLayout

    private var resolving = false
    private var pendingUrl: String? = null
    private var lastResultUrl: String? = null
    private var errorIsFallback = false
    private var loadingStart = 0L
    private var loadingRunnable: Runnable? = null
    private var copyResetRunnable: Runnable? = null

    private fun dp(v: Int) = (v * resources.displayMetrics.density + 0.5f).toInt()

    private fun sans(bold: Boolean = false, medium: Boolean = false): Typeface = when {
        bold -> Typeface.create("sans-serif", Typeface.BOLD)
        medium -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
        else -> Typeface.create("sans-serif", Typeface.NORMAL)
    }

    private fun mono(bold: Boolean = false): Typeface =
        Typeface.create("monospace", if (bold) Typeface.BOLD else Typeface.NORMAL)

    private fun rounded(color: Int, stroke: Int? = null, radiusDp: Int = 4): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(color)
            if (stroke != null) setStroke(dp(1), stroke)
        }

    private fun pressed(normal: Int, pressedColor: Int, stroke: Int? = null, radiusDp: Int = 2) =
        StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), rounded(pressedColor, stroke, radiusDp))
            addState(intArrayOf(), rounded(normal, stroke, radiusDp))
        }

    private fun focusBorder(focused: Int, radiusDp: Int = 2) = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_focused), rounded(containerLowest, focused, radiusDp))
        addState(intArrayOf(), rounded(containerLowest, outline, radiusDp))
    }

    private fun divider(): View = View(this).apply { setBackgroundColor(outline) }

    private fun text(
        value: String = "",
        size: Float,
        color: Int,
        typeface: Typeface = sans(),
        lineSpacing: Float? = null,
    ) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        this.typeface = typeface
        if (lineSpacing != null) setLineSpacing(0f, lineSpacing)
    }

    private fun actionButton(
        label: String,
        background: android.graphics.drawable.Drawable,
        textColor: Int,
        onClick: () -> Unit,
    ) = text(label, 13f, textColor, sans(bold = true)).apply {
        gravity = Gravity.CENTER
        isClickable = true
        isFocusable = true
        this.background = background
        setPadding(dp(14), dp(12), dp(14), dp(12))
        setOnClickListener { onClick() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            layoutTransition = LayoutTransition().apply { setDuration(200) }
        }

        // Top app bar
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(10))
        }
        headerRow.addView(
            text("LINK BYPASSER", 17f, onSurface, sans(bold = true)).apply {
                letterSpacing = 0.02f
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        statusView = text("SIAP", 12f, onSurfaceVariant, mono())
        headerRow.addView(statusView)
        root.addView(headerRow)
        root.addView(divider(), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)))

        // Intro
        root.addView(
            text("Ekstrak Link Direct", 28f, onSurface, sans(bold = true), 0.95f),
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(24) },
        )
        root.addView(
            text(
                "Lewati URL shortener tanpa iklan, tanpa timer, dan tanpa pop-up langsung dari HP.",
                14f,
                onSurfaceVariant,
                sans(),
                1.2f,
            ),
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(6) },
        )

        // Extraction panel
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(containerLow, outline, 4)
            clipToOutline = true
        }

        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(14))
        }

        val labelRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        labelRow.addView(
            text("TARGET URL", 12f, onSurface, sans(bold = true)).apply { letterSpacing = 0.04f },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        labelRow.addView(
            text("Tempel", 12f, primary, sans(bold = true)).apply {
                isClickable = true
                isFocusable = true
                setPadding(dp(8), dp(6), dp(8), dp(6))
                setOnClickListener { pasteFromClipboard() }
            },
        )
        labelRow.addView(
            text("Hapus", 12f, onSurfaceVariant, sans(bold = true)).apply {
                isClickable = true
                isFocusable = true
                setPadding(dp(8), dp(6), dp(4), dp(6))
                setOnClickListener {
                    input.setText("")
                    showIdle()
                }
            },
        )
        form.addView(labelRow)

        input = EditText(this).apply {
            hint = "https://linkvertise.com/..."
            setHintTextColor(onSurfaceVariant)
            setTextColor(onSurface)
            textSize = 12f
            typeface = mono()
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_GO
            background = focusBorder(primary)
            setPadding(dp(14), dp(14), dp(14), dp(14))
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_GO) {
                    startResolve(text.toString())
                    true
                } else false
            }
        }
        form.addView(
            input,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(12) },
        )

        bypassBtn = actionButton(
            "Bypass Link",
            pressed(primary, primaryPressed),
            onPrimary,
        ) { startResolve(input.text.toString()) }
        form.addView(
            bypassBtn,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(14) },
        )

        form.addView(
            divider(),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)).apply {
                topMargin = dp(16)
                bottomMargin = dp(10)
            },
        )

        panel.addView(form)
        panel.addView(divider(), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)))

        // Output well
        val well = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(containerLowest)
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }

        idleView = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        idleView.addView(
            text("Menunggu input URL.", 12f, onSurfaceVariant, mono()),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        idleView.addView(text("IDLE", 12f, onSurfaceVariant, mono()))
        well.addView(idleView)

        loadingView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        val loadingRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        loadingStep = text("Memproses di perangkat...", 15f, onSurface, sans(bold = true))
        loadingRow.addView(
            loadingStep,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        loadingTimer = text("0.0s", 12f, primary, mono())
        loadingRow.addView(loadingTimer)
        loadingView.addView(loadingRow)
        loadingBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = true
            background = rounded(containerHigh, null, 2)
            indeterminateTintList = ColorStateList.valueOf(primary)
        }
        loadingView.addView(
            loadingBar,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(4)).apply {
                topMargin = dp(10)
            },
        )
        well.addView(loadingView)

        successView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        val banner = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(successContainer, null, 2)
            setPadding(dp(14), dp(8), dp(14), dp(8))
        }
        successTitle = text("Link direct siap", 12f, onSuccessContainer, sans(bold = true))
        banner.addView(
            successTitle,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        successTime = text("", 12f, onSuccessContainer, mono())
        banner.addView(successTime)
        successView.addView(banner)

        val resultCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(containerLow, outline, 2)
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        resultUrl = text("", 12f, onSurface, mono(), 1.25f).apply {
            breakStrategy = Build.VERSION.SDK_INT.let { if (it >= 23) android.text.Layout.BREAK_STRATEGY_HIGH_QUALITY else 0 }
            hyphenationFrequency = android.text.Layout.HYPHENATION_FREQUENCY_NONE
        }
        resultCard.addView(resultUrl)

        val resultButtons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        copyBtn = actionButton(
            "Salin",
            pressed(container, containerHigh, outline, 2),
            onSurface,
        ) { copyResult() }
        resultButtons.addView(
            copyBtn,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            },
        )
        val openBtn = actionButton(
            "Buka",
            pressed(primary, primaryPressed, null, 2),
            onPrimary,
        ) { openResult() }
        resultButtons.addView(
            openBtn,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        resultCard.addView(
            resultButtons,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(14) },
        )
        successView.addView(
            resultCard,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(8) },
        )
        well.addView(successView)

        errorView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            background = rounded(errorContainer, null, 2)
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        errorTitle = text("Gagal membuka link", 15f, onError, sans(bold = true))
        errorView.addView(errorTitle)
        errorMessage = text("", 12f, onError, sans(), 1.2f)
        errorView.addView(
            errorMessage,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(4) },
        )
        errorAction = actionButton(
            "Coba Lagi",
            pressed(containerLowest, container, outline, 2),
            onSurface,
        ) { onErrorAction() }
        errorView.addView(
            errorAction,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(12) },
        )
        well.addView(errorView)

        panel.addView(
            well,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT),
        )
        root.addView(
            panel,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(24) },
        )

        // Supported links (tap a row with an example to fill the input)
        val supported = listOf(
            Triple("Linkvertise", "linkvertise.com · link-center.net · link-target.net · link-hub.net · dst.", "https://linkvertise.com/8033930/f3C64YziEj3v?o=sharing"),
            Triple("Loot Labs", "loot-link.com · lootlabs.gg", "https://loot-link.com/s?f9a82b1c"),
            Triple("Work.ink", "work.ink", "https://work.ink/19x/direct-archive"),
            Triple("Linkpays", "linkpays.in", "https://linkpays.in/bj9g"),
            Triple("SFL / Khaddavi", "sfl.gl · khaddavi.net", "https://khaddavi.net/yZBk8U"),
            Triple("Rank1st", "rank1st.in", null),
            Triple("Sub2Unlock", "sub2unlock.io", "https://sub2unlock.io/6nzmV"),
            Triple("Subtounlock", "subtounlock.com", null),
            Triple("Sub4Unlock", "sub4unlock.com · sub4unlock.pro", null),
            Triple("Shorte.be", "shorte.be", null),
            Triple("SafelinkU", "safelinku.com · safelinku.net · safelinku.org", null),
        )
        root.addView(
            text("LINK YANG DIDUKUNG", 12f, onSurfaceVariant, mono()).apply {
                letterSpacing = 0.04f
                setPadding(0, dp(24), 0, dp(8))
            },
        )
        val supportedCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(containerLow, outline, 4)
            clipToOutline = true
            layoutTransition = LayoutTransition().apply { setDuration(200) }
        }
        val visibleSupported = 2
        val moreItems = ArrayList<View>()
        supported.forEachIndexed { index, (label, hosts, sample) ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(8), dp(12), dp(8))
                if (sample != null) {
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        input.setText(sample)
                        input.setSelection(input.text.length)
                        showIdle()
                    }
                }
            }
            val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            col.addView(text(label, 12f, onSurface, sans(bold = true)))
            col.addView(
                text(hosts, 10f, onSurfaceVariant, mono()),
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply { topMargin = dp(1) },
            )
            row.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            if (sample != null) {
                row.addView(text("contoh", 10f, primary, mono()))
            }
            val item = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            item.addView(row)
            if (index < supported.lastIndex) {
                item.addView(divider(), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)))
            }
            supportedCard.addView(item)
            if (index >= visibleSupported) {
                item.visibility = View.GONE
                moreItems.add(item)
            }
        }
        val moreBtn = text("Lihat selengkapnya · ${supported.size - visibleSupported} lainnya", 11f, primary, mono()).apply {
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(9), dp(12), dp(9))
            isClickable = true
            isFocusable = true
            background = pressed(containerLow, container)
            setOnClickListener {
                val expand = moreItems.firstOrNull()?.visibility == View.GONE
                moreItems.forEach { it.visibility = if (expand) View.VISIBLE else View.GONE }
                text = if (expand) "Tutup" else "Lihat selengkapnya · ${supported.size - visibleSupported} lainnya"
            }
        }
        supportedCard.addView(moreBtn)
        root.addView(
            supportedCard,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ),
        )

        // History (muncul setelah ada hasil)
        historySection = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            layoutTransition = LayoutTransition().apply { setDuration(200) }
        }
        root.addView(
            historySection,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(24) },
        )

        // Hairline feature list
        val features = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val featureItems = listOf(
            "Bypass iklan & redirect" to "Tahapan landing page dilewati otomatis.",
            "Proses di perangkat" to "Resolver lokal; tidak ada server perantara.",
            "Hemat kuota" to "Shortener HTTP murni diproses tanpa memuat gambar atau font.",
        )
        features.addView(divider(), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)))
        featureItems.forEachIndexed { index, (title, desc) ->
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(12), 0, dp(12))
            }
            item.addView(text(title, 15f, onSurface, sans(bold = true)))
            item.addView(
                text(desc, 12f, onSurfaceVariant, sans(), 1.15f),
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply { topMargin = dp(3) },
            )
            features.addView(item)
            if (index < featureItems.lastIndex) {
                features.addView(divider(), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)))
            }
        }
        features.addView(divider(), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)))
        root.addView(
            features,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(24) },
        )

        // Footer
        root.addView(
            divider(),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)).apply { topMargin = dp(24) },
        )
        root.addView(
            text("Proses berjalan di perangkat, hasil disimpan lokal.", 12f, onSurfaceVariant, sans(), 1.15f).apply {
                setPadding(0, dp(12), 0, dp(8))
            },
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ),
        )

        val scroll = ScrollView(this).apply {
            setBackgroundColor(bg)
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            addView(root)
        }
        setContentView(scroll)
        applyInsets(scroll)
        refreshHistory()
    }

    private fun applyInsets(scroll: ScrollView) {
        scroll.setOnApplyWindowInsetsListener { v, insets ->
            val top: Int
            val bottom: Int
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
                top = bars.top
                bottom = bars.bottom
            } else {
                @Suppress("DEPRECATION")
                top = insets.systemWindowInsetTop
                @Suppress("DEPRECATION")
                bottom = insets.systemWindowInsetBottom
            }
            v.setPadding(dp(16), dp(14) + top, dp(16), dp(16) + bottom)
            insets
        }
    }

    private fun hideAllStates() {
        idleView.visibility = View.GONE
        loadingView.visibility = View.GONE
        successView.visibility = View.GONE
        errorView.visibility = View.GONE
    }

    private fun reveal(view: View) {
        view.animate().cancel()
        view.visibility = View.VISIBLE
        view.alpha = 0f
        view.translationY = dp(10).toFloat()
        view.animate().alpha(1f).translationY(0f).setDuration(220)
            .setInterpolator(DecelerateInterpolator()).start()
    }

    private fun showIdle() {
        if (resolving) return
        hideAllStates()
        reveal(idleView)
        statusView.text = "SIAP"
        lastResultUrl = null
        bypassBtn.alpha = 1f
    }

    private fun showLoading(step: String) {
        hideAllStates()
        reveal(loadingView)
        statusView.text = "PROSES"
        loadingStep.text = step
        bypassBtn.alpha = 0.5f
        loadingStart = SystemClock.elapsedRealtime()
        loadingTimer.text = "0.0s"
        stopLoadingTimer()
        val runnable = object : Runnable {
            override fun run() {
                if (!resolving) return
                val secs = (SystemClock.elapsedRealtime() - loadingStart) / 1000.0
                loadingTimer.text = String.format(Locale.US, "%.1fs", secs)
                main.postDelayed(this, 100)
            }
        }
        loadingRunnable = runnable
        main.postDelayed(runnable, 100)
    }

    private fun stopLoadingTimer() {
        loadingRunnable?.let { main.removeCallbacks(it) }
        loadingRunnable = null
    }

    private fun formatSeconds(secs: Double): String = String.format(Locale.US, "%.1fs", secs)

    private fun startResolve(raw: String) {
        if (resolving) return
        val value = raw.trim()
        if (value.isEmpty()) {
            toast("Tempel link dulu")
            input.requestFocus()
            return
        }
        resolving = true
        pendingUrl = value
        showLoading("Memproses di perangkat...")
        val appCtx = applicationContext
        val startedAt = SystemClock.elapsedRealtime()
        executor.execute {
            val res = Resolver.resolve(appCtx, value)
            val secs = (SystemClock.elapsedRealtime() - startedAt) / 1000.0
            if (res.success && !res.webFallback && res.url != null) {
                appendHistory(value, res)
            }
            main.post {
                if (isFinishing || isDestroyed) return@post
                resolving = false
                stopLoadingTimer()
                bypassBtn.alpha = 1f
                when {
                    res.webFallback -> {
                        showFallback()
                        openBrowser()
                    }
                    res.success && res.url != null -> showSuccess(res, formatSeconds(secs))
                    else -> showError(res.error ?: "Tidak bisa membuka link", false)
                }
            }
        }
    }

    private fun showSuccess(res: ResolveResult, timeText: String) {
        val url = res.url ?: return
        resolving = false
        stopLoadingTimer()
        bypassBtn.alpha = 1f
        hideAllStates()
        reveal(successView)
        statusView.text = "HASIL"
        lastResultUrl = url
        successTitle.text = if (res.via.isNotBlank()) "Link direct siap · ${res.via}" else "Link direct siap"
        successTime.text = timeText
        resultUrl.text = url
        copyBtn.text = "Salin"
        refreshHistory()
    }

    private fun showError(message: String, fallback: Boolean) {
        resolving = false
        stopLoadingTimer()
        bypassBtn.alpha = 1f
        hideAllStates()
        reveal(errorView)
        statusView.text = "GAGAL"
        lastResultUrl = null
        errorIsFallback = fallback
        if (fallback) {
            errorTitle.text = "Butuh JavaScript"
            errorMessage.text = "Selesaikan gate di WebView, lalu kembali ke aplikasi."
            errorAction.text = "Buka di WebView"
        } else {
            errorTitle.text = "Gagal membuka link"
            errorMessage.text = message
            errorAction.text = "Coba Lagi"
        }
    }

    private fun showFallback() = showError("", true)

    private fun onErrorAction() {
        if (errorIsFallback) openBrowser() else startResolve(input.text.toString())
    }

    private fun openBrowser() {
        val target = pendingUrl ?: input.text.toString().trim().ifEmpty { null }
        if (target == null) {
            toast("Tempel link dulu")
            return
        }
        pendingUrl = target
        startActivityForResult(
            Intent(this, BrowserActivity::class.java).putExtra(BrowserActivity.EXTRA_URL, target),
            REQ_BROWSER,
        )
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_BROWSER || resultCode != RESULT_OK) return
        val found = data?.getStringExtra(BrowserActivity.EXTRA_RESULT)?.trim().orEmpty()
        if (found.isEmpty() || resolving) return
        val original = pendingUrl ?: found
        resolving = true
        showLoading("Memeriksa link hasil WebView...")
        val appCtx = applicationContext
        val startedAt = SystemClock.elapsedRealtime()
        executor.execute {
            val r = Resolver.resolve(appCtx, found)
            val secs = (SystemClock.elapsedRealtime() - startedAt) / 1000.0
            val out = if (r.success && !r.webFallback && r.url != null) {
                r
            } else {
                ResolveResult(true, found, "webview")
            }
            out.url?.let { Resolver.saveResult(appCtx, original, it) }
            appendHistory(original, out)
            main.post {
                if (isFinishing || isDestroyed) return@post
                resolving = false
                stopLoadingTimer()
                bypassBtn.alpha = 1f
                showSuccess(out, formatSeconds(secs))
            }
        }
    }

    private fun pasteFromClipboard() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = cm.primaryClip
        val value = if (clip != null && clip.itemCount > 0) {
            clip.getItemAt(0).coerceToText(this)?.toString()?.trim()
        } else null
        if (value.isNullOrEmpty()) {
            toast("Clipboard kosong")
            return
        }
        input.setText(value)
        input.setSelection(input.text.length)
        showIdle()
    }

    private fun copyResult() {
        val url = lastResultUrl ?: return
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("link", url))
        copyBtn.text = "Tersalin"
        copyBtn.animate().cancel()
        copyBtn.scaleX = 0.94f
        copyBtn.scaleY = 0.94f
        copyBtn.animate().scaleX(1f).scaleY(1f).setDuration(180)
            .setInterpolator(DecelerateInterpolator()).start()
        copyResetRunnable?.let { main.removeCallbacks(it) }
        val reset = Runnable { copyBtn.text = "Salin" }
        copyResetRunnable = reset
        main.postDelayed(reset, 1500)
    }

    private fun openResult() {
        val url = lastResultUrl ?: return
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
            toast("Tidak ada browser untuk membuka link")
        }
    }

    private fun prefs() = getSharedPreferences("cache", Context.MODE_PRIVATE)

    private fun appendHistory(raw: String, res: ResolveResult) {
        val out = res.url ?: return
        val norm = try {
            Resolver.normalize(raw)
        } catch (_: Exception) {
            raw
        }
        val old = try {
            JSONArray(prefs().getString("history", "[]"))
        } catch (_: Exception) {
            JSONArray()
        }
        val arr = JSONArray()
        arr.put(JSONObject().put("in", norm).put("out", out).put("via", res.via))
        for (i in 0 until old.length()) {
            val o = old.optJSONObject(i) ?: continue
            if (o.optString("in") == norm) continue
            if (arr.length() >= HISTORY_MAX) break
            arr.put(o)
        }
        prefs().edit().putString("history", arr.toString()).apply()
    }

    private fun refreshHistory() {
        historySection.removeAllViews()
        val arr = try {
            JSONArray(prefs().getString("history", "[]"))
        } catch (_: Exception) {
            JSONArray()
        }
        if (arr.length() == 0) {
            historySection.visibility = View.GONE
            return
        }
        historySection.visibility = View.VISIBLE
        historySection.addView(
            text("RIWAYAT", 12f, onSurfaceVariant, sans(bold = true)).apply {
                letterSpacing = 0.08f
                setPadding(0, 0, 0, dp(8))
            },
        )
        historySection.addView(divider(), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)))
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val inputUrl = o.optString("in")
            val outUrl = o.optString("out")
            val via = o.optString("via")
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                isClickable = true
                isFocusable = true
                setPadding(0, dp(10), 0, dp(10))
                setOnClickListener {
                    if (resolving) return@setOnClickListener
                    input.setText(inputUrl)
                    input.setSelection(input.text.length)
                    pendingUrl = inputUrl
                    if (outUrl.isNotBlank()) {
                        showSuccess(ResolveResult(true, outUrl, via), "riwayat")
                    }
                }
            }
            item.addView(
                text(inputUrl, 11f, onSurfaceVariant, mono()).apply {
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.MIDDLE
                },
            )
            item.addView(
                text("→ $outUrl", 12f, onSurface, mono()).apply {
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                    setPadding(0, dp(2), 0, 0)
                },
            )
            item.addView(
                text("via $via", 11f, onSurfaceVariant, mono()).apply {
                    setPadding(0, dp(2), 0, 0)
                },
            )
            historySection.addView(
                item,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ),
            )
            historySection.addView(
                divider(),
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)),
            )
        }
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    override fun onDestroy() {
        super.onDestroy()
        stopLoadingTimer()
        copyResetRunnable?.let { main.removeCallbacks(it) }
        main.removeCallbacksAndMessages(null)
        executor.shutdownNow()
    }

    companion object {
        private const val REQ_BROWSER = 1001
        private const val HISTORY_MAX = 8
    }
}
