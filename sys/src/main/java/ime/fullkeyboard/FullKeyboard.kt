package ime.fullkeyboard

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Matrix
import android.graphics.PixelFormat
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.*
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.view.inputmethod.InputMethodManager
import kotlin.collections.ArrayList

class FullKeyboard : InputMethodService() {
    val logOn = true
    val logTag = "FLKBD"

    val modifierKeyToMetaState = hashMapOf(
            Pair(KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON),
            Pair(KeyEvent.KEYCODE_CTRL_RIGHT, KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_RIGHT_ON),
            Pair(KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON),
            Pair(KeyEvent.KEYCODE_SHIFT_RIGHT, KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_RIGHT_ON),
            Pair(KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.META_ALT_ON or KeyEvent.META_ALT_LEFT_ON),
            Pair(KeyEvent.KEYCODE_ALT_RIGHT, KeyEvent.META_ALT_ON or KeyEvent.META_ALT_RIGHT_ON),
            Pair(KeyEvent.KEYCODE_META_LEFT, KeyEvent.META_META_ON or KeyEvent.META_META_LEFT_ON),
            Pair(KeyEvent.KEYCODE_META_RIGHT, KeyEvent.META_META_ON or KeyEvent.META_META_RIGHT_ON)
    )
    val lockKeyToMetaState = hashMapOf(
            Pair(KeyEvent.KEYCODE_CAPS_LOCK, KeyEvent.META_CAPS_LOCK_ON),
            Pair(KeyEvent.KEYCODE_NUM_LOCK, KeyEvent.META_NUM_LOCK_ON),
            Pair(KeyEvent.KEYCODE_SCROLL_LOCK, KeyEvent.META_SCROLL_LOCK_ON)
    )
    //KeyCode to alt mapped keyCode and metaState and scanCode (it can be looked up in /system/usr/keylayout/Generic.kl on an Android device)
    val phyiscalKeyboardAltMapping = hashMapOf(
            Pair(KeyEvent.KEYCODE_Q, Triple(KeyEvent.KEYCODE_POUND, 0, 16)),
            Pair(KeyEvent.KEYCODE_W, Triple(KeyEvent.KEYCODE_1, 0, 2)),
            Pair(KeyEvent.KEYCODE_E, Triple(KeyEvent.KEYCODE_2, 0, 3)),
            Pair(KeyEvent.KEYCODE_R, Triple(KeyEvent.KEYCODE_3, 0, 4)),
            Pair(KeyEvent.KEYCODE_T, Triple(KeyEvent.KEYCODE_9, KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON, 10)),
            Pair(KeyEvent.KEYCODE_Y, Triple(KeyEvent.KEYCODE_0, KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON, 11)),
            Pair(KeyEvent.KEYCODE_U, Triple(KeyEvent.KEYCODE_MINUS, KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON, 12)),
            Pair(KeyEvent.KEYCODE_I, Triple(KeyEvent.KEYCODE_MINUS, 0, 12)),
            Pair(KeyEvent.KEYCODE_O, Triple(KeyEvent.KEYCODE_EQUALS, KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON, 13)),
            Pair(KeyEvent.KEYCODE_P, Triple(KeyEvent.KEYCODE_2, KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON, 3)),
            Pair(KeyEvent.KEYCODE_A, Triple(KeyEvent.KEYCODE_8, KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON, 9)),
            Pair(KeyEvent.KEYCODE_S, Triple(KeyEvent.KEYCODE_4, 0, 5)),
            Pair(KeyEvent.KEYCODE_D, Triple(KeyEvent.KEYCODE_5, 0, 6)),
            Pair(KeyEvent.KEYCODE_F, Triple(KeyEvent.KEYCODE_6, 0, 7)),
            Pair(KeyEvent.KEYCODE_G, Triple(KeyEvent.KEYCODE_SLASH, 0, 53)),
            Pair(KeyEvent.KEYCODE_H, Triple(KeyEvent.KEYCODE_SEMICOLON, KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON, 39)),
            Pair(KeyEvent.KEYCODE_J, Triple(KeyEvent.KEYCODE_SEMICOLON, 0, 39)),
            Pair(KeyEvent.KEYCODE_K, Triple(KeyEvent.KEYCODE_APOSTROPHE, 0, 40)),
            Pair(KeyEvent.KEYCODE_L, Triple(KeyEvent.KEYCODE_APOSTROPHE, KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON, 40)),
            Pair(KeyEvent.KEYCODE_Z, Triple(KeyEvent.KEYCODE_7, 0, 8)),
            Pair(KeyEvent.KEYCODE_X, Triple(KeyEvent.KEYCODE_8, 0, 9)),
            Pair(KeyEvent.KEYCODE_C, Triple(KeyEvent.KEYCODE_9, 0, 10)),
            Pair(KeyEvent.KEYCODE_V, Triple(KeyEvent.KEYCODE_SLASH, KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON, 53)),
            Pair(KeyEvent.KEYCODE_B, Triple(KeyEvent.KEYCODE_1, KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON, 2)),
            Pair(KeyEvent.KEYCODE_N, Triple(KeyEvent.KEYCODE_COMMA, 0, 51)),
            Pair(KeyEvent.KEYCODE_M, Triple(KeyEvent.KEYCODE_PERIOD, 0, 52))
    )

    var virtualKeyboardVisible: Boolean? = null
    var currentPressedKeys = 0
    var currentPressingKeys = 0
    var modifierState = 0
    var lockState = 0
    var physicalAltOn = false
    var modifierReleasing = false
    val resetModifiers = ArrayList<() -> Unit>()
    val releaseModifiers = ArrayList<() -> Unit>()
    var statusIcons = ArrayList<Int>()
    var keyboard: LinearLayout? = null

