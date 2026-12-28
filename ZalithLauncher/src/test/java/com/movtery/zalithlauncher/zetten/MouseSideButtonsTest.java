package com.movtery.zalithlauncher.zetten;

import static org.junit.Assert.assertEquals;

import android.view.MotionEvent;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class MouseSideButtonsTest {
    private static final int RIGHT = MotionEvent.BUTTON_SECONDARY;
    private static final int BACK = MotionEvent.BUTTON_BACK;
    private static final int FORWARD = MotionEvent.BUTTON_FORWARD;

    private final List<String> sent = new ArrayList<>();
    private final List<Runnable> waiting = new ArrayList<>();
    private final MouseSideButtons mouse = new MouseSideButtons(
            (button, pressed) -> sent.add((pressed ? "+" : "-") + button),
            (delay, task) -> waiting.add(task));

    private void timePasses() {
        List<Runnable> now = new ArrayList<>(waiting);
        waiting.clear();
        now.forEach(Runnable::run);
    }

    private void expect(String... events) {
        assertEquals(Arrays.asList(events), sent);
        sent.clear();
    }

    /** A ordem do Android: tecla antes do botão ao apertar, depois dele ao soltar. */
    @Test
    public void backButtonIsOneClickAndNeverARightClick() {
        for (int i = 0; i < 3; i++) {
            mouse.onBackKey(true);
            mouse.onButton(BACK, true);
            timePasses();
            mouse.onButton(BACK, false);
            mouse.onBackKey(false);
            expect("+" + BACK, "-" + BACK);
        }
    }

    @Test
    public void theSameButtonFromTwoListenersCountsOnce() {
        mouse.onButton(FORWARD, true);
        mouse.onButton(FORWARD, true);
        mouse.onButton(FORWARD, false);
        mouse.onButton(FORWARD, false);
        expect("+" + FORWARD, "-" + FORWARD);
    }

    @Test
    public void devicesThatSendTheRightClickAsBackStillWork() {
        mouse.onBackKey(true);
        expect();
        timePasses();
        expect("+" + RIGHT);
        mouse.onBackKey(false);
        expect("-" + RIGHT);
        // Do segundo em diante, sem espera.
        mouse.onBackKey(true);
        expect("+" + RIGHT);
        mouse.onBackKey(false);
        expect("-" + RIGHT);
    }

    @Test
    public void aRightClickFasterThanTheWaitIsNotLost() {
        mouse.onBackKey(true);
        mouse.onBackKey(false);
        timePasses();
        expect("+" + RIGHT, "-" + RIGHT);
    }

    @Test
    public void aRightClickSentBothWaysCountsOnce() {
        mouse.onBackKey(true);
        mouse.onButton(RIGHT, true);
        timePasses();
        mouse.onButton(RIGHT, false);
        mouse.onBackKey(false);
        expect("+" + RIGHT, "-" + RIGHT);
    }

    @Test
    public void anOldWaitDoesNotAnswerForANewPress() {
        mouse.onBackKey(true);
        mouse.onButton(BACK, true);
        mouse.onButton(BACK, false);
        mouse.onBackKey(false);
        mouse.onBackKey(true);
        Runnable old = waiting.get(0);
        old.run();
        mouse.onButton(BACK, true);
        assertEquals(Collections.emptyList(), rightClicks());
    }

    private List<String> rightClicks() {
        List<String> out = new ArrayList<>();
        for (String event : sent) if (event.endsWith(String.valueOf(RIGHT)) && event.length() == 2) out.add(event);
        return out;
    }
}
