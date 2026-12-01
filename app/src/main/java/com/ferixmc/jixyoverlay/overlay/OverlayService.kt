package com.ferixmc.jixyoverlay.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import android.content.pm.ServiceInfo
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import com.ferixmc.jixyoverlay.MainActivity
import com.ferixmc.jixyoverlay.R
import com.ferixmc.jixyoverlay.accessibility.ScreenshotBridge
import com.ferixmc.jixyoverlay.ai.GroqClient
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class OverlayService : Service() {
    companion object {
        const val ACTION_ADD_ATTACHMENT = "com.ferixmc.jixyoverlay.ADD_ATTACHMENT"
        private const val CHANNEL_ID = "jixys_overlay_running"
        private const val NOTIFICATION_ID = 201
    }

    private enum class CaptureMode { AI, TRANSLATE }
    private lateinit var windowManager: WindowManager
    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var bubble: View? = null
    private var menu: LinearLayout? = null
    private var chatRoot: ComposeView? = null
    private var cropRoot: LinearLayout? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var menuParams: WindowManager.LayoutParams? = null
    private var chatParams: WindowManager.LayoutParams? = null
    private var cropParams: WindowManager.LayoutParams? = null
    private val chatMessages = mutableStateListOf(ChatMessage(0L, "JixyGPT", "Halo, aku JixyGPT. Apa yang ingin kamu tanyakan?"))
    private val selectedAttachment = mutableStateOf<Bitmap?>(null)
    private var nextChatMessageId = 1L
    private var statusMessageId: Long? = null
    private var opacity = 0.9f
    private var selectedMode = CaptureMode.AI
    private var conversation = mutableListOf<Pair<String, String>>()

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        startAsForeground()
        showBubble()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_ADD_ATTACHMENT && intent.data != null) loadAttachment(intent.data!!)
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        removeWindow(cropRoot); cropRoot = null
        removeWindow(chatRoot); chatRoot = null
        chatParams = null
        removeWindow(menu); menu = null
        removeWindow(bubble); bubble = null
        selectedAttachment.value?.let { if (!it.isRecycled) it.recycle() }
        selectedAttachment.value = null
        chatMessages.clear()
        scope.cancel()
        main.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun startAsForeground() {
        val channel = NotificationChannel(CHANNEL_ID, "Jixys Overlay", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        val openApp = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("Jixys Overlay aktif")
            .setContentText("Ketuk bubble J untuk membuka alat AI.")
            .setContentIntent(openApp)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun windowParams(width: Int, height: Int, flags: Int, gravity: Int = Gravity.TOP or Gravity.START): WindowManager.LayoutParams =
        WindowManager.LayoutParams(width, height, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, flags, PixelFormat.TRANSLUCENT).apply { this.gravity = gravity; x = dp(14); y = dp(160) }

    private inner class DraggableBubbleView : View(this@OverlayService) {
        private val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0, 229, 255) }
        private val letterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 15, 15)
            textSize = dp(21).toFloat()
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val centerX = width / 2f
            val centerY = height / 2f
            canvas.drawCircle(centerX, centerY, min(width, height) / 2f, circlePaint)
            canvas.drawText("J", centerX, centerY - (letterPaint.ascent() + letterPaint.descent()) / 2f, letterPaint)
        }

        override fun performClick(): Boolean {
            super.performClick()
            return true
        }
    }

    private fun showBubble() {
        if (bubble != null || !Settings.canDrawOverlays(this)) return
        val view = DraggableBubbleView().apply {
            alpha = opacity
            elevation = dp(10).toFloat()
            contentDescription = "Buka Jixys Overlay"
        }
        view.setOnClickListener { toggleMenu() }
        val params = windowParams(dp(56), dp(56), WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
        val touchSlop = dp(7)
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var moved = false
        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> { downX = event.rawX; downY = event.rawY; startX = params.x; startY = params.y; moved = false; true }
                MotionEvent.ACTION_MOVE -> {
                    if (abs(event.rawX - downX) > touchSlop || abs(event.rawY - downY) > touchSlop) moved = true
                    params.x = startX + (event.rawX - downX).toInt()
                    params.y = (startY + (event.rawY - downY).toInt()).coerceIn(0, resources.displayMetrics.heightPixels - dp(70))
                    runCatching { windowManager.updateViewLayout(view, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (moved) {
                        val screenWidth = resources.displayMetrics.widthPixels
                        params.x = if (params.x + view.width / 2 < screenWidth / 2) dp(8) else screenWidth - view.width - dp(8)
                        runCatching { windowManager.updateViewLayout(view, params) }
                    } else view.performClick()
                    true
                }
                else -> true
            }
        }
        bubble = view; bubbleParams = params
        runCatching { windowManager.addView(view, params) }.onFailure { bubble = null; bubbleParams = null }
    }

    private fun toggleMenu() { if (menu == null) showMenu() else hideMenu() }

    private fun showMenu() {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(12))
            background = rounded(Color.rgb(30, 30, 30), dp(22))
            elevation = dp(16).toFloat()
        }
        val title = TextView(this).apply { text = "Jixys tools"; textSize = 17f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD }
        panel.addView(title)
        val alphaLabel = TextView(this).apply { text = "Opacity   ${ (opacity * 100).toInt() }%"; textSize = 12f; setTextColor(Color.LTGRAY); setPadding(0, dp(10), 0, 0) }
        panel.addView(alphaLabel)
        val slider = SeekBar(this).apply { max = 75; progress = ((opacity - .25f) * 100).toInt().coerceIn(0, 75); progressTintList = android.content.res.ColorStateList.valueOf(Color.rgb(0, 229, 255)); thumbTintList = android.content.res.ColorStateList.valueOf(Color.rgb(0, 229, 255)) }
        slider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                opacity = .25f + progress / 100f
                bubble?.alpha = opacity
                alphaLabel.text = "Opacity   ${(opacity * 100).toInt()}%"
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })
        panel.addView(slider)
        panel.addView(toolButton("Crop AI", "Pilih area layar untuk dianalisis.") { hideMenu(); beginCapture(CaptureMode.AI) })
        panel.addView(toolButton("Translate", "Pilih area teks untuk diterjemahkan.") { hideMenu(); beginCapture(CaptureMode.TRANSLATE) })
        panel.addView(toolButton("JixyGPT", "Buka chat dan lampirkan gambar.") { hideMenu(); showChat() })
        panel.addView(toolButton("Tutup bubble", "Hentikan overlay.") { stopSelf() })
        val screenWidth = resources.displayMetrics.widthPixels
        val panelWidth = dp(252)
        val params = windowParams(panelWidth, WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
        params.x = if ((bubbleParams?.x ?: 0) + dp(65) > screenWidth / 2) max(dp(6), (bubbleParams?.x ?: 0) - panelWidth) else min(screenWidth - panelWidth - dp(6), (bubbleParams?.x ?: 0) + dp(64))
        params.y = (bubbleParams?.y ?: dp(160)).coerceAtMost(resources.displayMetrics.heightPixels - dp(330))
        menu = panel; menuParams = params
        runCatching { windowManager.addView(panel, params) }.onFailure { menu = null; menuParams = null }
    }

    private fun toolButton(label: String, hint: String, action: () -> Unit) = TextView(this).apply {
        text = label
        contentDescription = hint
        textSize = 15f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(13), 0, dp(10), 0)
        background = rounded(Color.rgb(48, 51, 53), dp(14))
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(46)).apply { topMargin = dp(7) }
        layoutParams = lp
        setOnClickListener { action() }
    }

    private fun hideMenu() { removeWindow(menu); menu = null; menuParams = null }

    private fun showChat() {
        if (chatRoot != null) return
        val screenWidth = resources.displayMetrics.widthPixels
        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        val screenHeight = resources.displayMetrics.heightPixels
        val maxWidth = (screenWidth - dp(24)).coerceAtLeast(1)
        val maxHeight = (screenHeight - dp(24)).coerceAtLeast(1)
        val minWidth = min(dp(260), maxWidth)
        val minHeight = min(dp(300), maxHeight)
        val width = min(dp(360), maxWidth).coerceAtLeast(minWidth)
        val height = min(dp(460), maxHeight).coerceAtLeast(minHeight)
        val root = ComposeView(this).apply {
            elevation = dp(18).toFloat()
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                ChatOverlay(
                    messages = chatMessages,
                    selectedImage = selectedAttachment.value,
                    onSend = ::sendTypedMessage,
                    onPickImage = ::launchImagePicker,
                    onClose = ::closeChat,
                    onFocusChanged = ::setChatFocusable,
                    onInteractionStart = { setChatTouchModal(true) },
                    onDrag = { dx, dy -> moveChatWindow(dx, dy) },
                    onInteractionEnd = { setChatTouchModal(false) },
                    onResize = { dx, dy -> resizeChatWindow(dx, dy) }
                )
            }
        }
        val params = windowParams(width, height, flags).apply {
            gravity = Gravity.TOP or Gravity.START
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            x = ((bubbleParams?.x ?: dp(8)) + dp(64)).coerceIn(0, (screenWidth - width).coerceAtLeast(0))
            y = ((bubbleParams?.y ?: dp(150)) - dp(80)).coerceIn(0, (screenHeight - height).coerceAtLeast(0))
        }
        chatRoot = root
        chatParams = params
        runCatching { windowManager.addView(root, params) }.onFailure {
            root.disposeComposition()
            chatRoot = null
            chatParams = null
            toast("Tidak dapat membuka jendela chat.")
        }
    }

    private fun setChatFocusable(focused: Boolean) {
        val root = chatRoot ?: return
        val params = chatParams ?: return
        val updatedFlags = if (focused) {
            params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
        } else {
            params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        if (updatedFlags != params.flags) {
            params.flags = updatedFlags
            runCatching { windowManager.updateViewLayout(root, params) }
        }
    }

    private fun setChatTouchModal(interacting: Boolean) {
        val root = chatRoot ?: return
        val params = chatParams ?: return
        val updatedFlags = if (interacting) {
            params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL.inv()
        } else {
            params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        }
        if (updatedFlags != params.flags) {
            params.flags = updatedFlags
            runCatching { windowManager.updateViewLayout(root, params) }
        }
    }

    private fun moveChatWindow(deltaX: Float, deltaY: Float) {
        val root = chatRoot ?: return
        val params = chatParams ?: return
        val metrics = resources.displayMetrics
        params.x = (params.x + deltaX.roundToInt()).coerceIn(0, (metrics.widthPixels - params.width).coerceAtLeast(0))
        params.y = (params.y + deltaY.roundToInt()).coerceIn(0, (metrics.heightPixels - params.height).coerceAtLeast(0))
        runCatching { windowManager.updateViewLayout(root, params) }
    }

    private fun resizeChatWindow(deltaX: Float, deltaY: Float) {
        val root = chatRoot ?: return
        val params = chatParams ?: return
        val metrics = resources.displayMetrics
        val maxWidth = (metrics.widthPixels - dp(16)).coerceAtLeast(1)
        val maxHeight = (metrics.heightPixels - dp(24)).coerceAtLeast(1)
        val minWidth = min(dp(260), maxWidth)
        val minHeight = min(dp(300), maxHeight)
        params.width = (params.width + deltaX.roundToInt()).coerceIn(minWidth, maxWidth)
        params.height = (params.height + deltaY.roundToInt()).coerceIn(minHeight, maxHeight)
        params.x = params.x.coerceIn(0, (metrics.widthPixels - params.width).coerceAtLeast(0))
        params.y = params.y.coerceIn(0, (metrics.heightPixels - params.height).coerceAtLeast(0))
        runCatching { windowManager.updateViewLayout(root, params) }
    }

    private fun closeChat() {
        try { (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(chatRoot?.windowToken, 0) } catch (_: Exception) { }
        removeWindow(chatRoot)
        chatRoot = null
        chatParams = null
    }

    private fun launchImagePicker() {
        val intent = Intent(this, com.ferixmc.jixyoverlay.AttachmentPickerActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { startActivity(intent) } catch (_: Exception) { toast("Pemilih gambar tidak tersedia.") }
    }

    private fun loadAttachment(uri: Uri) {
        scope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                try { contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it) } }
                catch (_: FileNotFoundException) { null }
                catch (_: SecurityException) { null }
            }
            if (bitmap == null) { toast("Gambar tidak dapat dibaca. Pilih ulang lampiran."); return@launch }
            selectedAttachment.value?.let { if (!it.isRecycled) it.recycle() }
            selectedAttachment.value = bitmap
            showChat()
        }
    }

    private fun sendTypedMessage(text: String) {
        val image = selectedAttachment.value
        if (text.isBlank() && image == null) { toast("Tulis pesan atau lampirkan gambar terlebih dahulu."); return }
        selectedAttachment.value = null
        sendToGroq(text, image)
    }

    private fun sendToGroq(prompt: String, image: Bitmap?) {
        showChat()
        val userPrompt = if (prompt.isBlank()) "Jelaskan gambar ini." else prompt
        appendChat("Kamu", userPrompt)
        val responseId = appendChat("JixyGPT", "Berpikir…", isLoading = true)
        val history = conversation.toList()
        scope.launch {
            try {
                val answer = withContext(Dispatchers.IO) { GroqClient.generate(prompt, image, history) }
                conversation.add("user" to userPrompt)
                conversation.add("assistant" to answer)
                replaceChatMessage(responseId, answer)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                replaceChatMessage(responseId, "Tidak berhasil: ${e.message ?: "kesalahan jaringan"}")
            } finally {
                if (image != null && !image.isRecycled) image.recycle()
            }
        }
    }

    private fun appendChat(speaker: String, text: String, isLoading: Boolean = false): Long {
        val id = nextChatMessageId++
        chatMessages.add(ChatMessage(id, speaker, text, isLoading))
        if (speaker == "JixyGPT" && !isLoading) statusMessageId = id
        return id
    }

    private fun replaceThinking(answer: String) {
        val id = statusMessageId
        statusMessageId = null
        if (id == null) {
            appendChat("JixyGPT", answer)
        } else {
            replaceChatMessage(id, answer)
        }
    }

    private fun replaceChatMessage(id: Long, text: String) {
        val index = chatMessages.indexOfFirst { it.id == id }
        if (index < 0) {
            appendChat("JixyGPT", text)
        } else {
            chatMessages[index] = chatMessages[index].copy(text = text, isLoading = false)
        }
    }

    private fun beginCapture(mode: CaptureMode) {
        selectedMode = mode
        toast("Meminta screenshot sistem…")
        ScreenshotBridge.request { bitmap, error ->
            if (bitmap == null) toast(error ?: "Screenshot gagal.") else showCropSelector(bitmap)
        }
    }

    private fun showCropSelector(bitmap: Bitmap) {
        if (cropRoot != null) { if (!bitmap.isRecycled) bitmap.recycle(); return }
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.rgb(15, 15, 15)) }
        val selection = CropSelectionView(this, bitmap).apply { setBackgroundColor(Color.rgb(15, 15, 15)) }
        root.addView(selection, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        val footer = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12), dp(10), dp(12), dp(10)); setBackgroundColor(Color.rgb(24, 26, 27)) }
        val cancel = toolButton("Batal", "Batalkan crop.") { closeCrop(bitmap) }.apply { gravity = Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f).apply { rightMargin = dp(8) } }
        val use = toolButton(if (selectedMode == CaptureMode.AI) "Kirim ke AI" else "Terjemahkan", "Gunakan area terpilih.") {
            val crop = selection.croppedBitmap()
            if (crop == null) toast("Tarik pada gambar untuk memilih area terlebih dahulu.")
            else { closeCrop(bitmap); processCrop(crop, selectedMode) }
        }.apply { gravity = Gravity.CENTER; setTextColor(Color.rgb(0, 229, 255)); layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f) }
        footer.addView(cancel); footer.addView(use)
        root.addView(footer)
        val params = WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP or Gravity.START; x = 0; y = 0 }
        cropRoot = root; cropParams = params
        runCatching { windowManager.addView(root, params) }.onFailure { cropRoot = null; cropParams = null; if (!bitmap.isRecycled) bitmap.recycle(); toast("Tidak dapat membuka pemilih crop.") }
    }

    private fun closeCrop(bitmap: Bitmap) {
        removeWindow(cropRoot); cropRoot = null; cropParams = null
        if (!bitmap.isRecycled) bitmap.recycle()
    }

    private fun processCrop(crop: Bitmap, mode: CaptureMode) {
        if (mode == CaptureMode.AI) {
            showChat()
            sendToGroq("Analisis area layar ini. Jelaskan isinya dan bantu jawab jika ada pertanyaan atau soal yang terlihat.", crop)
            return
        }
        showChat()
        appendChat("JixyGPT", "Membaca teks pada area yang dipilih…")
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        recognizer.process(InputImage.fromBitmap(crop, 0))
            .addOnSuccessListener { result ->
                val text = result.text.trim()
                recognizer.close()
                if (crop.isRecycled.not()) crop.recycle()
                if (text.isBlank()) {
                    replaceThinking("Tidak menemukan teks yang dapat dibaca pada area ini.")
                    return@addOnSuccessListener
                }
                val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("Jixys recognized text", text))
                replaceThinking("Teks terdeteksi dan disalin. Meminta terjemahan…")
                sendToGroq("Terjemahkan teks berikut ke bahasa Indonesia. Pertahankan nama, angka, dan format yang relevan:\n\n$text", null)
            }
            .addOnFailureListener { error ->
                recognizer.close()
                if (!crop.isRecycled) crop.recycle()
                replaceThinking("OCR gagal: ${error.message ?: "kesalahan ML Kit"}")
            }
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    private fun rounded(color: Int, radius: Int): GradientDrawable = GradientDrawable().apply { setColor(color); cornerRadius = radius.toFloat() }
    private fun removeWindow(view: View?) { if (view != null) runCatching { if (view.isAttachedToWindow) windowManager.removeView(view) } }

    private inner class CropSelectionView(context: Context, private val bitmap: Bitmap) : View(context) {
        private val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val shadePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x99000000.toInt() }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0, 229, 255); style = Paint.Style.STROKE; strokeWidth = dp(2).toFloat() }
        private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = dp(16).toFloat(); textAlign = Paint.Align.CENTER }
        private val imageRect = RectF()
        private val boundsRect = RectF()
        private var startX = -1f; private var startY = -1f; private var endX = -1f; private var endY = -1f
        private var imageScale = 1f; private var offsetX = 0f; private var offsetY = 0f

        init {
            isClickable = true
            contentDescription = "Screenshot. Tarik untuk memilih area yang akan diproses."
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            imageScale = min(width.toFloat() / bitmap.width, height.toFloat() / bitmap.height)
            val drawWidth = bitmap.width * imageScale; val drawHeight = bitmap.height * imageScale
            offsetX = (width - drawWidth) / 2f; offsetY = (height - drawHeight) / 2f
            imageRect.set(offsetX, offsetY, offsetX + drawWidth, offsetY + drawHeight)
            canvas.drawBitmap(bitmap, null, imageRect, imagePaint)
            canvas.drawRect(imageRect, shadePaint)
            val rect = selectionRect()
            if (rect != null) {
                val save = canvas.save()
                canvas.clipRect(rect)
                canvas.drawBitmap(bitmap, null, imageRect, imagePaint)
                canvas.restoreToCount(save)
                canvas.drawRect(rect, borderPaint)
            } else {
                canvas.drawText("Tarik untuk memilih area", width / 2f, height / 2f, hintPaint)
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.action) {
                MotionEvent.ACTION_DOWN -> { startX = event.x; startY = event.y; endX = event.x; endY = event.y; invalidate(); return true }
                MotionEvent.ACTION_MOVE -> { endX = event.x; endY = event.y; invalidate(); return true }
                MotionEvent.ACTION_UP -> {
                    endX = event.x; endY = event.y
                    if (abs(endX - startX) < dp(8) && abs(endY - startY) < dp(8)) performClick()
                    invalidate(); return true
                }
            }
            return true
        }

        override fun performClick(): Boolean {
            super.performClick()
            announceForAccessibility("Tarik untuk memilih area screenshot.")
            return true
        }

        private fun selectionRect(): RectF? {
            if (startX < 0 || abs(endX - startX) < dp(8) || abs(endY - startY) < dp(8)) return null
            boundsRect.set(min(startX, endX), min(startY, endY), max(startX, endX), max(startY, endY))
            return boundsRect.takeIf { it.intersect(offsetX, offsetY, offsetX + bitmap.width * imageScale, offsetY + bitmap.height * imageScale) }
        }

        fun croppedBitmap(): Bitmap? {
            val rect = selectionRect() ?: return null
            val left = ((rect.left - offsetX) / imageScale).toInt().coerceIn(0, bitmap.width - 1)
            val top = ((rect.top - offsetY) / imageScale).toInt().coerceIn(0, bitmap.height - 1)
            val right = ((rect.right - offsetX) / imageScale).toInt().coerceIn(left + 1, bitmap.width)
            val bottom = ((rect.bottom - offsetY) / imageScale).toInt().coerceIn(top + 1, bitmap.height)
            return Bitmap.createBitmap(bitmap, left, top, right - left, bottom - top)
        }
    }
}