    companion object {
        const val PREFS_NAME = "FullKeyboardPrefs"
        const val KEY_FLOATING_MODE = "floating_mode"
        const val KEY_FLOATING_X = "floating_x"
        const val KEY_FLOATING_Y = "floating_y"
    }

    enum class FloatingMode
    {
        Docked,
        Floating,
        Shrinked
    }
    var floatingMode = FloatingMode.Docked
    var floatingX = 100
    var floatingY = 100
    var dragStartX = 0f
    var dragStartY = 0f
    var windowStartX = 0
    var windowStartY = 0
    var isDragging = false
    var floatingPopup: PopupWindow? = null
    private val restoreHandler = Handler(Looper.getMainLooper())
    private var restoreButton: Button? = null
    private var restoreButtonContainer: FrameLayout? = null
    private val hideRestoreButton = Runnable {
        requestHideSelf(0)
    }

    override fun onCreate() {
        super.onCreate()
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        floatingMode = FloatingMode.valueOf(prefs.getString(KEY_FLOATING_MODE, "Docked")!!)
        val dm = resources.displayMetrics
        floatingX = prefs.getInt(KEY_FLOATING_X, (dm.widthPixels * 0.075).toInt())
        floatingY = prefs.getInt(KEY_FLOATING_Y, -(dm.heightPixels * 0.7).toInt())
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreateInputView(): View {
        if (logOn) { Log.i(logTag, "onCreateInputView") }
        restoreButtonContainer?.let { return it }
        val keys = layoutInflater.inflate(R.layout.keys, null) as LinearLayout
        val handler = Handler()
        val initialInterval: Long = 500
        val normalInterval: Long = 50
        for (rowIndex in 0 until keys.childCount) {
            val row = keys.getChildAt(rowIndex) as LinearLayout
            for (keyIndex in 0 until row.childCount) {
                val keyButton = row.getChildAt(keyIndex) as? Button ?: continue
                val keyInfo = keyButton.hint?.toString() ?: ""
                if (keyInfo == "") { continue }
                val rKeyInfo = Regex("""(?<Modifiers>[CSAW]*)(?<KeyCode>\d+)-(?<ScanCode>\d+)""")
                val (modifiers, keyCodeStr, scanCodeStr) = rKeyInfo.matchEntire(keyInfo)?.destructured ?: continue
                val keyCode = keyCodeStr.toInt()
                val scanCode = scanCodeStr.toInt()
                var keySequences = ArrayList<Triple<Int, Int, Int>>()
                var metaState = 0
                for (modifier in modifiers) {
                    if (modifier== 'C') {
                        keySequences.add(Triple(KeyEvent.KEYCODE_CTRL_LEFT, metaState, 29))
                        metaState = metaState or KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON
                    } else if (modifier == 'S') {
                        keySequences.add(Triple(KeyEvent.KEYCODE_SHIFT_LEFT, metaState, 42))
                        metaState = metaState or KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON
                    } else if (modifier == 'A') {
                        keySequences.add(Triple(KeyEvent.KEYCODE_ALT_LEFT, metaState, 56))
                        metaState = metaState or KeyEvent.META_ALT_ON or KeyEvent.META_ALT_LEFT_ON
                    } else if (modifier == 'W') {
                        keySequences.add(Triple(KeyEvent.KEYCODE_META_LEFT, metaState, 125))
                        metaState = metaState or KeyEvent.META_META_ON or KeyEvent.META_META_LEFT_ON
                    }
                }
                keySequences.add(Triple(keyCode, metaState, scanCode))
                val isModifier = modifierKeyToMetaState.contains(keyCode)
                val isLock = lockKeyToMetaState.contains(keyCode)
                var repeat: Runnable? = null
                keyButton.setOnTouchListener(fun(_: View?, event: MotionEvent?): Boolean {
                    if (event == null) { return false }
                    if (logOn) { Log.i(logTag, "touch action ${event.action}") }
                    val ic = currentInputConnection
                    if (event.action == MotionEvent.ACTION_DOWN) {
                        currentPressingKeys += 1
                        currentPressedKeys += 1
                        for (k in keySequences) {
                            val e = KeyEvent(event.downTime, event.eventTime, KeyEvent.ACTION_DOWN, k.first, 0, modifierState or lockState or k.second, KeyCharacterMap.VIRTUAL_KEYBOARD, k.third)
                            if (logOn) { Log.i(logTag, "down ${e.downTime} event ${e.eventTime} keyCode ${e.keyCode} scanCode ${e.scanCode} number ${e.number} unicode ${e.unicodeChar} rep ${e.repeatCount} ms ${e.metaState}") }
                            ic.sendKeyEvent(e)
                        }
                        keyButton.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_PRESS)
                        if (isModifier) {
                            val m = modifierKeyToMetaState[keyCode]!!
                            if ((modifierState and m) != 0) {
                                modifierState = modifierState and m.inv()
                                keyButton.isSelected = false
                                keyButton.refreshDrawableState()
                                modifierReleasing = true
                                if (logOn) { Log.i(logTag, "modifierReleased") }
                            } else {
                                modifierState = modifierState or m
                                keyButton.isSelected = true
                                keyButton.refreshDrawableState()
                                if (logOn) { Log.i(logTag, "modifierPressed") }
                            }
                            if (logOn) { Log.i(logTag, "modifier ms ${modifierState}") }
                        } else if (isLock) {
                            val m = lockKeyToMetaState[keyCode]!!
                            if ((lockState and m) != 0) {
                                lockState = lockState and m.inv()
                                keyButton.isSelected = false
                                keyButton.refreshDrawableState()
                                if (logOn) { Log.i(logTag, "lockReleased") }
                            } else {
                                lockState = lockState or m
                                keyButton.isSelected = true
                                keyButton.refreshDrawableState()
                                if (logOn) { Log.i(logTag, "lockPressed") }
                            }
                            if (logOn) { Log.i(logTag, "lock ls ${lockState}") }
                        } else {
                            keyButton.isSelected = true
                            keyButton.refreshDrawableState()
                            if (logOn) { Log.i(logTag, "keyPressed") }
                            var repeatCount = 0
                            repeat = Runnable {
                                val time = SystemClock.uptimeMillis()
                                for (k in keySequences) {
                                    val e = KeyEvent(event.downTime, time, KeyEvent.ACTION_DOWN, k.first, repeatCount, modifierState or lockState or k.second, KeyCharacterMap.VIRTUAL_KEYBOARD, k.third)
                                    if (logOn) { Log.i(logTag, "down ${e.downTime} event ${e.eventTime} keyCode ${e.keyCode} scanCode ${e.scanCode} number ${e.number} unicode ${e.unicodeChar} rep ${e.repeatCount} ms ${e.metaState}") }
                                    ic.sendKeyEvent(e)
                                }
                                keyButton.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_PRESS)
                                repeatCount += 1
                                handler.postDelayed(repeat!!, normalInterval)
                            }
                            handler.postDelayed(repeat!!, initialInterval)
                        }
                        return true
                    } else if (event.action == MotionEvent.ACTION_UP) {
                        if (repeat != null) {
                            handler.removeCallbacks(repeat!!)
                            repeat = null
                        }
                        currentPressingKeys -= 1
                        val onRelease: () -> Unit = {
                            if (isModifier) {
                                modifierState = modifierState and modifierKeyToMetaState[keyCode]!!.inv()
                                keyButton.isSelected = false
                                keyButton.refreshDrawableState()
                                if (logOn) { Log.i(logTag, "modifierReleased") }
                            } else if (isLock) {
                            } else {
                                keyButton.isSelected = false
                                keyButton.refreshDrawableState()
                                if (logOn) { Log.i(logTag, "keyReleased") }
                            }
                            for (k in keySequences.reversed()) {
                                val e = KeyEvent(event.downTime, event.eventTime, KeyEvent.ACTION_UP, k.first, 0, modifierState or lockState or k.second, KeyCharacterMap.VIRTUAL_KEYBOARD, k.third)
                                if (logOn) { Log.i(logTag, "up ${e.downTime} event ${e.eventTime} keyCode ${e.keyCode} scanCode ${e.scanCode} number ${e.number} unicode ${e.unicodeChar} rep ${e.repeatCount} ms ${e.metaState}") }
                                ic.sendKeyEvent(e)
                            }
                            keyButton.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_RELEASE)

                            val isCtrlOn = (modifierState and KeyEvent.META_CTRL_ON) != 0
                            if (isCtrlOn && keyCode == KeyEvent.KEYCODE_SPACE) {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                                    this.switchToNextInputMethod(false)
                                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN) {
                                    val imm: InputMethodManager = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                                    val token: IBinder? = getWindow().getWindow()!!.getAttributes().token
                                    imm.switchToNextInputMethod(token, false)
                                }
                            }
                            else if (keyCode == KeyEvent.KEYCODE_LANGUAGE_SWITCH)
                            {
                                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                                imm.showInputMethodPicker()
                            }
                        }
                        if (isModifier && (currentPressedKeys <= 1) && !modifierReleasing) {
                            releaseModifiers.add(onRelease)
                        } else {
                            onRelease()
                            for (r in releaseModifiers.reversed()) {
                                r()
                            }
                            releaseModifiers.clear()
                        }
                        if (currentPressingKeys == 0) {
                            currentPressedKeys = 0
                            modifierReleasing = false
                        }
                        return true
                    } else if (event.action == MotionEvent.ACTION_CANCEL) {
                        if (repeat != null) {
                            handler.removeCallbacks(repeat!!)
                            repeat = null
                        }
                        finish()
                        return true
                    }
                    return false
                })
                if (isModifier) {
                    resetModifiers.add {
                        keyButton.isSelected = false
                        keyButton.refreshDrawableState()
                        if (logOn) { Log.i(logTag, "modifierReset") }
                    }
                }
            }
        }
        var currentButton: Button? = null
        val keyboard = object : LinearLayout(this.baseContext) {
            override fun dispatchTouchEvent(event: MotionEvent?): Boolean {
                if (event == null) { return false }
                var minDistance = Double.MAX_VALUE
                var pressedRow: LinearLayout? = null
                var pressedButton: Button? = null
                for (rowIndex in 0 until keys.childCount) {
                    val row = keys.getChildAt(rowIndex) as LinearLayout
                    for (keyIndex in 0 until row.childCount) {
                        val keyButton = row.getChildAt(keyIndex) as? Button ?: continue
                        if ((currentButton != null) && (currentButton != keyButton)) { continue } //keep the same button until received up or cancel
                        val x = (event.x - row.x - keyButton.x) / Math.max(keyButton.width, 1) - 0.5
                        val y = (event.y - row.y - keyButton.y) / Math.max(keyButton.height, 1) - 0.5
                        val d = Math.sqrt(x * x + y * y)
                        if (d < minDistance) {
                            minDistance = d
                            pressedRow = row
                            pressedButton = keyButton
                        }
                    }
                }
                if (logOn) { Log.i(logTag, "distance ${minDistance} ${pressedButton?.text ?: ""}") }
                if ((minDistance > 0.4) && (event.action != MotionEvent.ACTION_UP) && (event.action != MotionEvent.ACTION_CANCEL)) {
                    pressedButton = null
                }
                if ((pressedButton != null) && (pressedRow != null)) {
                    if ((event.action == MotionEvent.ACTION_UP) || (event.action == MotionEvent.ACTION_CANCEL)) {
                        currentButton = null
                    } else {
                        currentButton = pressedButton
                    }
                    val childEvent = MotionEvent.obtain(event)
                    val m = Matrix()
                    m.postTranslate(-pressedRow.x - pressedButton.x, -pressedRow.y - pressedButton.y)
                    childEvent.transform(m)
                    return pressedButton.dispatchTouchEvent(event)
                }
                return super.onInterceptTouchEvent(event)
            }
        }

        if (floatingMode == FloatingMode.Docked) {
            val navigationBarBackgroud =
                keys.findViewById<LinearLayout>(R.id.navigationBarBackgroud)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                keyboard.setOnApplyWindowInsetsListener { v, insets ->
                    val systemBars = insets.getInsets(WindowInsets.Type.systemBars())
                    v.setPadding(0, 0, 0, 0)
                    val params = navigationBarBackgroud.layoutParams as LinearLayout.LayoutParams
                    if (params.height != systemBars.bottom) {
                        params.height = systemBars.bottom
                        navigationBarBackgroud.layoutParams = params
                    }
                    insets
                }
                if (logOn) {
                    Log.i(logTag, "setOnApplyWindowInsetsListener")
                }

                keyboard.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                    override fun onViewAttachedToWindow(v: View) {
                        v.requestApplyInsets()
                    }

                    override fun onViewDetachedFromWindow(v: View) {
                    }
                })
            }
            keyboard.addView(keys)
            this.keyboard = keyboard
            applyWindowLayout()
            return wrapTopBar(keyboard)
        } else {
            // Floating/Shrinked: IME window at keyboard size (for system nav bar) + PopupWindow overlay
            dismissFloatingPopup()
            if (floatingMode == FloatingMode.Floating) {
                keyboard.addView(keys)
            }
            this.keyboard = keyboard
            val container = wrapTopBar(keyboard)
            val popupWidth = if (floatingMode == FloatingMode.Floating)
                (resources.displayMetrics.widthPixels * 0.85).toInt()
            else
                (180 * resources.displayMetrics.density).toInt()
            floatingPopup = PopupWindow(container,
                popupWidth,
                ViewGroup.LayoutParams.WRAP_CONTENT, false)
            floatingPopup?.inputMethodMode = PopupWindow.INPUT_METHOD_NEEDED
            floatingPopup?.isFocusable = false
            floatingPopup?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
            applyWindowLayout()
            return View(this).apply {
                layoutParams = ViewGroup.LayoutParams(resources.displayMetrics.widthPixels, (36 * resources.displayMetrics.density).toInt())
            }
        }
    }

    override fun onStartInputView(editorInfo: EditorInfo?, restarting: Boolean) {
        if (logOn) { Log.i(logTag, "onStartInputView") }
        super.onStartInputView(editorInfo, restarting)
        if (restoreButton != null) return
        applyWindowLayout()
        if (floatingMode != FloatingMode.Docked) {
            showFloatingPopup()
        } else {
            val keyboard = this.keyboard
            if (keyboard != null) {
                keyboard.postDelayed( {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        keyboard.requestApplyInsets()
                    }
                }, 50)
            }
        }
    }

    @SuppressLint("MissingSuperCall")
    override fun onEvaluateInputViewShown(): Boolean {
        return restoreButton != null || (virtualKeyboardVisible ?: super.onEvaluateInputViewShown())
    }

    override fun onComputeInsets(outInsets: Insets) {
        super.onComputeInsets(outInsets)
        val button = restoreButton ?: return
        // The temporary button floats above the app without resizing it or blocking other touches.
        val decor = window?.window?.decorView ?: return
        val buttonLocation = IntArray(2)
        val windowLocation = IntArray(2)
        button.getLocationInWindow(buttonLocation)
        decor.getLocationInWindow(windowLocation)
        val left = buttonLocation[0] - windowLocation[0]
        val top = buttonLocation[1] - windowLocation[1]
        outInsets.contentTopInsets = decor.height
        outInsets.visibleTopInsets = decor.height
        outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_REGION
        outInsets.touchableRegion.set(left, top, left + button.width, top + button.height)
    }

    private fun showRestoreButton() {
        restoreHandler.removeCallbacks(hideRestoreButton)
        if (restoreButton == null) {
            dismissFloatingPopup()
            val density = resources.displayMetrics.density
            val button = Button(this).apply {
                text = "\u2328\uFE0E"
                textSize = 14f
                minHeight = 0
                includeFontPadding = false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    setTextColor(resources.getColor(R.color.colorText, theme))
                    setBackgroundColor(resources.getColor(R.color.colorButton, theme))
                } else {
                    @Suppress("DEPRECATION")
                    setTextColor(resources.getColor(R.color.colorText))
                    @Suppress("DEPRECATION")
                    setBackgroundColor(resources.getColor(R.color.colorButton))
                }
                val padding = (6 * density).toInt()
                setPadding(padding, padding, padding, padding)
                setOnClickListener {
                    dismissRestoreButton(recreateView = false)
                    virtualKeyboardVisible = true
                    if (floatingMode == FloatingMode.Shrinked) {
                        expandKeyboard()
                    } else {
                        recreateInputView()
                    }
                    updateInputViewShown()
                    showKeyboardWindow()
                }
            }
            restoreButton = button
            val container = FrameLayout(this)
            restoreButtonContainer = container
            val margin = (24 * density).toInt()
            container.setPadding(margin, margin, margin, (64 * density).toInt())
            container.addView(button, FrameLayout.LayoutParams(
                (44 * density).toInt(), (36 * density).toInt(), Gravity.BOTTOM or Gravity.LEFT
            ))
            setInputView(container)
            window?.window?.apply {
                setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
                setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT)
                setGravity(Gravity.BOTTOM)
            }
            updateInputViewShown()
            showKeyboardWindow()
        }
        restoreHandler.postDelayed(hideRestoreButton, 2000)
    }

    private fun dismissRestoreButton(recreateView: Boolean = true) {
        restoreHandler.removeCallbacks(hideRestoreButton)
        if (restoreButton == null) return
        restoreButton = null
        restoreButtonContainer = null
        if (recreateView) {
            recreateInputView()
            updateInputViewShown()
        }
    }

    private fun showKeyboardWindow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            requestShowSelf(0)
        } else {
            val token = window?.window?.attributes?.token ?: return
            val manager = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            @Suppress("DEPRECATION")
            manager.showSoftInputFromInputMethod(token, 0)
        }
    }

    override fun onEvaluateFullscreenMode(): Boolean {
        return false
    }

    private var showingPopup = false

    private fun showFloatingPopup() {
        if (restoreButton != null || floatingMode == FloatingMode.Docked || showingPopup) return
        if (floatingPopup == null) {
            showingPopup = true
            try {
                val newView = onCreateInputView()
                setInputView(newView)
            } finally {
                showingPopup = false
            }
        }
        window?.window?.decorView?.post {
            if (restoreButton != null || !isInputViewShown) return@post
            val dm = resources.displayMetrics
            val popupWidth = floatingPopup?.contentView?.width ?: 0
            val popupHeight = floatingPopup?.contentView?.height ?: 0
            floatingX = floatingX.coerceIn(0, (dm.widthPixels - popupWidth).coerceAtLeast(0))
            floatingY = floatingY.coerceIn(-dm.heightPixels, -popupHeight)
            floatingPopup?.showAtLocation(window?.window?.decorView,
                Gravity.TOP or Gravity.START, floatingX, floatingY)
        }
    }

    private fun dismissFloatingPopup() {
        if (logOn) { Log.i(logTag, "dismissFloatingPopup") }
        floatingPopup?.dismiss()
    }

    override fun onFinishInput() {
        if (logOn) { Log.i(logTag, "onFinishInput") }
        dismissRestoreButton()
        dismissFloatingPopup()
        super.onFinishInput()
        finish()
    }

    override fun onWindowHidden() {
        if (logOn) { Log.i(logTag, "onWindowHidden") }
        dismissRestoreButton()
        dismissFloatingPopup()
        super.onWindowHidden()
    }

    override fun onWindowShown() {
        if (logOn) { Log.i(logTag, "onWindowShown") }
        super.onWindowShown()
        showFloatingPopup()
    }

    override fun onDestroy() {
        restoreHandler.removeCallbacksAndMessages(null)
        dismissFloatingPopup()
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        if (restoreButton != null) {
            requestHideSelf(0)
            dismissRestoreButton()
        }
        super.onConfigurationChanged(newConfig)
    }

    fun finish() {
        if (logOn) { Log.i(logTag, "finish") }
        currentPressedKeys = 0
        currentPressingKeys = 0
        modifierState = 0
        physicalAltOn = false
        modifierReleasing = false
        for (f in resetModifiers) {
            f()
        }
        releaseModifiers.clear()
        statusIcons.clear()
        hideStatusIcon()
    }

    fun updateStatusIcon() {
        if (statusIcons.size > 0) {
            showStatusIcon(statusIcons.last())
        } else {
            hideStatusIcon()
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (event == null) { return false }
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP && event.repeatCount == 0 &&
            (restoreButton != null || !isInputViewShown)) {
            showRestoreButton()
        }
        val isPhysicalSym = event.keyCode == KeyEvent.KEYCODE_SYM
        val isPhysicalAlt = event.keyCode == KeyEvent.KEYCODE_ALT_LEFT
        val isModifier = modifierKeyToMetaState.contains(keyCode) && !isPhysicalAlt
        val isLock = lockKeyToMetaState.contains(keyCode)
        val ic = currentInputConnection
        if (event.repeatCount == 0) {
            currentPressingKeys += 1
            currentPressedKeys += 1
        }
        if (isPhysicalSym) {
            virtualKeyboardVisible = !isInputViewShown
            updateInputViewShown()
            if (!isInputViewShown) {
                val manager = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                @Suppress("DEPRECATION")
                manager.showSoftInputFromInputMethod(window!!.window!!.attributes.token, InputMethodManager.SHOW_FORCED)
            }
        } else if (isPhysicalAlt) {
            if (event.repeatCount == 0) {
                if (physicalAltOn) {
                    physicalAltOn = false
                    statusIcons = ArrayList<Int>(statusIcons.filter { it != R.drawable.palt })
                    updateStatusIcon()
                    modifierReleasing = true
                } else {
                    physicalAltOn = true
                    statusIcons.add(R.drawable.palt)
                    updateStatusIcon()
                }
            }
            return true
        } else if (physicalAltOn) {
            val p = phyiscalKeyboardAltMapping[event.keyCode] ?: Triple(event.keyCode, 0, event.keyCode)
            val e = KeyEvent(event.downTime, event.eventTime, KeyEvent.ACTION_DOWN, p.first, event.repeatCount, modifierState or lockState or (event.metaState and KeyEvent.META_ALT_MASK.inv()) or p.second, KeyCharacterMap.VIRTUAL_KEYBOARD, p.third, event.flags)
            if (logOn) { Log.i(logTag, "down ${e.downTime} event ${e.eventTime} keyCode ${e.keyCode} scanCode ${e.scanCode} number ${e.number} unicode ${e.unicodeChar} rep ${e.repeatCount} ms ${e.metaState}") }
            ic.sendKeyEvent(e)
        } else {
            val e = KeyEvent(event.downTime, event.eventTime, KeyEvent.ACTION_DOWN, event.keyCode, event.repeatCount, modifierState or lockState or event.metaState, KeyCharacterMap.VIRTUAL_KEYBOARD, event.scanCode, event.flags)
            if (logOn) { Log.i(logTag, "down ${e.downTime} event ${e.eventTime} keyCode ${e.keyCode} scanCode ${e.scanCode} number ${e.number} unicode ${e.unicodeChar} rep ${e.repeatCount} ms ${e.metaState}") }
            ic.sendKeyEvent(e)
        }
        if (isModifier && (event.repeatCount == 0)) {
            val m = modifierKeyToMetaState[keyCode]!!
            if ((modifierState and m) != 0) {
                modifierState = modifierState and m.inv()
                if (keyCode == KeyEvent.KEYCODE_CTRL_LEFT) {
                    statusIcons = ArrayList<Int>(statusIcons.filter { it != R.drawable.ctrl })
                    updateStatusIcon()
                } else if (keyCode == KeyEvent.KEYCODE_SHIFT_LEFT) {
                    statusIcons = ArrayList<Int>(statusIcons.filter { it != R.drawable.shift })
                    updateStatusIcon()
                }
                modifierReleasing = true
            } else {
                modifierState = modifierState or m
                if (keyCode == KeyEvent.KEYCODE_CTRL_LEFT) {
                    statusIcons.add(R.drawable.ctrl)
                    updateStatusIcon()
                } else if (keyCode == KeyEvent.KEYCODE_SHIFT_LEFT) {
                    statusIcons.add(R.drawable.shift)
                    updateStatusIcon()
                }
            }
        } else if (isLock && (event.repeatCount == 0)) {
            val m = lockKeyToMetaState[keyCode]!!
            if ((lockState and m) != 0) {
                lockState = lockState and m.inv()
            } else {
                lockState = lockState or m
            }
        }
        return true
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (event == null) { return false }
        val isPhysicalSym = event.keyCode == KeyEvent.KEYCODE_SYM
        val isPhysicalAlt = event.keyCode == KeyEvent.KEYCODE_ALT_LEFT
        val isModifier = modifierKeyToMetaState.contains(keyCode) && !isPhysicalAlt
        val ic = currentInputConnection
        currentPressingKeys -= 1
        if (currentPressingKeys < 0) {
            currentPressingKeys = 0 //workaround problems on IME switching, which may result with onKeyUp without onKeyDown
        }
        val onRelease: () -> Unit = {
            if (isModifier) {
                modifierState = modifierState and modifierKeyToMetaState[keyCode]!!.inv()
                if (keyCode == KeyEvent.KEYCODE_CTRL_LEFT) {
                    statusIcons = ArrayList<Int>(statusIcons.filter { it != R.drawable.ctrl })
                    updateStatusIcon()
                } else if (keyCode == KeyEvent.KEYCODE_SHIFT_LEFT) {
                    statusIcons = ArrayList<Int>(statusIcons.filter { it != R.drawable.shift })
                    updateStatusIcon()
                }
            }
            if (isPhysicalSym) {
            } else if (isPhysicalAlt) {
                physicalAltOn = false
                statusIcons = ArrayList<Int>(statusIcons.filter { it != R.drawable.palt })
                updateStatusIcon()
            } else if (physicalAltOn) {
                val p = phyiscalKeyboardAltMapping[event.keyCode] ?: Triple(event.keyCode, 0, event.keyCode)
                val e = KeyEvent(event.downTime, event.eventTime, KeyEvent.ACTION_UP, p.first, event.repeatCount, modifierState or lockState or (event.metaState and KeyEvent.META_ALT_MASK.inv()) or p.second, KeyCharacterMap.VIRTUAL_KEYBOARD, p.third, event.flags)
                Log.i(logTag, "up ${e.downTime} event ${e.eventTime} keyCode ${e.keyCode} scanCode ${e.scanCode} number ${e.number} unicode ${e.unicodeChar} rep ${e.repeatCount} ms ${e.metaState}")
                ic.sendKeyEvent(e)
            } else {
                val e = KeyEvent(event.downTime, event.eventTime, KeyEvent.ACTION_UP, event.keyCode, event.repeatCount, modifierState or lockState or event.metaState, KeyCharacterMap.VIRTUAL_KEYBOARD, event.scanCode, event.flags)
                Log.i(logTag, "up ${e.downTime} event ${e.eventTime} keyCode ${e.keyCode} scanCode ${e.scanCode} number ${e.number} unicode ${e.unicodeChar} rep ${e.repeatCount} ms ${e.metaState}")
                ic.sendKeyEvent(e)

                val isCtrlOn = ((modifierState or lockState or event.metaState) and KeyEvent.META_CTRL_ON) != 0
                if (isCtrlOn && event.keyCode == KeyEvent.KEYCODE_SPACE) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        this.switchToNextInputMethod(false)
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN) {
                        val imm: InputMethodManager = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                        val token: IBinder? = getWindow().getWindow()!!.getAttributes().token
                        imm.switchToNextInputMethod(token, false)
                    }
                }
            }
        }
        if ((isModifier || isPhysicalAlt) && (currentPressedKeys <= 1) && !modifierReleasing) {
            releaseModifiers.add(onRelease)
        } else {
            onRelease()
            for (r in releaseModifiers.reversed()) {
                r()
            }
            releaseModifiers.clear()
        }
        if (currentPressingKeys == 0) {
            currentPressedKeys = 0
            modifierReleasing = false
        }
        return true
    }

    private fun saveFloatingMode() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_FLOATING_MODE, floatingMode.toString()).apply()
    }

    private fun saveFloatingPosition() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putInt(KEY_FLOATING_X, floatingX).putInt(KEY_FLOATING_Y, floatingY).apply()
    }

    fun toggleFloatingMode() {
        if (floatingMode == FloatingMode.Docked) {
            floatingMode = FloatingMode.Floating
        } else {
            floatingMode = FloatingMode.Docked
        }
        saveFloatingMode()
        dismissFloatingPopup()
        applyWindowLayout()
        val newView = onCreateInputView()
        setInputView(newView)
        showFloatingPopup()
    }

    fun applyWindowLayout() {
        val w = window?.window ?: return
        w.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
        val params = w.attributes
        params.format = PixelFormat.TRANSLUCENT
        if (floatingMode != FloatingMode.Docked) {
            params.width = resources.displayMetrics.widthPixels
            params.height = (48 * resources.displayMetrics.density).toInt()
            params.gravity = Gravity.BOTTOM
            params.x = 0
            params.y = 0
        } else {
            params.width = WindowManager.LayoutParams.MATCH_PARENT
            params.height = WindowManager.LayoutParams.WRAP_CONTENT
            params.gravity = Gravity.BOTTOM
            params.x = 0
            params.y = 0
        }
        w.attributes = params
    }

    fun shrinkKeyboard() {
        val dm = resources.displayMetrics
        val floatWidth = (dm.widthPixels * 0.85).toInt()
        val shrinkWidth = (180 * dm.density).toInt()
        floatingX = (floatingX + floatWidth - shrinkWidth).coerceIn(0, (dm.widthPixels - shrinkWidth).coerceAtLeast(0))
        floatingMode = FloatingMode.Shrinked
        dismissFloatingPopup()
        recreateInputView()
        showFloatingPopup()
        saveFloatingMode()
        saveFloatingPosition()
    }

    fun expandKeyboard() {
        val dm = resources.displayMetrics
        val floatWidth = (dm.widthPixels * 0.85).toInt()
        val shrinkWidth = (180 * dm.density).toInt()
        floatingX = (floatingX + shrinkWidth - floatWidth).coerceIn(0, (dm.widthPixels - floatWidth).coerceAtLeast(0))
        floatingMode = FloatingMode.Floating
        dismissFloatingPopup()
        recreateInputView()
        showFloatingPopup()
        saveFloatingMode()
        saveFloatingPosition()
    }

    fun recreateInputView() {
        applyWindowLayout()
        val newView = onCreateInputView()
        setInputView(newView)
    }

    private inner class ScaledContainer(context: Context) : FrameLayout(context) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val child = getChildAt(0)
            if (child != null) {
                val availableWidth = MeasureSpec.getSize(widthMeasureSpec)
                measureChild(child,
                    MeasureSpec.makeMeasureSpec(availableWidth.coerceAtLeast(1), MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
                )
                setMeasuredDimension(
                    child.measuredWidth.coerceAtLeast(1),
                    child.measuredHeight.coerceAtLeast(1)
                )
            } else {
                super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            }
        }

        override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
            val child = getChildAt(0)
            if (child != null) {
                child.layout(0, 0, child.measuredWidth, child.measuredHeight)
                child.pivotX = 0f
                child.pivotY = 0f
                child.scaleX = 1f
                child.scaleY = 1f
            }
        }

        override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
            val child = getChildAt(0) ?: return super.dispatchTouchEvent(ev)
            val scaledEv = MotionEvent.obtain(ev)
            scaledEv.setLocation(ev.x, ev.y)
            val handled = child.dispatchTouchEvent(scaledEv)
            scaledEv.recycle()
            return handled
        }
    }

    private fun wrapTopBar(keyboardView: View): View {
        val context = this.baseContext
        val density = resources.displayMetrics.density
        val container = LinearLayout(context)
        container.orientation = LinearLayout.VERTICAL

        val barHeight = (36 * density).toInt()

        // FrameLayout lets buttons sit on top of a drag-capture overlay
        val dragBarFrame = FrameLayout(context)
        dragBarFrame.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            barHeight
        )
        dragBarFrame.setBackgroundColor(android.graphics.Color.TRANSPARENT)

        // Transparent overlay that captures drag gestures
        val dragOverlay = View(context)
        dragOverlay.layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        )
        dragBarFrame.addView(dragOverlay)

        // Content layer: handle, spacer, buttons
        val dragContent = LinearLayout(context)
        dragContent.orientation = LinearLayout.HORIZONTAL
        dragContent.gravity = Gravity.CENTER_VERTICAL
        dragContent.layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        )

        val handle = View(context)
        handle.layoutParams = LinearLayout.LayoutParams((40 * density).toInt(), (4 * density).toInt()).apply {
            gravity = Gravity.CENTER_VERTICAL
            marginStart = (8 * density).toInt()
        }
        handle.setBackgroundResource(R.drawable.drag_handle)
        dragContent.addView(handle)

        val spacer = View(context)
        spacer.layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        dragContent.addView(spacer)

        if (floatingMode != FloatingMode.Docked) {
            container.setBackgroundResource(R.drawable.floating_background)
            val pad = (8 * density).toInt()
            container.setPadding(pad, (4 * density).toInt(), pad, pad)

            if (floatingMode == FloatingMode.Floating) {
                val shrinkBtn = Button(context)
                shrinkBtn.text = "−"
                shrinkBtn.textSize = 14f
                shrinkBtn.minHeight = 0
                shrinkBtn.includeFontPadding = false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    shrinkBtn.setTextColor(resources.getColor(R.color.colorText, theme))
                    shrinkBtn.setBackgroundColor(resources.getColor(R.color.colorButton, theme))
                } else {
                    @Suppress("DEPRECATION")
                    shrinkBtn.setTextColor(resources.getColor(R.color.colorText))
                    @Suppress("DEPRECATION")
                    shrinkBtn.setBackgroundColor(resources.getColor(R.color.colorButton))
                }
                shrinkBtn.layoutParams = LinearLayout.LayoutParams((40 * density).toInt(), LinearLayout.LayoutParams.MATCH_PARENT)
                shrinkBtn.setOnClickListener { shrinkKeyboard() }
                dragContent.addView(shrinkBtn)
            } else {
                val expandBtn = Button(context)
                expandBtn.text = "+"
                expandBtn.textSize = 14f
                expandBtn.minHeight = 0
                expandBtn.includeFontPadding = false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    expandBtn.setTextColor(resources.getColor(R.color.colorText, theme))
                    expandBtn.setBackgroundColor(resources.getColor(R.color.colorButton, theme))
                } else {
                    @Suppress("DEPRECATION")
                    expandBtn.setTextColor(resources.getColor(R.color.colorText))
                    @Suppress("DEPRECATION")
                    expandBtn.setBackgroundColor(resources.getColor(R.color.colorButton))
                }
                expandBtn.layoutParams = LinearLayout.LayoutParams((40 * density).toInt(), LinearLayout.LayoutParams.MATCH_PARENT)
                expandBtn.setOnClickListener { expandKeyboard() }
                dragContent.addView(expandBtn)
            }

            val toggleBtn = Button(context)
            toggleBtn.text = "▼"
            toggleBtn.textSize = 14f
            toggleBtn.minHeight = 0
            toggleBtn.includeFontPadding = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                toggleBtn.setTextColor(resources.getColor(R.color.colorText, theme))
                toggleBtn.setBackgroundColor(resources.getColor(R.color.colorButton, theme))
            } else {
                @Suppress("DEPRECATION")
                toggleBtn.setTextColor(resources.getColor(R.color.colorText))
                @Suppress("DEPRECATION")
                toggleBtn.setBackgroundColor(resources.getColor(R.color.colorButton))
            }
            toggleBtn.layoutParams = LinearLayout.LayoutParams((44 * density).toInt(), LinearLayout.LayoutParams.MATCH_PARENT)
            toggleBtn.setOnClickListener { toggleFloatingMode() }
            dragContent.addView(toggleBtn)
        } else {
            val hideBtn = Button(context)
            hideBtn.text = "▼"
            hideBtn.textSize = 14f
            hideBtn.minHeight = 0
            hideBtn.includeFontPadding = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                hideBtn.setTextColor(resources.getColor(R.color.colorText, theme))
                hideBtn.setBackgroundColor(resources.getColor(R.color.colorButton, theme))
            } else {
                @Suppress("DEPRECATION")
                hideBtn.setTextColor(resources.getColor(R.color.colorText))
                @Suppress("DEPRECATION")
                hideBtn.setBackgroundColor(resources.getColor(R.color.colorButton))
            }
            hideBtn.layoutParams = LinearLayout.LayoutParams((44 * density).toInt(), LinearLayout.LayoutParams.MATCH_PARENT)
            hideBtn.setOnClickListener { requestHideSelf(0) }
            dragContent.addView(hideBtn)

            val toggleBtn = Button(context)
            toggleBtn.text = "✈"
            toggleBtn.textSize = 14f
            toggleBtn.minHeight = 0
            toggleBtn.includeFontPadding = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                toggleBtn.setTextColor(resources.getColor(R.color.colorText, theme))
                toggleBtn.setBackgroundColor(resources.getColor(R.color.colorButton, theme))
            } else {
                @Suppress("DEPRECATION")
                toggleBtn.setTextColor(resources.getColor(R.color.colorText))
                @Suppress("DEPRECATION")
                toggleBtn.setBackgroundColor(resources.getColor(R.color.colorButton))
            }
            toggleBtn.layoutParams = LinearLayout.LayoutParams((44 * density).toInt(), LinearLayout.LayoutParams.MATCH_PARENT)
            toggleBtn.setOnClickListener { toggleFloatingMode() }
            dragContent.addView(toggleBtn)
        }

        dragBarFrame.addView(dragContent)
        container.addView(dragBarFrame)

        val scaledWrapper = ScaledContainer(context)
        scaledWrapper.addView(keyboardView, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ))
        container.addView(scaledWrapper, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        dragOverlay.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    dragStartX = event.rawX
                    dragStartY = event.rawY
                    windowStartX = floatingX
                    windowStartY = floatingY
                    isDragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (floatingMode == FloatingMode.Docked) return@setOnTouchListener false
                    val dx = event.rawX - dragStartX
                    val dy = event.rawY - dragStartY
                    if (kotlin.math.abs(dx) > 5 || kotlin.math.abs(dy) > 5) {
                        isDragging = true
                    }
                    floatingX = windowStartX + dx.toInt()
                    floatingY = windowStartY + dy.toInt()

                    val dm = resources.displayMetrics
                    val popupWidth = floatingPopup?.contentView?.width ?: 0
                    val popupHeight = floatingPopup?.contentView?.height ?: 0
                    floatingX = floatingX.coerceIn(0, (dm.widthPixels - popupWidth).coerceAtLeast(0))
                    floatingY = floatingY.coerceIn(-dm.heightPixels, -popupHeight)

                    floatingPopup?.update(floatingX, floatingY, -1, -1)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (floatingMode != FloatingMode.Docked && isDragging) {
                        saveFloatingPosition()
                    }
                    isDragging = false
                    true
                }
                else -> false
            }
        }

        return container
    }
}
