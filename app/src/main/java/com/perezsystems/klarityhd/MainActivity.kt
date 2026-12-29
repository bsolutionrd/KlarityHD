package com.perezsystems.klarityhd

import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.content.ContentValues
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.media.MediaMetadataRetriever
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
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.VideoEncoderSettings
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.math.max
import kotlin.math.min

class MainActivity : Activity() {

    private lateinit var prefs: SharedPreferences
    private lateinit var content: FrameLayout
    private val navButtons = mutableListOf<Button>()
    private var screen = "inicio"
    private var quality = "Estado HD"
    private var selectedUri: Uri? = null
    private var selectedIsVideo = false
    private var selectedName = ""
    private var selectedSize = 0L
    private var previewBitmap: Bitmap? = null
    private var resultUri: Uri? = null
    private var resultLabel = ""
    private var transformer: Transformer? = null
    private val handler = Handler(Looper.getMainLooper())

    // Paleta de la vista previa aprobada (negro + naranja del logo)
    private val dark get() = prefs.getString("theme", "Oscuro") != "Claro"
    private val bg get() = if (dark) Color.parseColor("#0A0A0C") else Color.parseColor("#F6F3EF")
    private val card get() = if (dark) Color.parseColor("#141418") else Color.WHITE
    private val line get() = if (dark) Color.parseColor("#26262E") else Color.parseColor("#E3DDD4")
    private val ink get() = if (dark) Color.WHITE else Color.parseColor("#17130E")
    private val mut get() = if (dark) Color.parseColor("#9A9AA5") else Color.parseColor("#6E675C")
    private val orange = Color.parseColor("#F5821F")
    private val red = Color.parseColor("#FF4D2E")

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun statusBarHeight(): Int {
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else dp(24)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("klarityhd", MODE_PRIVATE)
        quality = prefs.getString("quality", "Estado HD") ?: "Estado HD"
        if (quality == "HD 1080") quality = "Estado HD"
        buildUi()
        handleIncoming(intent)
        checkUpdate()
    }

    // ---------- Actualización dentro de la app ----------
    private fun checkUpdate() {
        thread {
            try {
                val json = java.net.URL(
                    "https://api.github.com/repos/bsolutionrd/KlarityHD/releases/latest"
                ).readText()
                val tag = Regex("\"tag_name\"\\s*:\\s*\"v?([0-9.]+)\"")
                    .find(json)?.groupValues?.get(1) ?: return@thread
                val apk = Regex("\"browser_download_url\"\\s*:\\s*\"([^\"]+\\.apk)\"")
                    .find(json)?.groupValues?.get(1) ?: return@thread
                val current = packageManager.getPackageInfo(packageName, 0).versionName ?: "0"
                fun parts(v: String) = v.split(".").map { it.toIntOrNull() ?: 0 }
                val newer = parts(tag).zip(parts(current) + listOf(0, 0, 0))
                    .firstOrNull { it.first != it.second }
                    ?.let { it.first > it.second } ?: false
                if (newer) runOnUiThread {
                    AlertDialog.Builder(this)
                        .setTitle("Actualización disponible")
                        .setMessage("KlarityHD $tag ya está disponible. ¿Actualizar ahora dentro de la app?")
                        .setPositiveButton("Actualizar") { _, _ -> downloadUpdate(apk, tag) }
                        .setNegativeButton("Después", null)
                        .show()
                }
            } catch (_: Exception) { }
        }
    }

