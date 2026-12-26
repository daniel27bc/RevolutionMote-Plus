package dev.pepotech.pepomote.server.remote

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.SystemClock
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import dev.pepotech.pepomote.R
import dev.pepotech.pepomote.control.LocaleHelper

/**
 * Teclado virtual remoto (IME) para escribir en otro Android por Wi-Fi con
 * texto Unicode completo (`ñ`, tildes, emojis) y teclas especiales.
 *
 * Muestra solo una barra discreta indicando que el teclado Wi-Fi está activo
 * y un botón de un toque para volver al teclado normal de la tablet.
 */
class RemoteKeyboardImeService : InputMethodService() {
    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(LocaleHelper.wrap(newBase))

    override fun onCreate() {
        super.onCreate()
        RemoteInputHub.attachIme(this)
    }

    override fun onDestroy() {
        RemoteInputHub.detachIme(this)
        super.onDestroy()
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onCreateInputView(): View {
        val d = resources.displayMetrics.density
        val padH = (16 * d).toInt()
        val padV = (10 * d).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#141923"))
            setPadding(padH, padV, padH, padV)
        }
        val label = TextView(this).apply {
            text = getString(R.string.remote_ime_banner)
            setTextColor(Color.parseColor("#E6EDF7"))
            textSize = 14f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val switchBtn = Button(this).apply {
            text = getString(R.string.remote_ime_switch)
            isAllCaps = false
            setTextColor(Color.WHITE)
            textSize = 13f
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#2E7CF6"))
                cornerRadius = 10 * d
            }
            setPadding((14 * d).toInt(), (6 * d).toInt(), (14 * d).toInt(), (6 * d).toInt())
            setOnClickListener {
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.showInputMethodPicker()
            }
        }
        root.addView(label)
        root.addView(switchBtn)
        return root
    }

    internal fun applyTextOps(ops: List<RemoteTextOp>) {
        val ic = currentInputConnection ?: return
        for (op in ops) {
            when (op) {
                is RemoteTextOp.Commit -> ic.commitText(op.text, 1)
                is RemoteTextOp.Backspace -> {
                    val selected = ic.getSelectedText(0)
                    if (!selected.isNullOrEmpty()) {
                        ic.commitText("", 1)
                        if (op.count > 1) ic.deleteSurroundingText(op.count - 1, 0)
                    } else {
                        ic.deleteSurroundingText(op.count, 0)
                    }
                }
                RemoteTextOp.Enter -> {
                    val info = currentInputEditorInfo
                    val action = (info?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
                    val handled = when (action) {
                        EditorInfo.IME_ACTION_GO,
                        EditorInfo.IME_ACTION_SEARCH,
                        EditorInfo.IME_ACTION_SEND,
                        EditorInfo.IME_ACTION_NEXT,
                        EditorInfo.IME_ACTION_DONE -> ic.performEditorAction(action)
                        else -> false
                    }
                    if (!handled) {
                        sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
                    }
                }
                RemoteTextOp.Tab -> sendDownUpKeyEvents(KeyEvent.KEYCODE_TAB)
            }
        }
    }

    internal fun performEditorCommand(cmd: RemoteEditorCmd) {
        val ic = currentInputConnection ?: return
        val id = when (cmd) {
            RemoteEditorCmd.SELECT_ALL -> android.R.id.selectAll
            RemoteEditorCmd.COPY -> android.R.id.copy
            RemoteEditorCmd.CUT -> android.R.id.cut
            RemoteEditorCmd.PASTE -> android.R.id.paste
        }
        ic.performContextMenuAction(id)
    }

    internal fun sendRemoteKey(keyCode: Int, metaState: Int, down: Boolean) {
        val ic = currentInputConnection ?: return
        val now = SystemClock.uptimeMillis()
        val action = if (down) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP
        ic.sendKeyEvent(KeyEvent(now, now, action, keyCode, 0, metaState))
    }
}
