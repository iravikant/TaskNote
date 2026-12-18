package com.tasknote

import android.animation.ValueAnimator
import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.*
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.*
import kotlin.math.abs

/**
 * The floating shortcut: a draggable orb over other apps. Tapping it opens a glass menu that grows
 * out of the orb, dims the screen behind it, and closes again with a tap outside, on an item, or on a drag.
 */
class FloatingService : Service() {
    private val windows by lazy { getSystemService(WindowManager::class.java) }
    private val prefs by lazy { getSharedPreferences("floating", MODE_PRIVATE) }
    private var button: View? = null
    private var buttonParams: WindowManager.LayoutParams? = null
    /** The whole open menu lives in ONE window: child 0 is the dim, 1 the panel, 2 a copy of the orb. */
    private var overlay: FrameLayout? = null
    private var closing = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("float", "Floating shortcut", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).putExtra("tab", "Settings"), PendingIntent.FLAG_IMMUTABLE)
        val note = Notification.Builder(this, "float").setSmallIcon(android.R.drawable.ic_menu_add)
            .setContentTitle("TaskNote shortcut is on").setContentText("Tap to change settings").setContentIntent(open).build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(1, note)
        if (Settings.canDrawOverlays(this) && prefs.getBoolean("on", false)) show() else stopSelf()
        return START_STICKY
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun params(width: Int, height: Int) = WindowManager.LayoutParams(
        width, height, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
    ).apply { gravity = Gravity.TOP or Gravity.LEFT }

    private fun detach(view: View?) {
        if (view != null) runCatching { windows.removeView(view) }
    }

    private fun remove() {
        detach(overlay); detach(button)
        overlay = null; closing = false; button = null; buttonParams = null
    }

    private fun show() {
        remove()
        val size = dp(prefs.getInt("size", 56))
        val screen = resources.displayMetrics
        val p = params(size, size)
        fun clamp(y: Int) = y.coerceIn(dp(48), (screen.heightPixels - size - dp(64)).coerceAtLeast(dp(48)))
        p.x = if (prefs.getBoolean("right", true)) screen.widthPixels - size else 0
        p.y = clamp((prefs.getFloat("y", 0.4f) * screen.heightPixels).toInt())
        val view = ImageView(this).apply {
            setImageResource(R.drawable.orb)
            scaleType = ImageView.ScaleType.FIT_CENTER
            alpha = prefs.getFloat("alpha", 0.9f)
            contentDescription = "TaskNote shortcuts"
            // Pops in when it appears
            scaleX = 0f; scaleY = 0f
            animate().scaleX(1f).scaleY(1f).setDuration(380).setInterpolator(OvershootInterpolator(2f)).start()
        }
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var dragged = false
        view.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY; startX = p.x; startY = p.y; dragged = false
                    v.animate().scaleX(0.88f).scaleY(0.88f).setDuration(90).start()
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX
                    val dy = e.rawY - downY
                    if (abs(dx) + abs(dy) > ViewConfiguration.get(this).scaledTouchSlop) dragged = true
                    if (dragged) {
                        closeMenu()
                        p.x = startX + dx.toInt(); p.y = clamp(startY + dy.toInt())
                        runCatching { windows.updateViewLayout(v, p) }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(260).setInterpolator(OvershootInterpolator(3f)).start()
                    if (dragged) {
                        // Glide to the nearest screen edge instead of jumping
                        val right = p.x + size / 2 > screen.widthPixels / 2
                        val targetX = if (right) screen.widthPixels - size else 0
                        ValueAnimator.ofInt(p.x, targetX).apply {
                            duration = 240
                            interpolator = DecelerateInterpolator()
                            addUpdateListener { p.x = it.animatedValue as Int; runCatching { windows.updateViewLayout(v, p) } }
                            start()
                        }
                        prefs.edit().putBoolean("right", right).putFloat("y", p.y.toFloat() / screen.heightPixels).apply()
                    } else if (e.action == MotionEvent.ACTION_UP) toggleMenu()
                }
            }
            true
        }
        windows.addView(view, p)
        button = view
        buttonParams = p
    }

    // ---------------------------------------------------------------------------------------------
    // Menu
    // ---------------------------------------------------------------------------------------------

    private fun glass(radius: Int) = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xF03B2417.toInt(), 0xF0211510.toInt())).apply {
        cornerRadius = dp(radius).toFloat()
        setStroke(dp(1), 0x66FFFFFF)
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }

    private fun buildPanel(): LinearLayout {
        val copper = 0xFFFFB36B.toInt()
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(12), dp(10), dp(10))
            background = glass(28)
        }
        panel.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), 0, dp(6), dp(8))
            addView(ImageView(this@FloatingService).apply { setImageResource(R.drawable.orb) }, LinearLayout.LayoutParams(dp(36), dp(36)))
            addView(LinearLayout(this@FloatingService).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(10), 0, 0, 0)
                addView(TextView(this@FloatingService).apply { text = "TaskNote"; setTextColor(0xFFFFFFFF.toInt()); textSize = 17f; setTypeface(typeface, Typeface.BOLD) })
                addView(TextView(this@FloatingService).apply { text = "Quick actions"; setTextColor(0x99FFFFFF.toInt()); textSize = 11f })
            })
        })

        fun label(text: String) = panel.addView(TextView(this).apply {
            this.text = text.uppercase(); textSize = 10f; letterSpacing = 0.12f
            setTextColor(0x80FFFFFF.toInt()); setPadding(dp(8), dp(8), dp(8), dp(2))
        })
        fun item(text: String, accent: Boolean = false, action: () -> Unit) = panel.addView(TextView(this).apply {
            this.text = text
            textSize = 15f
            setTextColor(if (accent) copper else 0xFFFFF3E8.toInt())
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_pressed), rounded(0x33FFFFFF, 16))
                addState(intArrayOf(), rounded(0x00000000, 16))
            }
            isClickable = true
            setOnClickListener { closeMenu(); action() }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(2) })
        fun launch(target: Class<*>, key: String, value: String) = startActivity(
            Intent(this, target).putExtra(key, value)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        )

        label("Quick add")
        listOf("Add task" to "task", "Add note" to "note", "Round entry" to "round").forEach { (name, mode) ->
            item("＋  $name", accent = true) { launch(QuickActivity::class.java, "mode", mode) }
        }
        panel.addView(View(this).apply { setBackgroundColor(0x22FFFFFF) }, LinearLayout.LayoutParams(-1, dp(1)).apply { topMargin = dp(8); bottomMargin = dp(2); marginStart = dp(8); marginEnd = dp(8) })
        label("Open")
        listOf("Tasks", "Notes", "Call Break").forEach { tab -> item(tab) { launch(MainActivity::class.java, "tab", tab) } }
        return panel
    }

    private fun toggleMenu() {
        if (overlay != null) return closeMenu()
        val bubble = button ?: return
        val bp = buttonParams ?: return
        val screen = resources.displayMetrics

        val panel = buildPanel()
        val panelW = dp(232)
        panel.measure(View.MeasureSpec.makeMeasureSpec(panelW, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        val panelH = panel.measuredHeight

        // Sit beside the orb, on whichever side has room, vertically centred on it
        val onRight = bp.x + bp.width / 2 > screen.widthPixels / 2
        val x = if (onRight) bp.x - panelW - dp(10) else bp.x + bp.width + dp(10)
        val centerY = bp.y + bp.height / 2
        val y = (centerY - panelH / 2).coerceIn(dp(40), (screen.heightPixels - panelH - dp(56)).coerceAtLeast(dp(40)))

        val root = FrameLayout(this)
        val dim = View(this).apply {
            setBackgroundColor(0x55000000)
            alpha = 0f
            isClickable = true
            contentDescription = "Close menu"
            setOnClickListener { closeMenu() }
        }
        root.addView(dim, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        // The panel grows out of the edge nearest the orb. It is a child of a full-screen window,
        // so the springy overshoot is never clipped.
        panel.isClickable = true
        panel.pivotX = if (onRight) panelW.toFloat() else 0f
        panel.pivotY = (centerY - y).toFloat().coerceIn(0f, panelH.toFloat())
        panel.alpha = 0f; panel.scaleX = 0.6f; panel.scaleY = 0.6f
        root.addView(panel, FrameLayout.LayoutParams(panelW, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START).apply { leftMargin = x; topMargin = y })

        // A bright copy of the orb above the dim, exactly where the real one is. Tapping it closes the menu.
        val orb = ImageView(this).apply {
            setImageResource(R.drawable.orb)
            scaleType = ImageView.ScaleType.FIT_CENTER
            alpha = bubble.alpha
            contentDescription = "Close menu"
            setOnClickListener { closeMenu() }
        }
        root.addView(orb, FrameLayout.LayoutParams(bp.width, bp.height, Gravity.TOP or Gravity.START).apply { leftMargin = bp.x; topMargin = bp.y })

        windows.addView(root, params(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT))
        overlay = root
        // Hide the real orb one frame later, so there is never a frame with no orb at all
        root.post { if (overlay === root) bubble.visibility = View.INVISIBLE }

        dim.animate().alpha(1f).setDuration(200).start()
        panel.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(280).setInterpolator(OvershootInterpolator(1.1f)).start()
        orb.animate().scaleX(1.1f).scaleY(1.1f).setDuration(200).start()
        // Rows slide in one after another
        val slide = dp(14).toFloat() * (if (onRight) 1 else -1)
        for (i in 0 until panel.childCount) {
            panel.getChildAt(i).apply {
                alpha = 0f; translationX = slide
                animate().alpha(1f).translationX(0f).setStartDelay(50L + i * 26L).setDuration(200).setInterpolator(DecelerateInterpolator()).start()
            }
        }
        orb.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    /** Shrinks the menu back into the orb, fades the dim, then swaps the real orb back in and removes the window. */
    private fun closeMenu(animated: Boolean = true) {
        val root = overlay ?: return
        if (closing) return
        fun finish() {
            // The real orb is shown first, and the overlay removed on the next frame, so the orb never blinks
            button?.visibility = View.VISIBLE
            root.post { detach(root); if (overlay === root) { overlay = null; closing = false } }
        }
        if (!animated) {
            button?.visibility = View.VISIBLE
            detach(root); overlay = null; closing = false
            return
        }
        closing = true
        val dim = root.getChildAt(0)
        val panel = root.getChildAt(1) as ViewGroup
        val orb = root.getChildAt(2)
        // Stop any row still sliding in, so the panel fades as one piece instead of rows popping in
        for (i in 0 until panel.childCount) panel.getChildAt(i).apply { animate().cancel(); alpha = 1f; translationX = 0f }
        dim.animate().alpha(0f).setDuration(180).start()
        orb.animate().scaleX(1f).scaleY(1f).setDuration(170).start()
        panel.animate().alpha(0f).scaleX(0.6f).scaleY(0.6f).setDuration(170).setInterpolator(AccelerateInterpolator()).withEndAction { finish() }.start()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        closeMenu(animated = false)
        if (button != null) show()
    }

    override fun onDestroy() {
        remove()
        super.onDestroy()
    }
}
