package com.transmitther

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.view.*
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.Socket
import java.net.URI
import java.net.URL
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors
import com.google.android.material.R as M3R
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.color.DynamicColors
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.switchmaterial.SwitchMaterial
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout

class MainActivity : Activity() {
    private fun themeColor(attribute: Int, fallback: Int) = MaterialColors.getColor(this, attribute, getColor(fallback))
    private val bg by lazy { themeColor(M3R.attr.colorSurface, R.color.app_bg) }
    private val panelColor by lazy { themeColor(M3R.attr.colorSurfaceVariant, R.color.app_surface) }
    private val panelHigh by lazy { themeColor(M3R.attr.colorSecondaryContainer, R.color.app_surface_high) }
    private val accent by lazy { themeColor(M3R.attr.colorPrimary, R.color.app_accent) }
    private val onAccent by lazy { themeColor(M3R.attr.colorOnPrimary, R.color.app_bg) }
    private val accentContainer by lazy { themeColor(M3R.attr.colorPrimaryContainer, R.color.app_accent_container) }
    private val onAccentContainer by lazy { themeColor(M3R.attr.colorOnPrimaryContainer, R.color.app_accent_on_container) }
    private val onSurface by lazy { themeColor(M3R.attr.colorOnSurface, R.color.app_text) }
    private val muted by lazy { themeColor(M3R.attr.colorOnSurfaceVariant, R.color.app_muted) }
    private val outline by lazy { themeColor(M3R.attr.colorOutlineVariant, R.color.app_outline) }
    private val handler = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private lateinit var list: LinearLayout
    private lateinit var summary: TextView
    private lateinit var start: MaterialButton
    private lateinit var selectionActions: LinearLayout
    private var filter = 0
    private var sortMode = 0
    private val filterButtons = mutableListOf<MaterialButton>()
    private var previous = ""
    private var fileSelectionDialog: androidx.appcompat.app.AlertDialog? = null
    private var selectionToken: String? = null
    private val selectionDrafts = mutableMapOf<String, BooleanArray>()
    private val submittedSelections = mutableSetOf<String>()
    private data class TransferViews(val state: TextView, val progress: ProgressBar, val details: TextView)
    private val transferViews = mutableMapOf<Int, TransferViews>()
    private var exportFile: File? = null
    private val selectedTorrents = linkedSetOf<Int>()
    private val animatedCards = linkedSetOf<Int>()
    private val timer = object : Runnable { override fun run() { render(); handler.postDelayed(this, 1000) } }
    private fun dp(n: Int) = (n * resources.displayMetrics.density + .5f).toInt()
    private fun text(s: String, size: Float, color: Int = onSurface) = TextView(this).apply { text = s; textSize = size; setTextColor(color) }
    private fun shape(color: Int, radius: Int = 16, stroke: Int = Color.TRANSPARENT) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
        if (stroke != Color.TRANSPARENT) setStroke(dp(1), stroke)
    }
    private fun col() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun row() = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    private fun button(s: String, primary: Boolean = false, action: () -> Unit) = MaterialButton(this).apply {
        text = s
        isAllCaps = false
        textSize = 14f
        setTextColor(if (primary) onAccent else onSurface)
        backgroundTintList = ColorStateList.valueOf(if (primary) accent else panelHigh)
        cornerRadius = dp(14)
        insetTop = 0
        insetBottom = 0
        if (!primary) {
            strokeWidth = dp(1)
            strokeColor = ColorStateList.valueOf(outline)
        }
        minHeight = dp(48)
        minimumHeight = dp(48)
        elevation = 0f
        stateListAnimator = null
        setPadding(dp(12), 0, dp(12), 0)
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.END
        setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> view.animate().scaleX(.96f).scaleY(.96f).setDuration(90).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> view.animate().scaleX(1f).scaleY(1f).setDuration(220).setInterpolator(android.view.animation.OvershootInterpolator(1.4f)).start()
            }
            false
        }
        setOnClickListener { action() }
    }
    private fun LinearLayout.addWeighted(v: View) { addView(v, LinearLayout.LayoutParams(0, dp(52), 1f).apply { marginEnd = dp(6) }) }
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
    private fun cmd(op: String, value: String? = null, id: Int = -1) { try { TransferService.command(this, op, value, id) } catch (e: Exception) { toast(e.message ?: I18n.text(R.string.ui_could_not_start_the_service)) } }
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(I18n.localized(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        savedInstanceState?.getBundle("file_selection_drafts")?.let { drafts ->
            drafts.keySet().forEach { token -> drafts.getBooleanArray(token)?.let { selectionDrafts[token] = it } }
        }
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        val accentChoice = prefs.getString("accent_color", "system") ?: "system"
        if (accentChoice == "system") DynamicColors.applyToActivityIfAvailable(this)
        else setTheme(when (accentChoice) {
            "violet" -> R.style.AppTheme_AccentViolet
            "green" -> R.style.AppTheme_AccentGreen
            "orange" -> R.style.AppTheme_AccentOrange
            "pink" -> R.style.AppTheme_AccentPink
            else -> R.style.AppTheme_AccentBlue
        })
        super.onCreate(savedInstanceState)
        val root = col().apply { setBackgroundColor(bg); setPadding(dp(20), dp(16), dp(20), dp(12)) }
        val header = row()
        header.addView(ImageView(this).apply { setImageResource(R.mipmap.ic_launcher); contentDescription = "Transmitther" }, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginEnd = dp(12) })
        val brand = col()
        brand.addView(text("Transmitther", 25f).apply { typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL) })
        brand.addView(text(I18n.text(R.string.ui_download_and_share_files), 12f, muted))
        header.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(button("⚙") { settings() }.apply { contentDescription = I18n.text(R.string.ui_settings) }, LinearLayout.LayoutParams(dp(48), dp(48)))
        root.addView(header)
        summary = text(I18n.text(R.string.ui_transfers_stopped), 14f, muted).apply { setPadding(0, dp(20), 0, dp(12)); maxLines = 3 }; root.addView(summary)
        val actions = row(); actions.addWeighted(button("+ Magnet", true) { magnetDialog() }); actions.addWeighted(button("+ .torrent") { pickTorrent() }); start = button(I18n.text(R.string.ui_start)) { if (TransferService.running) cmd("stop") else cmd("start") }; actions.addWeighted(start); root.addView(actions)
        val filters = row().apply { setPadding(0, dp(12), 0, dp(12)) }
        listOf(I18n.text(R.string.ui_all), I18n.text(R.string.ui_active), I18n.text(R.string.ui_done), I18n.text(R.string.ui_paused)).forEachIndexed { index, name ->
            val filterButton = button(name) { filter = index; previous = ""; updateFilterButtons(); render() }
            filterButton.textSize = 13f
            filterButton.setPadding(dp(4), 0, dp(4), 0)
            filterButtons += filterButton
            filters.addWeighted(filterButton)
        }
        updateFilterButtons()
        root.addView(filters)
        selectionActions = row().apply { visibility = View.GONE }
        selectionActions.addWeighted(button(I18n.text(R.string.ui_share), true) { shareSelected() })
        selectionActions.addWeighted(button(I18n.text(R.string.ui_remove)) { confirmDeleteSelected() })
        val sc = ScrollView(this).apply { isFillViewport = true }; list = col(); sc.addView(list); root.addView(sc, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(text("Transmitther · 1.0", 10f, muted).apply { gravity = Gravity.CENTER; setPadding(0, dp(8), 0, 0) })
        filter = savedInstanceState?.getInt("filter", 0) ?: 0
        updateFilterButtons()
        setContentView(root)
        listOf(header, summary, actions, filters).forEachIndexed { index, view ->
            Motion.reveal(view, 10f, index * 35L)
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 50)
        if (savedInstanceState == null) incoming(intent)
        sortMode = prefs.getInt("sort_mode", 0)
        if (!TransferService.running && prefs.getBoolean("auto_resume", true) && prefs.getBoolean("resume_engine", false)) cmd("start")
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); incoming(intent) }
    private fun incoming(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val uri = intent.data ?: return
        val autoAdd = getSharedPreferences("settings", MODE_PRIVATE).getBoolean("auto_add_torrents", true)
        when {
            uri.scheme == "magnet" -> if (autoAdd) cmd("magnet", uri.toString()) else magnetDialog(uri.toString())
            uri.scheme == "content" -> if (autoAdd) importTorrent(uri) else MotionDialogBuilder(this)
                .setTitle(I18n.text(R.string.ui_add_torrent_file))
                .setPositiveButton(I18n.text(R.string.ui_add)) { _, _ -> importTorrent(uri) }
                .setNegativeButton(I18n.text(R.string.ui_cancel), null)
                .show()
        }
    }
    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("filter", filter)
        val drafts = Bundle()
        selectionDrafts.forEach { (token, checked) -> drafts.putBooleanArray(token, checked) }
        outState.putBundle("file_selection_drafts", drafts)
        super.onSaveInstanceState(outState)
    }
    override fun onStart() { super.onStart(); handler.post(timer) }
    override fun onStop() { handler.removeCallbacks(timer); super.onStop() }
    override fun onDestroy() {
        fileSelectionDialog?.dismiss()
        io.shutdown()
        super.onDestroy()
    }
    private fun magnetDialog(initial: String = "") {
        val field = TextInputLayout(this).apply { hint = I18n.text(R.string.ui_magnet_link); boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE }
        val edit = TextInputEditText(this).apply { setText(initial); inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI }
        field.addView(edit)
        MotionDialogBuilder(this).setTitle(I18n.text(R.string.ui_add_a_link)).setView(field).setPositiveButton(I18n.text(R.string.ui_download)) { _, _ -> val s = edit.text.toString().trim(); if (s.startsWith("magnet:?")) cmd("magnet", s) else toast(I18n.text(R.string.ui_enter_a_magnet_link)) }.setNegativeButton(I18n.text(R.string.ui_cancel), null).show()
    }
    private fun pickTorrent() { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE), 10) }
    private fun importTorrent(uri: Uri) {
        io.execute {
            val file = File(cacheDir, "${UUID.randomUUID()}.torrent")
            try {
                val input = contentResolver.openInputStream(uri) ?: error(I18n.text(R.string.ui_file_is_unavailable))
                input.use { source -> file.outputStream().use { out -> val buffer = ByteArray(8192); var total = 0; while (true) { val n = source.read(buffer); if (n < 0) break; total += n; require(total <= 16 * 1024 * 1024) { I18n.text(R.string.ui_file_exceeds_16_mb) }; out.write(buffer, 0, n) } } }
                runOnUiThread { cmd("file", file.name) }
            } catch (e: Exception) { file.delete(); runOnUiThread { toast(e.message ?: I18n.text(R.string.ui_could_not_read_the_file)) } }
        }
    }
    private fun fmt(n: Long): String { val units = arrayOf(I18n.text(R.string.ui_b), I18n.text(R.string.ui_kib), I18n.text(R.string.ui_mib), I18n.text(R.string.ui_gib), I18n.text(R.string.ui_tib)); var v = n.toDouble(); var i = 0; while (v >= 1024 && i < units.lastIndex) { v /= 1024; i++ }; return String.format(Locale.US, "%.1f %s", v, units[i]) }
    private fun updateFilterButtons() {
        filterButtons.forEachIndexed { index, button ->
            val selected = index == filter
            button.backgroundTintList = ColorStateList.valueOf(if (selected) accentContainer else panelHigh)
            button.strokeWidth = if (selected) 0 else dp(1)
            button.strokeColor = ColorStateList.valueOf(outline)
            button.setTextColor(if (selected) onAccentContainer else onSurface)
        }
    }
    private data class FileChoiceRow(
        val icon: ImageView,
        val name: TextView,
        val size: TextView,
        val checkbox: com.google.android.material.checkbox.MaterialCheckBox,
    )

    private inner class FileChoiceAdapter(
        private val files: JSONArray,
        private val checked: BooleanArray,
        private val onSelectionChanged: () -> Unit,
    ) : BaseAdapter() {
        override fun getCount() = files.length()
        override fun getItem(position: Int): JSONObject = files.getJSONObject(position)
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val line = convertView as? LinearLayout ?: row().apply {
                minimumHeight = dp(84)
                setPadding(dp(10), dp(10), dp(4), dp(10))
                val icon = ImageView(this@MainActivity).apply {
                    setPadding(dp(10), dp(10), dp(10), dp(10))
                    background = shape(accentContainer, 12)
                    setColorFilter(onAccentContainer)
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                }
                addView(icon, LinearLayout.LayoutParams(dp(44), dp(44)))
                val labels = col().apply { setPadding(dp(12), 0, dp(4), 0) }
                val name = text("", 14f).apply {
                    maxLines = 2
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                }
                val size = text("", 12f, muted).apply { setPadding(0, dp(4), 0, 0) }
                labels.addView(name)
                labels.addView(size)
                addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
                val checkbox = com.google.android.material.checkbox.MaterialCheckBox(this@MainActivity)
                addView(checkbox, LinearLayout.LayoutParams(dp(48), dp(48)))
                tag = FileChoiceRow(icon, name, size, checkbox)
            }
            val views = line.tag as FileChoiceRow
            val file = getItem(position)
            val name = file.getString("name")
            val extension = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
            val icon = when (extension) {
                "mp4", "mkv", "avi", "mov", "webm", "m4v", "ts" -> R.drawable.ic_file_video
                "mp3", "flac", "wav", "ogg", "m4a", "aac", "opus" -> R.drawable.ic_file_audio
                "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic" -> R.drawable.ic_file_image
                "zip", "rar", "7z", "tar", "gz" -> R.drawable.ic_file_archive
                "txt", "pdf", "epub", "doc", "docx", "srt", "ass", "nfo" -> R.drawable.ic_file_document
                else -> R.drawable.ic_file_generic
            }
            views.icon.setImageResource(icon)
            views.name.text = name
            views.size.text = fmt(file.getLong("length"))
            views.checkbox.contentDescription = name
            views.checkbox.setOnCheckedChangeListener(null)
            views.checkbox.isChecked = checked[position]
            line.background = shape(if (checked[position]) panelHigh else Color.TRANSPARENT, 12)
            views.checkbox.setOnCheckedChangeListener { _, selected ->
                checked[position] = selected
                line.background = shape(if (selected) panelHigh else Color.TRANSPARENT, 12)
                onSelectionChanged()
            }
            line.setOnClickListener { views.checkbox.isChecked = !views.checkbox.isChecked }
            return line
        }
    }

    private fun showFileSelection() {
        val requests = try { JSONArray(TransferService.fileSelections) } catch (_: Exception) { return }
        val tokens = (0 until requests.length()).map { requests.getJSONObject(it).getString("token") }.toSet()
        submittedSelections.retainAll(tokens)
        if (TransferService.selectionFailed) {
            submittedSelections.clear()
            TransferService.selectionFailed = false
        }
        selectionDrafts.keys.retainAll(tokens)
        val current = selectionToken
        if (current != null) {
            if (current !in tokens) fileSelectionDialog?.dismiss()
            return
        }
        val request = (0 until requests.length()).map { requests.getJSONObject(it) }
            .firstOrNull { it.getString("token") !in submittedSelections } ?: return
        val token = request.getString("token")
        val details = request.getJSONObject("details")
        val files = details.getJSONArray("files")
        val checked = selectionDrafts.getOrPut(token) { BooleanArray(files.length()) { true } }
        val fileAdapter = FileChoiceAdapter(files, checked) {
            fileSelectionDialog?.getButton(AlertDialog.BUTTON_POSITIVE)?.isEnabled = checked.any { it }
        }
        val fileList = ListView(this).apply {
            adapter = fileAdapter
            divider = null
            setPadding(dp(16), dp(4), dp(16), dp(4))
            clipToPadding = false
        }
        val content = col().apply {
            addView(fileList, LinearLayout.LayoutParams(-1,
                minOf(dp(files.length().coerceAtMost(5) * 88), resources.displayMetrics.heightPixels * 45 / 100)))
        }
        val dialog = MotionDialogBuilder(this)
            .setTitle(I18n.text(R.string.choose_files))
            .setView(content)
            .setPositiveButton(I18n.text(R.string.ui_download), null)
            .setNeutralButton(I18n.text(R.string.select_all), null)
            .setNegativeButton(I18n.text(R.string.ui_cancel)) { _, _ ->
                submittedSelections.add(token)
                cmd("cancel_selection", token)
            }
            .create()
        selectionToken = token
        fileSelectionDialog = dialog
        dialog.setCancelable(false)
        dialog.setOnDismissListener {
            selectionToken = null
            fileSelectionDialog = null
        }
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = checked.any { it }
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val indices = JSONArray()
                checked.forEachIndexed { index, selected -> if (selected) indices.put(index) }
                if (indices.length() > 0) {
                    submittedSelections.add(token)
                    cmd("select_files", JSONObject().put("token", token).put("indices", indices).toString())
                    dialog.dismiss()
                }
            }
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                val select = !checked.all { it }
                checked.fill(select)
                fileAdapter.notifyDataSetChanged()
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = checked.any { it }
            }
        }
        dialog.show()
    }

    private fun render() {
        showFileSelection()
        summary.text = if (TransferService.running) I18n.message(TransferService.status) else I18n.text(R.string.ui_transfers_stopped)
        start.text = if (TransferService.running) I18n.text(R.string.ui_stop_29) else I18n.text(R.string.ui_start)
        val raw = TransferService.snapshot
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        val showSpeeds = prefs.getBoolean("show_speeds", true)
        val array = try { JSONArray(raw) } catch (_: Exception) { JSONArray() }
        val items = (0 until array.length()).map { array.getJSONObject(it) }
        val existingIds = items.map { it.optInt("id", -1) }.filter { it >= 0 }.toSet()
        selectedTorrents.retainAll(existingIds)
        val ordered = when (sortMode) {
            1 -> items.sortedBy { it.optString("name", it.optString("info_hash")).lowercase(Locale.ROOT) }
            2 -> items.sortedByDescending { item ->
                val stats = item.optJSONObject("stats") ?: JSONObject()
                val total = stats.optLong("total_bytes")
                if (total > 0) stats.optLong("progress_bytes").toDouble() / total else 0.0
            }
            else -> items
        }
        // Rebuild only for structural changes; statistics update the existing views.
        val structure = ordered.map { item ->
            val stats = item.optJSONObject("stats") ?: JSONObject()
            listOf(item.optInt("id"), item.optString("name"), item.optString("info_hash"),
                stats.optString("state"), stats.optBoolean("finished"), stats.optString("error"))
        }
        val key = "$filter/$sortMode/$showSpeeds/${TransferService.running}/$selectedTorrents/$structure"
        if (key == previous) {
            items.forEach { updateTransfer(it, showSpeeds) }
            return
        }
        previous = key
        list.removeAllViews()
        transferViews.clear()
        Motion.reveal(list, 6f)
        if (selectedTorrents.isNotEmpty()) {
            selectionActions.visibility = View.VISIBLE
            selectionActions.alpha = 0f
            selectionActions.translationY = -dp(6).toFloat()
            selectionActions.animate().alpha(1f).translationY(0f).setDuration(220).setInterpolator(android.view.animation.DecelerateInterpolator()).start()
            list.addView(selectionActions, LinearLayout.LayoutParams(-1, dp(52)).apply {
                topMargin = dp(8)
                bottomMargin = dp(12)
            })
        } else {
            selectionActions.visibility = View.GONE
        }
        for (item in ordered) {
            val stats = item.optJSONObject("stats") ?: JSONObject()
            val finished = stats.optBoolean("finished"); val state = stats.optString("state", "initializing").lowercase(); val paused = state == "paused"
            if (filter == 1 && (paused || finished || state == "error") || filter == 2 && !finished || filter == 3 && !paused) continue
            val cardContent = col().apply { setPadding(dp(16), dp(14), dp(16), dp(14)) }
            val card = MaterialCardView(this).apply {
                setCardBackgroundColor(panelColor)
                radius = dp(18).toFloat()
                strokeWidth = dp(1)
                setStrokeColor(ColorStateList.valueOf(outline))
                cardElevation = dp(1).toFloat()
                addView(cardContent)
            }
            val name = if (item.isNull("name")) item.optString("info_hash") else item.optString("name", I18n.text(R.string.ui_torrent))
            val id = item.optInt("id", -1)
            val isSelected = selectedTorrents.contains(id)
            val titleRow = row()
            titleRow.addView(text(name, 16f).apply { typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL); maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(0, -2, 1f))
            val check = if (isSelected) TextView(this).apply {
                text = "✓"
                textSize = 17f
                gravity = Gravity.CENTER
                setTextColor(onAccentContainer)
                contentDescription = I18n.text(R.string.ui_selected)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(accentContainer)
                    setStroke(dp(2), accent)
                }
                alpha = 0f
                scaleX = .65f
                scaleY = .65f
                setOnClickListener { removeSelection(id, this) }
            } else null
            if (check != null) {
                titleRow.addView(check, LinearLayout.LayoutParams(dp(30), dp(30)).apply { marginStart = dp(8) })
                check.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(260).setInterpolator(android.view.animation.OvershootInterpolator(1.5f)).start()
            }
            cardContent.addView(titleRow)
            val statusLabel = text("", 12f, accent).apply { setPadding(0, dp(7), 0, dp(5)) }
            cardContent.addView(statusLabel)
            val progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 1000
                progressTintList = ColorStateList.valueOf(accent)
                progressBackgroundTintList = ColorStateList.valueOf(outline)
            }
            cardContent.addView(progressBar, LinearLayout.LayoutParams(-1, dp(9)))
            val detailsLabel = text("", 12f, muted).apply { setPadding(0, dp(8), 0, dp(7)) }
            cardContent.addView(detailsLabel)
            transferViews[id] = TransferViews(statusLabel, progressBar, detailsLabel)
            updateTransfer(item, showSpeeds, false)
            if (!stats.isNull("error")) cardContent.addView(text(I18n.message(stats.optString("error")), 12f, themeColor(M3R.attr.colorError, getColor(R.color.app_error))))
            if (isSelected) { card.strokeWidth = dp(2); card.setStrokeColor(ColorStateList.valueOf(accentContainer)) }
            if (id >= 0 && animatedCards.add(id)) {
                card.alpha = 0f
                card.translationY = dp(12).toFloat()
                card.animate().alpha(1f).translationY(0f).setDuration(260).setStartDelay((list.childCount * 35L).coerceAtMost(180L)).setInterpolator(android.view.animation.DecelerateInterpolator()).start()
            }
            card.setOnLongClickListener {
                if (id >= 0) {
                    if (isSelected && check != null) removeSelection(id, check)
                    else { selectedTorrents.add(id); previous = ""; render() }
                }
                true
            }
            val controls = row(); controls.addWeighted(button(if (paused) I18n.text(R.string.ui_resume) else I18n.text(R.string.ui_paused), primary = !paused) { cmd(if (paused) "resume" else "pause", id = id) }.apply { isEnabled = TransferService.running && id >= 0 }); controls.addWeighted(button(I18n.text(R.string.ui_files)) { openDownloadFolder(name) }.apply { isEnabled = finished }); cardContent.addView(controls)
            list.addView(card, LinearLayout.LayoutParams(-1,-2).apply { bottomMargin = dp(10) })
        }
        if (list.childCount == 0) {
            val empty = col().apply { gravity = Gravity.CENTER; setPadding(dp(20), dp(32), dp(20), dp(32)) }
            empty.addView(ImageView(this).apply {
                setImageResource(R.mipmap.ic_launcher)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LinearLayout.LayoutParams(dp(64), dp(64)).apply { bottomMargin = dp(18) })
            empty.addView(text(if (array.length() == 0) I18n.text(R.string.ui_no_transfers_yet) else I18n.text(R.string.ui_nothing_found), 18f, getColor(R.color.app_text)).apply {
                gravity = Gravity.CENTER
                typeface = Typeface.DEFAULT_BOLD
            })
            empty.addView(text(if (array.length() == 0) I18n.text(R.string.ui_add_a_magnet_link_or_choose_a_torrent_file) else I18n.text(R.string.ui_this_category_is_empty_for_now), 14f, muted).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(8), 0, 0)
            })
            list.addView(empty, LinearLayout.LayoutParams(-1, dp(280)))
            Motion.reveal(empty, 8f)
        }
    }
    private fun updateTransfer(item: JSONObject, showSpeeds: Boolean, animate: Boolean = true) {
        val views = transferViews[item.optInt("id", -1)] ?: return
        val stats = item.optJSONObject("stats") ?: JSONObject()
        val state = stats.optString("state", "initializing").lowercase(Locale.ROOT)
        val display = when {
            state == "paused" -> I18n.text(R.string.ui_paused)
            state == "error" -> I18n.text(R.string.ui_error)
            stats.optBoolean("finished") -> I18n.text(R.string.ui_seeding)
            state == "initializing" -> I18n.text(R.string.ui_preparing)
            else -> I18n.text(R.string.ui_downloading)
        }
        val done = stats.optLong("progress_bytes")
        val total = stats.optLong("total_bytes")
        val percent = if (total > 0) (done.toDouble() / total * 100).coerceIn(0.0, 100.0) else 0.0
        views.state.text = "$display  ·  ${String.format(Locale.US, "%.1f", percent)}%"
        views.progress.setProgress((percent * 10).toInt(), animate && android.animation.ValueAnimator.areAnimatorsEnabled())
        val live = stats.optJSONObject("live")
        val down = live?.optJSONObject("download_speed")?.optString("human_readable").orEmpty()
        val up = live?.optJSONObject("upload_speed")?.optString("human_readable").orEmpty()
        views.details.text = "${fmt(done)} / ${fmt(total)}  ·  ↑ ${fmt(stats.optLong("uploaded_bytes"))}" +
            if (showSpeeds && (down.isNotBlank() || up.isNotBlank())) "\n↓ $down  ↑ $up" else ""
    }

    private fun shareSelected() {
        val array = try { JSONArray(TransferService.snapshot) } catch (_: Exception) { JSONArray() }
        val links = (0 until array.length()).map { array.getJSONObject(it) }
            .filter { selectedTorrents.contains(it.optInt("id", -1)) }
            .mapNotNull { item ->
                val hash = item.optString("info_hash").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                "magnet:?xt=urn:btih:$hash&dn=${Uri.encode(item.optString("name", hash))}"
            }
        if (links.isEmpty()) { toast(I18n.text(R.string.ui_no_magnet_links_for_the_selected_torrents)); return }
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, links.joinToString("\n")), I18n.text(R.string.ui_share_magnet_link)))
    }
    private fun removeSelection(id: Int, indicator: View) {
        indicator.animate().alpha(0f).scaleX(.55f).scaleY(.55f).setDuration(150)
            .withEndAction {
                selectedTorrents.remove(id)
                previous = ""
                render()
            }.start()
    }
    private fun confirmDeleteSelected() {
        if (selectedTorrents.isEmpty()) return
        val array = try { JSONArray(TransferService.snapshot) } catch (_: Exception) { JSONArray() }
        val items = (0 until array.length()).map { array.getJSONObject(it) }.filter { selectedTorrents.contains(it.optInt("id", -1)) }
        val withFiles = SwitchMaterial(this)
        val content = col().apply { setPadding(dp(20), dp(12), dp(20), dp(8)); addView(text(I18n.text(R.string.ui_remove_items_size_torrent_s_from_the_list, items.size), 15f)); addView(row().apply { addView(text(I18n.text(R.string.ui_also_delete_downloaded_files), 15f), LinearLayout.LayoutParams(0, -2, 1f)); addView(withFiles) }) }
        MotionDialogBuilder(this).setTitle(I18n.text(R.string.ui_remove_selected_torrents)).setView(content)
            .setNegativeButton(I18n.text(R.string.ui_cancel), null)
            .setPositiveButton(I18n.text(R.string.ui_remove)) { _, _ -> items.forEach { cmd(if (withFiles.isChecked) "delete" else "forget", id = it.optInt("id", -1)) }; selectedTorrents.clear(); previous = "" }
            .show()
    }
    private fun openDownloadFolder(name: String) {
        val folder = TransferService.output(this)
        io.execute {
            val safeName = name.trim().replace('/', '_').replace('\\', '_')
            val candidates = folder.walkTopDown().filter { it.isFile && !it.name.endsWith(".parts", true) }.toList()
            val exact = candidates.firstOrNull { it.name.equals(safeName, true) }
            val grouped = candidates.filter { it.toRelativeString(folder).substringBefore(File.separator).equals(safeName, true) }
            val target = exact ?: grouped.maxByOrNull { it.length() }
            runOnUiThread {
                if (target == null) { toast(I18n.text(R.string.ui_file_not_found_in_the_download_folder_yet)); return@runOnUiThread }
                try {
                    val uri = androidx.core.content.FileProvider.getUriForFile(this, "$packageName.fileprovider", target)
                    val type = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(target.extension.lowercase(Locale.ROOT)) ?: "application/octet-stream"
                    val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    startActivity(Intent.createChooser(intent, I18n.text(R.string.ui_open_file)))
                } catch (_: android.content.ActivityNotFoundException) {
                    toast(I18n.text(R.string.ui_no_app_is_available_to_open_this_file_type))
                } catch (e: Exception) {
                    toast(I18n.text(R.string.ui_could_not_open_file_e_message_access_error, e.message ?: I18n.text(R.string.access_error)))
                }
            }
        }
    }
    private fun startDpiTrial(profile: String) {
        val intent = DpiTestService.intent(this, profile)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
        for (attempt in 0 until 60) {
            try {
                Socket().use { socket -> socket.connect(InetSocketAddress("127.0.0.1", DpiTestService.PORT), 120); return }
            } catch (_: Exception) {
                Thread.sleep(100)
            }
        }
        stopService(Intent(this, DpiTestService::class.java))
        throw IllegalStateException(I18n.text(R.string.ui_test_proxy_could_not_start))
    }
    private fun checkDpiTarget(target: String): Boolean {
        val connection = try {
            val proxy = Proxy(Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", DpiTestService.PORT))
            (URL(target).openConnection(proxy) as HttpURLConnection).apply {
                connectTimeout = 3500
                readTimeout = 3500
                instanceFollowRedirects = false
                requestMethod = "GET"
                setRequestProperty("Connection", "close")
            }
        } catch (_: Exception) { return false }
        return try { connection.responseCode in 100..599 } catch (_: Exception) { false } finally { connection.disconnect() }
    }
    private fun stopDpiTrial() {
        stopService(Intent(this, DpiTestService::class.java))
        for (attempt in 0 until 20) {
            val open = try { Socket().use { it.connect(InetSocketAddress("127.0.0.1", DpiTestService.PORT), 100); true } } catch (_: Exception) { false }
            if (!open) break
            try { Thread.sleep(100) } catch (_: InterruptedException) { Thread.currentThread().interrupt(); break }
        }
        try { Thread.sleep(250) } catch (_: InterruptedException) { Thread.currentThread().interrupt() }
    }
    private fun settings() {
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        val content = col()
        var selectedDpi = prefs.getBoolean("byedpi_enabled", false)
        fun addToggle(title: String, description: String, key: String, default: Boolean, deferSave: Boolean = false, onChange: (Boolean) -> Unit = {}) {
            val line = row().apply { gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(9), 0, dp(9)) }
            val labels = col()
            labels.addView(text(title, 14f).apply { typeface = Typeface.DEFAULT_BOLD })
            labels.addView(text(description, 12f, muted).apply { setPadding(0, dp(3), dp(8), 0) })
            line.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
            line.addView(SwitchMaterial(this).apply {
                isChecked = prefs.getBoolean(key, default)
                setOnCheckedChangeListener { _, value ->
                    if (deferSave) onChange(value) else prefs.edit().putBoolean(key, value).apply()
                    previous = ""
                }
            })
            content.addView(line)
        }
        addToggle(I18n.text(R.string.ui_keep_device_awake), I18n.text(R.string.ui_keep_transfers_running_while_the_screen_is_off), "awake", true)
        addToggle(I18n.text(R.string.ui_resume_on_launch), I18n.text(R.string.ui_resume_transfers_the_next_time_you_open_the_app), "auto_resume", true)
        addToggle(I18n.text(R.string.ui_add_links_automatically), I18n.text(R.string.ui_add_incoming_magnet_links_and_torrent_files_without_con), "auto_add_torrents", true)
        addToggle(I18n.text(R.string.ui_confirm_removal), I18n.text(R.string.ui_ask_whether_downloaded_files_should_also_be_deleted), "confirm_remove", true)
        addToggle(I18n.text(R.string.ui_show_transfer_speeds), I18n.text(R.string.ui_show_download_and_upload_speeds_on_torrent_cards), "show_speeds", true)
        addToggle(I18n.text(R.string.ui_stop_seeding_automatically), I18n.text(R.string.ui_pause_completed_torrents_when_the_download_finishes), "stop_seeding", false)

        content.addView(text(I18n.text(R.string.ui_accent_color), 16f).apply { typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL); setPadding(0, dp(12), 0, dp(4)) })
        content.addView(text(I18n.text(R.string.ui_system_uses_your_wallpaper_colors_on_android_12), 12f, muted))
        val colors = listOf("system" to I18n.text(R.string.ui_system), "blue" to I18n.text(R.string.ui_blue), "violet" to I18n.text(R.string.ui_violet), "green" to I18n.text(R.string.ui_green), "orange" to I18n.text(R.string.ui_orange), "pink" to I18n.text(R.string.ui_pink))
        val currentAccent = prefs.getString("accent_color", "system") ?: "system"
        val chips = ChipGroup(this).apply { isSingleSelection = true; isSelectionRequired = true; chipSpacingHorizontal = dp(6); chipSpacingVertical = dp(2) }
        colors.forEach { (key, label) ->
            val swatch = when (key) { "violet" -> 0xFFD0BCFF.toInt(); "green" -> 0xFFA8D5B3.toInt(); "orange" -> 0xFFFFB786.toInt(); "pink" -> 0xFFFFB1BE.toInt(); "blue" -> 0xFFB6C7FF.toInt(); else -> 0xFF8AB4F8.toInt() }
            chips.addView(Chip(this).apply {
                id = View.generateViewId()
                text = label; isCheckable = true; isChecked = key == currentAccent
                chipIcon = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(swatch) }
                chipIconSize = dp(12).toFloat(); isChipIconVisible = true
            })
        }
        content.addView(chips)
        val selectedAtOpen = chips.checkedChipId
        content.addView(text(I18n.text(R.string.language), 16f).apply { setPadding(0, dp(16), 0, dp(4)) })
        val languages = listOf("system", "ru", "en")
        val languageAtOpen = I18n.language(this)
        val languageSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf(I18n.text(R.string.language_system), "Русский", "English"))
            setSelection(languages.indexOf(languageAtOpen).coerceAtLeast(0))
            contentDescription = I18n.text(R.string.language)
        }
        content.addView(languageSpinner, LinearLayout.LayoutParams(-1, dp(48)))

        content.addView(text(I18n.text(R.string.ui_speed_limits_kib_s), 14f).apply { typeface = Typeface.DEFAULT_BOLD; setPadding(0, dp(12), 0, dp(4)) })
        content.addView(text(I18n.text(R.string.ui_0_means_unlimited_new_limits_apply_after_transfers_rest), 12f, muted))
        val limits = row().apply { setPadding(0, dp(8), 0, dp(8)) }
        fun limitInput(hintText: String, value: Long) = TextInputLayout(this).apply {
            hint = hintText; boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
            addView(TextInputEditText(this@MainActivity).apply { inputType = android.text.InputType.TYPE_CLASS_NUMBER; setText(value.toString()); setSingleLine(true) })
        }
        val downloadLayout = limitInput(I18n.text(R.string.ui_downloading), prefs.getLong("download_limit_kib", 0))
        val uploadLayout = limitInput(I18n.text(R.string.ui_upload), prefs.getLong("upload_limit_kib", 0))
        val downloadLimit = downloadLayout.editText as TextInputEditText
        val uploadLimit = uploadLayout.editText as TextInputEditText
        limits.addView(downloadLayout, LinearLayout.LayoutParams(0, dp(64), 1f).apply { marginEnd = dp(6) })
        limits.addView(uploadLayout, LinearLayout.LayoutParams(0, dp(64), 1f).apply { marginStart = dp(6) })
        content.addView(limits)

        content.addView(text(I18n.text(R.string.ui_built_in_dpi_bypass), 14f).apply { typeface = Typeface.DEFAULT_BOLD; setPadding(0, dp(12), 0, dp(4)) })
        content.addView(text(I18n.text(R.string.ui_local_byedpi_proxy_for_tcp_it_does_not_encrypt_traffic_), 12f, muted))
        addToggle(I18n.text(R.string.ui_use_byedpi), I18n.text(R.string.ui_route_tcp_transfers_through_the_local_proxy_applies_aft), "byedpi_enabled", false, deferSave = true) { selectedDpi = it }

        content.addView(text(I18n.text(R.string.ui_external_socks5_proxy), 14f).apply { typeface = Typeface.DEFAULT_BOLD; setPadding(0, dp(8), 0, dp(4)) })
        content.addView(text(I18n.text(R.string.ui_used_when_built_in_byedpi_is_off_udp_dht_are_not_proxie), 12f, muted))
        val proxyLayout = TextInputLayout(this).apply { hint = I18n.text(R.string.ui_socks5_host_port); boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE }
        val proxyInput = TextInputEditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            setSingleLine(true); setText(prefs.getString("socks_proxy_url", "") ?: "")
        }
        proxyLayout.addView(proxyInput)
        content.addView(proxyLayout, LinearLayout.LayoutParams(-1, dp(64)).apply { topMargin = dp(8) })
        content.addView(text(I18n.text(R.string.ui_sort_torrents), 14f).apply { typeface = Typeface.DEFAULT_BOLD; setPadding(0, dp(8), 0, dp(4)) })
        val sortSpinner = Spinner(this)
        sortSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, listOf(I18n.text(R.string.ui_date_added), I18n.text(R.string.ui_name), I18n.text(R.string.ui_completed_first))).also {
            it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        sortSpinner.setSelection(prefs.getInt("sort_mode", 0).coerceIn(0, 2))
        sortSpinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                sortMode = position
                prefs.edit().putInt("sort_mode", position).apply()
                previous = ""
            }
        }
        content.addView(sortSpinner, LinearLayout.LayoutParams(-1, dp(48)))

        val pm = getSystemService(PowerManager::class.java)
        content.addView(text(if (pm.isIgnoringBatteryOptimizations(packageName)) I18n.text(R.string.ui_battery_optimization_is_disabled) else I18n.text(R.string.ui_battery_optimization_may_limit_background_transfers), 12f, muted).apply { setPadding(0, dp(12), 0, dp(5)) })
        content.addView(button(I18n.text(R.string.ui_battery_settings)) { try { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } catch (_: Exception) { startActivity(Intent(Settings.ACTION_SETTINGS)) } }, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(5) })
        content.addView(button(I18n.text(R.string.ui_notification_settings)) {
            try { startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)) }
            catch (_: Exception) { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) }
        }, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(8) })
        content.addView(button(I18n.text(R.string.ui_app_system_settings)) { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) }, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(8) })
        content.addView(button(I18n.text(R.string.ui_export_a_file)) { exportPicker() }, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(8) })
        content.addView(text(I18n.text(R.string.ui_download_folder_transferservice_output_this_absolutepat, TransferService.output(this).absolutePath), 12f, muted).apply { setPadding(0, dp(12), 0, dp(4)) })

        val scroll = ScrollView(this).apply { isFillViewport = true; setPadding(dp(20), dp(4), dp(20), dp(4)); addView(content) }
        val dialog = MotionDialogBuilder(this)
            .setTitle(I18n.text(R.string.ui_settings))
            .setView(scroll)
            .setNegativeButton(I18n.text(R.string.ui_close), null)
            .setPositiveButton(I18n.text(R.string.ui_save), null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(accent)
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(muted)
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                fun readLimit(field: EditText): Long? {
                    val value = field.text.toString().trim().ifBlank { "0" }.toLongOrNull() ?: return null
                    return value.takeIf { it in 0L..100_000L }
                }
                val down = readLimit(downloadLimit)
                val up = readLimit(uploadLimit)
                val proxy = proxyInput.text?.toString()?.trim().orEmpty()
                if (down == null || up == null) {
                    downloadLimit.error = if (down == null) I18n.text(R.string.ui_enter_a_value_from_0_to_100000_kib_s) else null
                    uploadLimit.error = if (up == null) I18n.text(R.string.ui_enter_a_value_from_0_to_100000_kib_s) else null
                    return@setOnClickListener
                }
                if (proxy.isNotEmpty() && (!proxy.startsWith("socks5://", ignoreCase = true) || android.net.Uri.parse(proxy).host.isNullOrBlank() || android.net.Uri.parse(proxy).port !in 1..65535)) {
                    proxyLayout.error = I18n.text(R.string.ui_enter_socks5_host_port_or_leave_this_field_empty)
                    return@setOnClickListener
                }
                proxyLayout.error = null
                val proxyChanged = proxy != (prefs.getString("socks_proxy_url", "") ?: "")
                val dpiChanged = selectedDpi != prefs.getBoolean("byedpi_enabled", false)
                val changed = down != prefs.getLong("download_limit_kib", 0) || up != prefs.getLong("upload_limit_kib", 0) || proxyChanged || dpiChanged
                val colorChanged = chips.checkedChipId != selectedAtOpen
                val selectedLanguage = languages[languageSpinner.selectedItemPosition]
                val languageChanged = selectedLanguage != languageAtOpen
                val selectedAccent = colors.getOrNull((0 until chips.childCount).firstOrNull { chips.getChildAt(it).id == chips.checkedChipId } ?: 0)?.first ?: "system"
                prefs.edit().putLong("download_limit_kib", down).putLong("upload_limit_kib", up).putString("socks_proxy_url", proxy).putBoolean("byedpi_enabled", selectedDpi).putString("accent_color", selectedAccent).putString("app_language", selectedLanguage).apply()
                previous = ""
                dialog.dismiss()
                val applyColor = { if (colorChanged || languageChanged) {
                    intent = Intent(intent).setAction(Intent.ACTION_MAIN).setData(null)
                    recreate()
                } }
                if (changed && TransferService.running) {
                    val applyLimits = { cmd("restart"); applyColor() }
                    if (TransferService.searchingPeers) {
                        MotionDialogBuilder(this).setTitle(I18n.text(R.string.ui_apply_limits))
                            .setMessage(I18n.text(R.string.ui_the_service_will_restart_the_current_peer_search_will_b))
                            .setPositiveButton(I18n.text(R.string.ui_restart)) { _, _ -> applyLimits() }
                            .setNegativeButton(I18n.text(R.string.ui_later)) { _, _ -> applyColor() }.show()
                    } else applyLimits()
                } else applyColor()
            }
        }
        dialog.show()
    }
    private fun exportPicker() {
        val base = TransferService.output(this)
        io.execute {
            val files = base.walkTopDown().filter { it.isFile }.take(1000).toList()
            runOnUiThread { if (files.isEmpty()) toast(I18n.text(R.string.ui_no_files_yet)) else MotionDialogBuilder(this).setTitle(I18n.text(R.string.ui_export_a_file)).setItems(files.map { it.relativeTo(base).path }.toTypedArray()) { _, i -> exportFile = files[i]; startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/octet-stream").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE, files[i].name), 11) }.show() }
        }
    }
    @Deprecated("Legacy result API") override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        if (requestCode == 10) importTorrent(uri)
        if (requestCode == 11) { val file = exportFile ?: return; io.execute { try { val out = contentResolver.openOutputStream(uri) ?: error(I18n.text(R.string.ui_could_not_open_the_file)); out.use { dest -> file.inputStream().use { it.copyTo(dest) } }; runOnUiThread { toast(I18n.text(R.string.ui_file_exported)) } } catch (e: Exception) { runOnUiThread { toast(e.message ?: I18n.text(R.string.ui_could_not_export_the_file)) } } } }
    }
}
