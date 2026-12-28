/*
 * ZETTEN — modificação não oficial do Zalith Launcher 2 (GPL-3.0).
 *
 * Liga os botões do mouse do Android ao jogo, com os laterais (4 e 5) incluídos.
 */
package com.movtery.zalithlauncher.zetten

import android.os.Handler
import android.os.Looper
import android.view.InputDevice
import android.view.MotionEvent
import com.movtery.zalithlauncher.game.input.LWJGLCharSender
import org.lwjgl.glfw.CallbackBridge

object ZettenMouse {
    private val main = Handler(Looper.getMainLooper())
    private val rule = MouseSideButtons(
        { button, pressed ->
            LWJGLCharSender.getMouseButton(button)?.let { CallbackBridge.sendMouseButton(it.toInt(), pressed) }
        },
        { delay, task -> main.postDelayed(task, delay) }
    )

    fun onButton(button: Int, pressed: Boolean) = rule.onButton(button, pressed)

    /** Tecla "voltar" que veio do mouse: botão 4 ou, em alguns aparelhos, o clique direito. */
    fun onBackKey(pressed: Boolean) = rule.onBackKey(pressed)

    /** Com o ponteiro solto (nos menus), os botões laterais só passam por aqui. */
    fun onGenericMotion(event: MotionEvent) {
        if (!event.isFromSource(InputDevice.SOURCE_MOUSE)) return
        val button = event.actionButton
        if (button != MotionEvent.BUTTON_BACK && button != MotionEvent.BUTTON_FORWARD) return
        when (event.actionMasked) {
            MotionEvent.ACTION_BUTTON_PRESS -> onButton(button, true)
            MotionEvent.ACTION_BUTTON_RELEASE -> onButton(button, false)
        }
    }
}