    private fun downloadUpdate(url: String, version: String) {
        val dest = File(getExternalFilesDir(null), "KlarityHD-$version.apk")
        if (dest.exists()) dest.delete()
        val dm = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
        val id = dm.enqueue(
            DownloadManager.Request(Uri.parse(url))
                .setTitle("KlarityHD $version")
                .setDescription("Descargando actualización")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationUri(Uri.fromFile(dest))
        )
        Toast.makeText(this, "Descargando KlarityHD $version…", Toast.LENGTH_LONG).show()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1) != id) return
                unregisterReceiver(this)
                val uri = FileProvider.getUriForFile(
                    this@MainActivity, "com.perezsystems.klarityhd.fileprovider", dest)
                startActivity(Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            }
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(receiver, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
                Context.RECEIVER_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(receiver, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE))
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncoming(intent)
    }

    private fun handleIncoming(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND) {
            @Suppress("DEPRECATION")
            val uri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM) ?: return
            val type = intent.type ?: ""
            onPicked(uri, type.startsWith("video"))
        }
    }

    // ---------- UI base ----------
    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
        }
        // Encabezado con logo
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(16) + statusBarHeight(), dp(18), dp(6))
        }
        val logo = ImageView(this).apply {
            setImageResource(R.drawable.logo)
            layoutParams = LinearLayout.LayoutParams(dp(52), dp(52))
        }
        header.addView(logo)
        val titles = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }
        titles.addView(TextView(this).apply {
            text = "KlarityHD"; textSize = 24f; setTextColor(ink)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        })
        titles.addView(TextView(this).apply {
            text = "Estados nítidos, sin borrosidad"; textSize = 13f; setTextColor(mut)
        })
        header.addView(titles)
        root.addView(header)

        content = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        root.addView(content)

        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(if (dark) Color.parseColor("#101014") else Color.WHITE)
            setPadding(0, dp(6), 0, dp(8))
        }
        listOf("inicio" to "⌂\nInicio", "historial" to "◷\nHistorial", "ajustes" to "⚙\nAjustes")
            .forEach { (key, label) ->
                val b = Button(this).apply {
                    text = label; textSize = 13f; isAllCaps = false
                    setLineSpacing(0f, 1.15f); minHeight = dp(56)
                    background = null; stateListAnimator = null
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    setOnClickListener { show(key) }
                    tag = key
                }
                navButtons.add(b); nav.addView(b)
            }
        root.addView(nav)
        setContentView(root)
        show(screen)
    }

    private fun show(s: String) {
        screen = s
        navButtons.forEach { b ->
            val active = b.tag == s || (s in listOf("optimizar", "listo") && b.tag == "inicio")
            b.setTextColor(if (active) orange else mut)
        }
        content.removeAllViews()
        val scroll = ScrollView(this)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(10), dp(18), dp(24))
        }
        scroll.addView(col)
        content.addView(scroll)
        when (s) {
            "inicio" -> screenInicio(col)
            "optimizar" -> screenOptimizar(col)
            "listo" -> screenListo(col)
            "historial" -> screenHistorial(col)
            "ajustes" -> screenAjustes(col)
        }
    }

    private fun title(col: LinearLayout, text: String, size: Float = 26f) {
        col.addView(TextView(this).apply {
            this.text = text; textSize = size; setTextColor(ink)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setPadding(0, dp(6), 0, dp(10))
        })
    }

    private fun body(col: LinearLayout, text: String) {
        col.addView(TextView(this).apply {
            this.text = text; textSize = 15f; setTextColor(mut)
            setPadding(0, 0, 0, dp(16))
        })
    }

    private fun cardBg(stroke: Int = line): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(16).toFloat()
        setColor(card); setStroke(dp(1), stroke)
    }

    private fun primaryButton(label: String, onClick: () -> Unit): Button =
        Button(this).apply {
            text = label; textSize = 17f; isAllCaps = false
            setTextColor(Color.WHITE)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(red, orange)
            ).apply { cornerRadius = dp(14).toFloat() }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(58)
            ).apply { topMargin = dp(6); bottomMargin = dp(6) }
            setOnClickListener { onClick() }
        }

    private fun secondaryButton(label: String, onClick: () -> Unit): Button =
        Button(this).apply {
            text = label; textSize = 16f; isAllCaps = false
            setTextColor(ink)
            background = cardBg()
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(56)
            ).apply { topMargin = dp(6); bottomMargin = dp(6) }
            setOnClickListener { onClick() }
        }

    private fun chipRow(col: LinearLayout, options: List<String>, current: String, onPick: (String) -> Unit) {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        options.forEach { opt ->
            val on = opt == current
            row.addView(Button(this).apply {
                text = opt; textSize = 14f; isAllCaps = false
                setTextColor(if (on) Color.WHITE else mut)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(999).toFloat()
                    if (on) colors = intArrayOf(red, orange)
                    else { setColor(card); setStroke(dp(1), line) }
                    orientation = GradientDrawable.Orientation.LEFT_RIGHT
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(44)
                ).apply { rightMargin = dp(8) }
                setOnClickListener { onPick(opt) }
            })
        }
        col.addView(row)
    }

    // ---------- Pantallas ----------
    private fun screenInicio(col: LinearLayout) {
        title(col, "Sube tu estado\nen HD de verdad", 30f)
        body(col, "Elige una foto o video y KlarityHD lo prepara para que WhatsApp lo comprima lo menos posible.")

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(Triple("▣", "Foto", "JPG · PNG"), Triple("▶", "Video", "MP4 · hasta 60 s"))
            .forEachIndexed { i, (icon, name, sub) ->
                val c = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                    background = cardBg()
                    setPadding(dp(12), dp(22), dp(12), dp(22))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                        .apply { if (i == 0) rightMargin = dp(12) }
                    setOnClickListener { pick(i == 1) }
                }
                c.addView(TextView(this).apply { text = icon; textSize = 34f; setTextColor(ink); gravity = Gravity.CENTER })
                c.addView(TextView(this).apply {
                    text = name; textSize = 17f; setTextColor(ink); gravity = Gravity.CENTER
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                })
                c.addView(TextView(this).apply { text = sub; textSize = 13f; setTextColor(mut); gravity = Gravity.CENTER })
                row.addView(c)
            }
        col.addView(row)

        title(col, "Calidad del estado", 17f)
        chipRow(col, listOf("Estado HD", "Full HD+", "Original"), quality) {
            quality = it; prefs.edit().putString("quality", it).apply(); show("inicio")
        }
        col.addView(primaryButton("Elegir foto o video") { pick(null) })

        val how = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg()
            setPadding(dp(16), dp(16), dp(16), dp(16))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
        }
        how.addView(TextView(this).apply {
            text = "Cómo funciona"; textSize = 16f; setTextColor(ink)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        })
        how.addView(TextView(this).apply {
            text = "1. Eliges el archivo   2. Se optimiza   3. Lo compartes a tu estado"
            textSize = 14f; setTextColor(mut); setPadding(0, dp(6), 0, 0)
        })
        col.addView(how)
    }

    private fun screenOptimizar(col: LinearLayout) {
        title(col, "Antes / Después", 24f)
        val frame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(400)
            )
            background = cardBg()
            clipToOutline = true
        }
        val before = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
            alpha = 0.55f
        }
        val after = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = FrameLayout.LayoutParams(dp(160), ViewGroup.LayoutParams.MATCH_PARENT)
        }
        previewBitmap?.let { before.setImageBitmap(it); after.setImageBitmap(it) }
        frame.addView(before); frame.addView(after)
        frame.addView(badge("DESPUÉS · HD", Gravity.TOP or Gravity.START))
        frame.addView(badge("ANTES", Gravity.TOP or Gravity.END))
        col.addView(frame)

        val seek = SeekBar(this).apply {
            max = 100; progress = 50
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    val w = frame.width * p / 100
                    after.layoutParams = FrameLayout.LayoutParams(w, ViewGroup.LayoutParams.MATCH_PARENT)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        col.addView(seek)
        frame.post {
            after.layoutParams = FrameLayout.LayoutParams(frame.width / 2, ViewGroup.LayoutParams.MATCH_PARENT)
        }

        val (tw, th) = targetSize()
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(
            Triple("ORIGINAL", selectedName.ifEmpty { "Archivo" } + " · " + fmtSize(selectedSize), false),
            Triple("OPTIMIZADO · $quality", "${tw}×${th}", true)
        ).forEachIndexed { i, (t, v, hot) ->
            val c = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = cardBg(if (hot) orange else line)
                setPadding(dp(14), dp(14), dp(14), dp(14))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    .apply { if (i == 0) rightMargin = dp(12) }
            }
            c.addView(TextView(this).apply { text = t; textSize = 12f; setTextColor(if (hot) orange else mut) })
            c.addView(TextView(this).apply {
                text = v; textSize = 15f; setTextColor(ink)
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            })
            row.addView(c)
        }
        col.addView(row)

        val progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100; progress = 0; visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(14)
            ).apply { topMargin = dp(16) }
        }
        val status = TextView(this).apply {
            textSize = 14f; setTextColor(mut); gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(8))
        }
        col.addView(progress); col.addView(status)
        col.addView(primaryButton("Optimizar ahora") {
            optimize(progress, status)
        })
        col.addView(secondaryButton("Elegir otro archivo") { pick(null) })
    }

    private fun badge(text: String, gravity: Int): TextView = TextView(this).apply {
        this.text = text; textSize = 12f; setTextColor(Color.WHITE)
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(999).toFloat(); setColor(Color.argb(170, 0, 0, 0))
        }
        setPadding(dp(12), dp(6), dp(12), dp(6))
        layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, gravity
        ).apply { setMargins(dp(12), dp(12), dp(12), dp(12)) }
    }

    private fun screenListo(col: LinearLayout) {
        val check = TextView(this).apply {
            text = "✓"; textSize = 46f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR, intArrayOf(red, orange)
            ).apply { shape = GradientDrawable.OVAL }
            layoutParams = LinearLayout.LayoutParams(dp(92), dp(92)).apply {
                gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(24); bottomMargin = dp(16)
            }
        }
        col.addView(check)
        col.addView(TextView(this).apply {
            text = "¡Listo en HD!"; textSize = 28f; setTextColor(ink); gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        })
        col.addView(TextView(this).apply {
            text = resultLabel; textSize = 15f; setTextColor(mut); gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(20))
        })
        col.addView(primaryButton("Enviar a mi chat y reenviar") { shareToSelfChat() })
        col.addView(secondaryButton("Subir directo (editor baja calidad)") { shareToStatus() })
        val steps = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg()
            setPadding(dp(16), dp(16), dp(16), dp(16))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12); bottomMargin = dp(12) }
        }
        steps.addView(TextView(this).apply {
            text = "El truco de la calidad es REENVIAR:"; textSize = 16f; setTextColor(ink)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        })
        steps.addView(TextView(this).apply {
            text = "1. Toca «Enviar a mi chat y reenviar»: el archivo llega a tu propio chat de WhatsApp.\n" +
                "2. En tu chat, mantén presionado el archivo y toca la flecha de REENVIAR.\n" +
                "3. Elige «Mi estado» y envía. Al reenviar, WhatsApp no lo vuelve a comprimir.\n" +
                "No lo compartas desde la galería: compartir sí recomprime. Guarda tu número en Ajustes para el envío directo a tu chat."
            textSize = 15f; setTextColor(mut); setPadding(0, dp(8), 0, 0)
        })
        col.addView(steps)
        col.addView(secondaryButton("Optimizar otro") { show("inicio") })
    }

    private fun screenHistorial(col: LinearLayout) {
        title(col, "Historial", 24f)
        val items = (prefs.getString("history", "") ?: "")
            .split("\n").filter { it.isNotBlank() }
        if (items.isEmpty()) {
            val empty = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                background = cardBg()
                setPadding(dp(20), dp(48), dp(20), dp(48))
            }
            empty.addView(TextView(this).apply { text = "▦"; textSize = 44f; setTextColor(mut); gravity = Gravity.CENTER })
            empty.addView(TextView(this).apply {
                text = "Todavía no optimizas nada"; textSize = 18f; setTextColor(ink)
                gravity = Gravity.CENTER; typeface = android.graphics.Typeface.DEFAULT_BOLD
                setPadding(0, dp(12), 0, dp(6))
            })
            empty.addView(TextView(this).apply {
                text = "Tus fotos y videos en HD aparecerán aquí."
                textSize = 15f; setTextColor(mut); gravity = Gravity.CENTER
            })
            col.addView(empty)
            col.addView(primaryButton("Optimizar el primero") { pick(null) })
        } else {
            items.forEach { entry ->
                val parts = entry.split("|")
                val c = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = cardBg()
                    setPadding(dp(16), dp(14), dp(16), dp(14))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(10) }
                }
                c.addView(TextView(this).apply {
                    text = parts.getOrNull(0) ?: ""; textSize = 16f; setTextColor(ink)
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                })
                c.addView(TextView(this).apply {
                    text = parts.drop(1).joinToString(" · "); textSize = 13f; setTextColor(mut)
                })
                col.addView(c)
            }
            col.addView(secondaryButton("Borrar historial") {
                prefs.edit().remove("history").apply(); show("historial")
            })
        }
    }

    private fun screenAjustes(col: LinearLayout) {
        title(col, "Ajustes", 24f)
        fun toggleRow(name: String, desc: String, key: String, def: Boolean) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = cardBg()
                setPadding(dp(16), dp(16), dp(16), dp(16))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(12) }
            }
            val texts = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            texts.addView(TextView(this).apply {
                text = name; textSize = 16f; setTextColor(ink)
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            })
            texts.addView(TextView(this).apply { text = desc; textSize = 13f; setTextColor(mut) })
            row.addView(texts)
            row.addView(Switch(this).apply {
                isChecked = prefs.getBoolean(key, def)
                setOnCheckedChangeListener { _, v -> prefs.edit().putBoolean(key, v).apply() }
            })
            col.addView(row)
        }
        toggleRow("Calidad automática", "Elige la mejor calidad según el archivo", "auto", true)
        toggleRow("Guardar copia optimizada", "En la carpeta KlarityHD de tu galería", "copy", true)

        val numberCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg()
            setPadding(dp(16), dp(16), dp(16), dp(16))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
        numberCard.addView(TextView(this).apply {
            text = "Mi número de WhatsApp"; textSize = 16f; setTextColor(ink)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        })
        numberCard.addView(TextView(this).apply {
            text = "Con código de país, para enviar directo a tu propio chat. Ej.: 18498734960"
            textSize = 13f; setTextColor(mut); setPadding(0, dp(4), 0, dp(10))
        })
        val numberInput = EditText(this).apply {
            hint = "1849…"
            inputType = android.text.InputType.TYPE_CLASS_PHONE
            setText(prefs.getString("myNumber", "") ?: "")
            setTextColor(ink); setHintTextColor(mut)
            background = cardBg()
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        numberCard.addView(numberInput)
        numberCard.addView(primaryButton("Guardar número") {
            prefs.edit().putString("myNumber", numberInput.text.toString().trim()).apply()
            Toast.makeText(this, "Número guardado", Toast.LENGTH_SHORT).show()
        })
        col.addView(numberCard)

        val themeCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg()
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        themeCard.addView(TextView(this).apply {
            text = "Tema"; textSize = 16f; setTextColor(ink)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(12))
        })
        col.addView(themeCard)
        val themeHolder = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        themeCard.addView(themeHolder)
        chipRow(themeHolder, listOf("Oscuro", "Claro", "Sistema"),
            prefs.getString("theme", "Oscuro") ?: "Oscuro") {
            prefs.edit().putString("theme", it).apply()
            buildUi(); show("ajustes")
        }
        col.addView(TextView(this).apply {
            text = "KlarityHD 1.0.7 · Hecha por Perez Systems"
            textSize = 13f; setTextColor(mut); gravity = Gravity.CENTER
            setPadding(0, dp(24), 0, 0)
        })
    }

    // ---------- Elegir archivo ----------
    private var pickVideoOnly: Boolean? = null

    private fun pick(videoOnly: Boolean?) {
        pickVideoOnly = videoOnly
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = when (videoOnly) {
                true -> "video/*"
                false -> "image/*"
                null -> "*/*"
            }
            if (videoOnly == null) {
                putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/*", "video/*"))
            }
        }
        @Suppress("DEPRECATION")
        startActivityForResult(intent, 1001)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != 1001 || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        try {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: Exception) { }
        val type = contentResolver.getType(uri) ?: ""
        onPicked(uri, type.startsWith("video"))
    }

    private fun onPicked(uri: Uri, isVideo: Boolean) {
        selectedUri = uri
        selectedIsVideo = isVideo
        selectedName = queryName(uri)
        selectedSize = querySize(uri)
        previewBitmap = loadPreview(uri, isVideo)
        if (prefs.getBoolean("auto", true)) {
            // Calidad automática: Estado HD (video 720×1280 a 4 Mbps y 30 fps,
            // foto 1080×1920): es el formato que WhatsApp menos castiga al
            // recomprimir el estado. Archivos pequeños conservan su tamaño.
            quality = if (selectedSize in 1 until 900_000) "Original" else "Estado HD"
        }
        show("optimizar")
    }

    private fun queryName(uri: Uri): String {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) return c.getString(0) ?: "Archivo" }
        return uri.lastPathSegment ?: "Archivo"
    }

    private fun querySize(uri: Uri): Long {
        contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
            ?.use { c -> if (c.moveToFirst() && !c.isNull(0)) return c.getLong(0) }
        return 0L
    }

    private fun fmtSize(bytes: Long): String = when {
        bytes <= 0 -> "—"
        bytes < 1_000_000 -> "${bytes / 1000} KB"
        else -> String.format(Locale.US, "%.1f MB", bytes / 1_000_000.0)
    }

    private fun loadPreview(uri: Uri, isVideo: Boolean): Bitmap? = try {
        if (isVideo) {
            val r = MediaMetadataRetriever()
            r.setDataSource(this, uri)
            val bmp = r.getFrameAtTime(0)
            r.release()
            bmp
        } else {
            contentResolver.openInputStream(uri)?.use { input ->
                val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                BitmapFactory.decodeStream(input, null, opts)
            }
        }
    } catch (_: Exception) { null }

    private fun targetSize(): Pair<Int, Int> = when (quality) {
        "Full HD+" -> 1440 to 2560
        "Original" -> {
            val b = previewBitmap
            if (b != null) b.width to b.height else 1080 to 1920
        }
        // Estado HD: WhatsApp recomprime el estado a ~720p; entregarle ya
        // 720×1280 evita que su reescalado tosco destruya el detalle.
        else -> if (selectedIsVideo) 720 to 1280 else 1080 to 1920
    }

    // ---------- Optimizar ----------
    private fun optimize(progress: ProgressBar, status: TextView) {
        val uri = selectedUri ?: return
        progress.visibility = View.VISIBLE
        progress.isIndeterminate = selectedIsVideo.not()
        status.text = "Optimizando…"
        if (selectedIsVideo) optimizeVideo(uri, progress, status)
        else thread {
            try {
                val out = optimizeImage(uri)
                runOnUiThread { onOptimized(out, progress, status) }
            } catch (e: Exception) {
                runOnUiThread { onError(progress, status, e) }
            }
        }
    }

    private fun optimizeImage(uri: Uri): Uri {
        val raw = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            ?: throw IllegalStateException("No se pudo leer la imagen")
        val rotated = applyExif(uri, raw)
        val (tw, th) = targetSize()
        val canvasBmp = Bitmap.createBitmap(tw, th, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(canvasBmp)
        // Fondo desenfocado que rellena si la foto no es 9:16
        val bgScale = max(tw.toFloat() / rotated.width, th.toFloat() / rotated.height)
        val bgW = (rotated.width * bgScale).toInt(); val bgH = (rotated.height * bgScale).toInt()
        val bgBmp = Bitmap.createScaledBitmap(rotated, bgW, bgH, true)
        val small = Bitmap.createScaledBitmap(bgBmp, max(1, bgW / 24), max(1, bgH / 24), true)
        val blurred = Bitmap.createScaledBitmap(small, bgW, bgH, true)
        canvas.drawBitmap(blurred, (tw - bgW) / 2f, (th - bgH) / 2f, Paint(Paint.FILTER_BITMAP_FLAG))
        canvas.drawColor(Color.argb(70, 0, 0, 0))
        // Foto completa, sin recortar
        val fit = min(tw.toFloat() / rotated.width, th.toFloat() / rotated.height)
        val fw = (rotated.width * fit).toInt(); val fh = (rotated.height * fit).toInt()
        val fg = Bitmap.createScaledBitmap(rotated, fw, fh, true)
        canvas.drawBitmap(fg, (tw - fw) / 2f, (th - fh) / 2f, Paint(Paint.FILTER_BITMAP_FLAG))
        val sharp = sharpen(canvasBmp)

        val name = "KlarityHD_" + System.currentTimeMillis() + ".jpg"
        return if (prefs.getBoolean("copy", true)) {
            saveToGallery(sharp, name)
        } else {
            val f = File(cacheDir, name)
            FileOutputStream(f).use { sharp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            FileProvider.getUriForFile(this, "com.perezsystems.klarityhd.fileprovider", f)
        }
    }

    private fun applyExif(uri: Uri, bmp: Bitmap): Bitmap {
        val orientation = try {
            contentResolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) { ExifInterface.ORIENTATION_NORMAL }
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bmp
        val m = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
    }

    private fun sharpen(src: Bitmap): Bitmap {
        val w = src.width; val h = src.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        val result = pixels.copyOf()
        val amount = 0.55f
        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val i = y * w + x
                val c = pixels[i]
                var r = Color.red(c) * (1 + 4 * amount)
                var g = Color.green(c) * (1 + 4 * amount)
                var b = Color.blue(c) * (1 + 4 * amount)
                for (n in intArrayOf(i - 1, i + 1, i - w, i + w)) {
                    r -= Color.red(pixels[n]) * amount
                    g -= Color.green(pixels[n]) * amount
                    b -= Color.blue(pixels[n]) * amount
                }
                result[i] = Color.rgb(
                    r.toInt().coerceIn(0, 255),
                    g.toInt().coerceIn(0, 255),
                    b.toInt().coerceIn(0, 255)
                )
            }
        }
        out.setPixels(result, 0, w, 0, 0, w, h)
        return out
    }

    private fun saveToGallery(bmp: Bitmap, name: String): Uri {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= 29) {
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/KlarityHD")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("No se pudo guardar en la galería")
        contentResolver.openOutputStream(uri)?.use {
            bmp.compress(Bitmap.CompressFormat.JPEG, 92, it)
        }
        if (Build.VERSION.SDK_INT >= 29) {
            values.clear(); values.put(MediaStore.Images.Media.IS_PENDING, 0)
            contentResolver.update(uri, values, null, null)
        }
        return uri
    }

    private fun optimizeVideo(uri: Uri, progress: ProgressBar, status: TextView) {
        val (tw, th) = targetSize()
        val outFile = File(cacheDir, "KlarityHD_" + System.currentTimeMillis() + ".mp4")
        val edited = EditedMediaItem.Builder(MediaItem.fromUri(uri))
            .setFrameRate(30)
            .setEffects(
                Effects(
                    emptyList(),
                    listOf(
                        Presentation.createForWidthAndHeight(
                            tw, th, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
                        )
                    )
                )
            )
            .build()
        val t = Transformer.Builder(this)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setEncoderFactory(
                DefaultEncoderFactory.Builder(this)
                    .setRequestedVideoEncoderSettings(
                        VideoEncoderSettings.Builder()
                            .setBitrate(if (quality == "Estado HD") 6_000_000 else 8_000_000)
                            .build()
                    )
                    .build()
            )
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, result: ExportResult) {
                    val finalUri = try {
                        if (prefs.getBoolean("copy", true)) saveVideoToGallery(outFile)
                        else FileProvider.getUriForFile(
                            this@MainActivity,
                            "com.perezsystems.klarityhd.fileprovider", outFile
                        )
                    } catch (e: Exception) {
                        onError(progress, status, e); return
                    }
                    onOptimized(finalUri, progress, status, outFile.length())
                }

                override fun onError(
                    composition: Composition, result: ExportResult, exception: ExportException
                ) {
                    onError(progress, status, exception)
                }
            })
            .build()
        transformer = t
        t.start(edited, outFile.absolutePath)
        val holder = ProgressHolder()
        fun poll() {
            val state = t.getProgress(holder)
            if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                progress.isIndeterminate = false
                progress.progress = holder.progress
                status.text = "Optimizando video… ${holder.progress}%"
            }
            if (screen == "optimizar") handler.postDelayed({ poll() }, 400)
        }
        poll()
    }

    private fun saveVideoToGallery(file: File): Uri {
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, file.name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= 29) {
                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/KlarityHD")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }
        val uri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("No se pudo guardar el video")
        contentResolver.openOutputStream(uri)?.use { out ->
            file.inputStream().use { it.copyTo(out) }
        }
        if (Build.VERSION.SDK_INT >= 29) {
            values.clear(); values.put(MediaStore.Video.Media.IS_PENDING, 0)
            contentResolver.update(uri, values, null, null)
        }
        return uri
    }

    private fun onOptimized(uri: Uri, progress: ProgressBar, status: TextView, sizeOverride: Long = -1) {
        progress.visibility = View.GONE
        status.text = ""
        resultUri = uri
        val (tw, th) = targetSize()
        val size = if (sizeOverride > 0) sizeOverride else querySize(uri)
        resultLabel = "${tw}×${th} · $quality" +
            (if (size > 0) " · " + fmtSize(size) else "") +
            if (prefs.getBoolean("copy", true)) "\nGuardado en tu galería." else ""
        val date = SimpleDateFormat("d MMM yyyy, h:mm a", Locale("es")).format(Date())
        val entry = (if (selectedIsVideo) "Video" else "Foto") +
            "|$quality|${tw}×${th}|$date"
        val old = prefs.getString("history", "") ?: ""
        prefs.edit().putString("history", (entry + "\n" + old).trim()).apply()
        show("listo")
    }

    private fun onError(progress: ProgressBar, status: TextView, e: Exception) {
        progress.visibility = View.GONE
        status.text = "No se pudo optimizar: ${e.message ?: "error desconocido"}"
        Toast.makeText(this, "No se pudo optimizar el archivo", Toast.LENGTH_LONG).show()
    }

    // ---------- Compartir ----------
    // Dos vías que evitan el editor de WhatsApp (que recomprime y baja la calidad):
    // 1. Directo al estado: jid "status@broadcast".
    // 2. A tu propio chat: jid "<tu número>@s.whatsapp.net"; desde ahí reenvías
    //    a Mi estado y WhatsApp conserva el archivo ya optimizado.
    private fun shareToStatus() = shareToJid("status@broadcast")

    private fun shareToSelfChat() {
        val number = (prefs.getString("myNumber", "") ?: "").filter { it.isDigit() }
        if (number.length >= 10) shareToJid("$number@s.whatsapp.net")
        else shareToJid(null) // sin número guardado: WhatsApp muestra el selector, eliges tu chat
    }

    private fun shareToJid(jid: String?) {
        val uri = resultUri ?: return
        val type = if (selectedIsVideo) "video/mp4" else "image/jpeg"
        val base = Intent(Intent.ACTION_SEND).apply {
            this.type = type
            putExtra(Intent.EXTRA_STREAM, uri)
            if (jid != null) putExtra("jid", jid)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b")) {
            val targeted = Intent(base).setPackage(pkg)
            if (targeted.resolveActivity(packageManager) != null) {
                try {
                    startActivity(targeted)
                    return
                } catch (_: Exception) { }
            }
        }
        startActivity(Intent.createChooser(base, "Compartir en mi estado"))
    }

    override fun onDestroy() {
        transformer?.cancel()
        super.onDestroy()
    }
}
