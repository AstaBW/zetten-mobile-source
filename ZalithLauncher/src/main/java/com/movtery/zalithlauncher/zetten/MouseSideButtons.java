/*
 * ZETTEN — modificação não oficial do Zalith Launcher 2 (GPL-3.0).
 *
 * Botões 4 e 5 do mouse. O Android avisa cada um por dois caminhos: como botão do mouse e como tecla
 * "voltar"/"avançar". Aqui os dois viram um clique só para o jogo.
 */
package com.movtery.zalithlauncher.zetten;

import android.view.MotionEvent;

import java.util.function.BiConsumer;

/** Só a regra, sem falar com o jogo nem com o Android; quem liga tudo é {@link ZettenMouse}. */
final class MouseSideButtons {
    /** Quanto a tecla "voltar" espera o aviso do botão do mouse, que chega logo atrás. */
    static final long WAIT_MS = 40;

    interface Later {
        void run(long delayMs, Runnable task);
    }

    private final BiConsumer<Integer, Boolean> game;
    private final Later later;

    private int held;
    private int backPress;
    private boolean backWaiting;
    private boolean rightHeld;
    /** Alguns aparelhos mandam o clique direito só como "voltar". Descoberto no primeiro clique. */
    private boolean backIsRight;

    /** @param game recebe o botão do Android ({@code MotionEvent.BUTTON_*}) e se foi apertado */
    MouseSideButtons(BiConsumer<Integer, Boolean> game, Later later) {
        this.game = game;
        this.later = later;
    }

    /** Botão avisado pelo mouse. */
    void onButton(int button, boolean pressed) {
        boolean side = button == MotionEvent.BUTTON_BACK || button == MotionEvent.BUTTON_FORWARD;
        if (pressed && (button == MotionEvent.BUTTON_BACK || button == MotionEvent.BUTTON_SECONDARY)) {
            // O mouse disse qual botão era: a tecla "voltar" que veio junto não diz nada de novo.
            backWaiting = false;
            backIsRight = false;
        }
        if (!side) {
            game.accept(button, pressed);
            return;
        }
        if (((held & button) != 0) == pressed) return;
        held = pressed ? held | button : held & ~button;
        game.accept(button, pressed);
    }

    /** Tecla "voltar" que veio do mouse. */
    void onBackKey(boolean pressed) {
        if (pressed) {
            if (backIsRight) {
                right(true);
                return;
            }
            int press = ++backPress;
            backWaiting = true;
            later.run(WAIT_MS, () -> {
                if (backWaiting && press == backPress) keyOnly();
            });
            return;
        }
        if (backWaiting) keyOnly();
        right(false);
    }

    /** Nenhum botão do mouse veio com a tecla: neste aparelho ela é o clique direito. */
    private void keyOnly() {
        backWaiting = false;
        backIsRight = true;
        right(true);
    }

    private void right(boolean pressed) {
        if (rightHeld == pressed) return;
        rightHeld = pressed;
        game.accept(MotionEvent.BUTTON_SECONDARY, pressed);
    }
}
