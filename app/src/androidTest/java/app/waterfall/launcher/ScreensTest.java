/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import static org.junit.Assert.assertNotNull;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.view.KeyEvent;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.uiautomator.By;
import androidx.test.uiautomator.BySelector;
import androidx.test.uiautomator.UiDevice;
import androidx.test.uiautomator.UiObject2;
import androidx.test.uiautomator.Until;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.regex.Pattern;

/**
 * Opens the main screens the way a person would, on an emulator or a phone, and checks that what
 * should be there is there. It catches crashes and dead screens; how things look still needs eyes
 * (RELEASING.md has the list).
 *
 * <p>Run with {@code ./gradlew connectedDebugAndroidTest}, or the green arrow in Android Studio. It
 * tests the debug build, which has its own settings, so your own Waterfall isn't touched.
 */
@RunWith(AndroidJUnit4.class)
public class ScreensTest {
    /** Long enough for a slow emulator. Nothing waits this long unless it is about to fail. */
    private static final long WAIT_MS = 30_000;

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private final Context context = instrumentation.getTargetContext();
    private final UiDevice device = UiDevice.getInstance(instrumentation);

    /** Every test starts on the home screen, with the welcome card already dismissed. */
    @Before
    public void openHome() {
        WaterfallApp app = (WaterfallApp) context.getApplicationContext();
        instrumentation.runOnMainSync(() -> app.prefs.put(Prefs.SETUP_DONE, true));
        open(HomeActivity.class);
        waitForHome();
    }

    private void open(Class<?> activity) {
        context.startActivity(new Intent(context, activity)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
    }

    /** Narrows a selector to Waterfall's own windows, leaving out the keyboard and status bar. */
    private BySelector ours(BySelector what) {
        return what.pkg(context.getPackageName());
    }

    private UiObject2 waitFor(BySelector what) {
        UiObject2 found = device.wait(Until.findObject(what), WAIT_MS);
        assertNotNull("not on screen: " + what, found);
        return found;
    }

    /** Waits for the clock ("10:25" or "10:25 PM"), which only the home screen has. */
    private void waitForHome() {
        waitFor(ours(By.text(Pattern.compile("\\d{1,2}:\\d{2}.*"))));
    }

    private void swipe(double fromX, double fromY, double toX, double toY, int steps) {
        int w = device.getDisplayWidth(), h = device.getDisplayHeight();
        device.swipe((int) (w * fromX), (int) (h * fromY), (int) (w * toX), (int) (h * toY), steps);
    }

    private UiObject2 openSearch() {
        swipe(0.5, 0.7, 0.5, 0.3, 20);
        return waitFor(ours(By.clazz("android.widget.EditText")));
    }

    @Test
    public void swipingUpOpensSearch() {
        openSearch().setText("waterfall");
        waitFor(ours(By.textStartsWith("Waterfall")));
    }

    @Test
    public void searchAnswersSums() {
        openSearch().setText("12*3");
        waitFor(ours(By.textContains("36")));
    }

    @Test
    public void backLeavesSearch() {
        openSearch().setText("waterfall");
        device.pressKeyCode(KeyEvent.KEYCODE_BACK); // the keyboard
        device.pressKeyCode(KeyEvent.KEYCODE_BACK); // the app list
        waitForHome();
    }

    @Test
    public void slidingAlongTheLettersShowsTheAppList() {
        // The strip runs along the right edge. Letting go on a letter leaves the list open.
        swipe(0.99, 0.4, 0.99, 0.6, 60);
        waitFor(ours(By.textStartsWith("Waterfall")));
    }

    @Test
    public void holdingEmptySpaceOpensTheHomeMenu() {
        // Between the clock and the favorites there is always some empty space on a fresh install.
        swipe(0.5, 0.35, 0.5, 0.35, 200);
        waitFor(ours(By.text("Waterfall settings"))).click();
        waitFor(ours(By.text("Setup")));
    }

    @Test
    public void settingsScrollFromTopToBottom() {
        open(SettingsActivity.class);
        waitFor(ours(By.text("Setup")));
        for (String section : new String[]{"Look", "Home screen", "Search", "Gestures", "Apps", "Backup", "Reset",
                "Updates", "About", "Credits"}) {
            for (int i = 0; i < 20 && !device.hasObject(ours(By.text(section))); i++) {
                swipe(0.5, 0.75, 0.5, 0.35, 40);
            }
            waitFor(ours(By.text(section)));
        }
    }

    @Test
    public void changingASettingUpdatesItsRow() {
        open(SettingsActivity.class);
        for (int i = 0; i < 20 && !device.hasObject(ours(By.text("Text size"))); i++) {
            swipe(0.5, 0.75, 0.5, 0.5, 40);
        }
        waitFor(ours(By.text("Text size"))).click();
        waitFor(ours(By.text("Large"))).click();
        waitFor(ours(By.text("Text size"))); // the dialog closed and the list was rebuilt
        waitFor(ours(By.text("Large")));
    }
}
