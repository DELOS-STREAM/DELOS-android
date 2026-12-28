package com.limelight.binding.input;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyByte;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyShort;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.os.Looper;
import android.view.KeyEvent;

import androidx.test.core.app.ApplicationProvider;

import com.limelight.console.ConsoleConnection;
import com.limelight.nvstream.input.ControllerPacket;
import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.shadows.ShadowGameManager;
import com.limelight.shadows.ShadowMoonBridge;
import com.limelight.ui.GameGestures;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.lang.reflect.Field;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/** On an XBOX, Back is the XBOX button from the press to the release. Select + Start opens the stream menu before
 * these keys get here (ButtonShortcutTest). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, shadows = {ShadowMoonBridge.class, ShadowGameManager.class})
public class BackIsGuideTest {
    private static final int GUIDE = ControllerPacket.SPECIAL_BUTTON_FLAG;
    private final GameGestures gestures = mock(GameGestures.class);
    private final List<Integer> sent = new ArrayList<>();
    private ControllerHandler handler;

    @Before
    public void setUp() throws Exception {
        handler = handler(true);
    }

    private ControllerHandler handler(boolean backIsGuide) throws Exception {
        ConsoleConnection conn = mock(ConsoleConnection.class);
        when(conn.getBackIsGuide()).thenReturn(backIsGuide);
        doAnswer(call -> {
            sent.add(call.getArgument(2));
            return null;
        }).when(conn).sendControllerInput(anyShort(), anyShort(), anyInt(), anyByte(), anyByte(), anyShort(), anyShort(), anyShort(), anyShort());
        PreferenceConfiguration prefs = PreferenceConfiguration.readPreferences(ApplicationProvider.getApplicationContext());
        ControllerHandler made = new ControllerHandler(Robolectric.buildActivity(Activity.class).setup().get(), conn, gestures, prefs);
        // As in ControllerHandlerSendTest: the Shield extensions get their null binder now
        try {
            shadowOf(Looper.getMainLooper()).idle();
        } catch (NullPointerException expectedNullBinder) {
            // nothing else is pending
        }
        // The context without a device leaves Back to the system; a handheld's own controls do not
        Field field = ControllerHandler.class.getDeclaredField("defaultContext");
        field.setAccessible(true);
        ((ControllerHandler.InputDeviceContext) field.get(made)).ignoreBack = false;
        return made;
    }

    @After
    public void tearDown() {
        handler.destroy();
    }

    private void down(int keyCode, long at, int repeat) {
        assertTrue(handler.handleButtonDown(new KeyEvent(0, at, KeyEvent.ACTION_DOWN, keyCode, repeat, 0, 0, 0)));
    }

    private void up(int keyCode, long at) {
        assertTrue(handler.handleButtonUp(new KeyEvent(0, at, KeyEvent.ACTION_UP, keyCode, 0, 0, 0, 0)));
    }

    private void idle(long ms) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));
    }

    @Test
    public void backIsHeldForAsLongAsTheFingerHoldsIt() {
        down(KeyEvent.KEYCODE_BACK, 0, 0);
        assertEquals("on the press, not after a hold", List.of(GUIDE), sent);
        idle(3000);
        down(KeyEvent.KEYCODE_BACK, 3000, 1);
        assertEquals(List.of(GUIDE), sent);
        up(KeyEvent.KEYCODE_BACK, 3000);
        assertEquals(List.of(GUIDE, 0), sent);
        verify(gestures, never()).showGameMenu();
    }

    @Test
    public void aShortBackIsAShortPressAndNoMenu() {
        down(KeyEvent.KEYCODE_BACK, 0, 0);
        up(KeyEvent.KEYCODE_BACK, 40);
        idle(1000);
        assertEquals(List.of(GUIDE, 0), sent);
        verify(gestures, never()).showGameMenu();
    }

    @Test
    public void aMenuOrALostFocusLetsGoAndTheRestOfTheHoldDoesNotPressAgain() {
        down(KeyEvent.KEYCODE_BACK, 0, 0);
        handler.releaseBackGuide();
        assertEquals(List.of(GUIDE, 0), sent);
        down(KeyEvent.KEYCODE_BACK, 800, 9);
        up(KeyEvent.KEYCODE_BACK, 900);
        handler.releaseBackGuide();
        assertEquals("neither the repeats nor the release reach the console", List.of(GUIDE, 0), sent);
        down(KeyEvent.KEYCODE_BACK, 2000, 0);
        assertEquals("a new press counts", List.of(GUIDE, 0, GUIDE), sent);
    }

    @Test
    public void theSystemsBackGestureIsOneShortPress() {
        handler.tapGuide();
        assertEquals(List.of(GUIDE), sent);
        idle(500);
        assertEquals(List.of(GUIDE, 0), sent);
    }

    @Test
    public void onAPlayStationBackStaysATapForTheMenuAndAHoldForPs() throws Exception {
        handler.destroy();
        handler = handler(false);
        sent.clear();
        down(KeyEvent.KEYCODE_BACK, 0, 0);
        assertEquals(List.of(), sent);
        up(KeyEvent.KEYCODE_BACK, 40);
        verify(gestures).showGameMenu();
        handler.releaseBackGuide();
        assertEquals(List.of(), sent);
    }
}
