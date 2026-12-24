package io.github.solutions418.bankshot;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.AlertDialog;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Locale;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;

/** Drives the real screen off-device and writes PNGs to app/build/screenshots/. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, qualifiers = "w411dp-h891dp-port-xxhdpi")
public class ScreenshotTest {

    private static final float FRAME = 1f / 60f;

    @Before
    public void setUp() {
        Locale.setDefault(Locale.US);
        prefs().edit().clear().commit();
    }

    private static android.content.SharedPreferences prefs() {
        return RuntimeEnvironment.getApplication().getSharedPreferences(MainActivity.PREFS, 0);
    }

    private MainActivity start() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        ShadowLooper.idleMainLooper();
        return a;
    }

    private static void run(GameView v, float seconds) {
        for (float t = 0; t < seconds; t += FRAME) v.advance(FRAME);
    }

    private static void tapWorld(GameView v, float x, float y) {
        v.touchDown(x, y);
        v.touchUp(x, y);
    }

    private static void tapButton(GameView v, float[] r) {
        tapWorld(v, (r[0] + r[2]) / 2, (r[1] + r[3]) / 2);
    }

    private static void tapTile(GameView v, int n) {
        float[] c = GameView.tileCentre(n);
        tapWorld(v, c[0], c[1]);
    }

    /** Play a level from the stored solutions in GameTest. */
    private static void playSolution(GameView v, int n) {
        double[] sol = GameTest.SOLUTIONS[n - 1];
        for (int i = 0; i < sol.length; i += 2) {
            assertTrue(v.shoot(Math.toRadians(sol[i]), sol[i + 1]));
            for (int k = 0; k < 4000 && v.gameForTest().rolling; k++) v.advance(FRAME);
            run(v, 0.6f);
        }
    }

    @Test
    public void playThrough() throws Exception {
        MainActivity a = start();
        GameView v = a.gameView();
        run(v, 1.5f);
        assertEquals(GameView.Phase.TITLE, v.phase());
        render(a, "1_title");

        tapWorld(v, 500, 800);
        assertEquals(GameView.Phase.SELECT, v.phase());
        run(v, 0.2f);
        render(a, "2_levels_new");

        // level 2 is locked until level 1 is cleared
        tapTile(v, 2);
        assertEquals(GameView.Phase.SELECT, v.phase());
        tapTile(v, 1);
        assertEquals(GameView.Phase.PLAY, v.phase());
        assertEquals(1, v.levelNo());
        Game g = v.gameForTest();
        run(v, 0.5f);
        render(a, "3_level1");

        // aim straight up: pull straight down
        float bx = (float) g.x, by = (float) g.y;
        v.touchDown(bx, by);
        v.touchMove(bx, by + 150);
        v.touchMove(bx + 4, by + 300);
        assertTrue(v.traceCount() > 10);
        run(v, 0.1f);
        render(a, "4_aim");
        // the aiming line is short: it never shows more than its length of path
        assertEquals(Game.State.AIM, g.state);
        v.touchUp(bx + 4, by + 300);
        assertEquals(1, g.shots);
        assertTrue(g.rolling);
        run(v, 0.25f);
        render(a, "5_rolling");
        for (int k = 0; k < 4000 && g.state != Game.State.CLEARED; k++) v.advance(FRAME);
        assertEquals(Game.State.CLEARED, g.state);
        assertEquals(3, g.stars);
        run(v, 1.6f);
        render(a, "6_cleared");
        assertEquals(3, a.stars(1));

        // Next
        tapButton(v, GameView.PANEL_RIGHT);
        assertEquals(2, v.levelNo());
        assertEquals(Game.State.AIM, v.gameForTest().state);

        // a pull that is too short is no shot
        g = v.gameForTest();
        v.touchDown((float) g.x, (float) g.y);
        v.touchUp((float) g.x + 10, (float) g.y + 10);
        assertEquals(0, g.shots);

        // waste every shot sideways to fail
        for (int i = 0; i < g.level.limit; i++) {
            assertTrue(v.shoot(0, 0.12));
            for (int k = 0; k < 4000 && g.rolling; k++) v.advance(FRAME);
        }
        assertEquals(Game.State.FAILED, g.state);
        run(v, 1.0f);
        render(a, "7_failed");
        tapButton(v, GameView.PANEL_LEFT); // retry
        assertEquals(2, v.levelNo());
        assertEquals(0, v.gameForTest().shots);

        // back to the list: level 2 is open now
        tapButton(v, GameView.LEVELS_BTN);
        assertEquals(GameView.Phase.SELECT, v.phase());
        assertTrue(v.back());
        assertEquals(GameView.Phase.TITLE, v.phase());
        assertTrue(!v.back());
    }

    @Test
    public void savedStarsShowOnTheList() throws Exception {
        prefs().edit().putString(MainActivity.KEY_STARS, "3323213332123332").putInt(MainActivity.KEY_LAST, 17).commit();
        MainActivity a = start();
        GameView v = a.gameView();
        tapWorld(v, 500, 800);
        run(v, 0.3f);
        render(a, "8_levels_saved");
        assertEquals(39, v.totalStars());
        // level 17 is open, 18 is not
        tapTile(v, 18);
        assertEquals(GameView.Phase.SELECT, v.phase());
        tapTile(v, 17);
        assertEquals(17, v.levelNo());
        run(v, 0.5f);
        render(a, "9_movers_aim");
        Game g = v.gameForTest();
        double[] sol = GameTest.SOLUTIONS[16];
        v.shoot(Math.toRadians(sol[0]), sol[1]);
        run(v, 0.45f);
        render(a, "10_movers_rolling");
    }

    @Test
    public void everyLevelDraws() throws Exception {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Levels.count(); i++) sb.append('1');
        prefs().edit().putString(MainActivity.KEY_STARS, sb.toString()).commit();
        MainActivity a = start();
        GameView v = a.gameView();
        for (int n = 1; n <= Levels.count(); n++) {
            v.playLevel(n);
            run(v, 0.2f);
            if (n == 24 || n == 29 || n == 32) render(a, String.format(Locale.US, "L%02d", n));
            playSolution(v, n);
            assertEquals("level " + n, Game.State.CLEARED, v.gameForTest().state);
        }
    }

    /** Android 16 may ignore the portrait lock on tablets: the arena still fits. */
    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    public void wideScreen() throws Exception {
        MainActivity a = start();
        GameView v = a.gameView();
        tapWorld(v, 500, 800);
        tapTile(v, 1);
        run(v, 0.5f);
        float[] tl = v.toScreen(0, -GameView.TOP), br = v.toScreen((float) Game.W, (float) Game.H + GameView.BOTTOM);
        assertTrue(tl[0] >= 0 && tl[1] >= 0);
        assertTrue(br[0] <= v.getWidth() && br[1] <= v.getHeight() + 1);
        render(a, "11_wide");
    }

    @Test
    public void soundSwitch() throws Exception {
        MainActivity a = start();
        View s = a.findViewById(R.id.sound);
        assertTrue(s.getAlpha() < 0.6f);
        assertTrue(!a.muted());
        s.performClick();
        assertTrue(a.muted());
        assertEquals(a.getString(R.string.sound_on), s.getContentDescription());
        s.performClick();
        assertTrue(!a.muted());
    }

    @Test
    public void soundsAreValidWav() {
        byte[] w = Sound.wav(Sound.bell(523.25, 0.5, 0.3));
        assertEquals(44 + 2 * Sound.knock(200, 0.1).length, Sound.wav(Sound.knock(200, 0.1)).length);
        assertTrue(Sound.whoosh(0.3, 150).length > 0);
        assertEquals('R', w[0]);
        assertEquals('W', w[8]);
        assertEquals(44 + 44100 / 2 * 2, w.length);
    }

    @Test
    public void aboutBox() throws Exception {
        MainActivity a = start();
        View info = a.findViewById(R.id.about);
        assertTrue(info.getAlpha() < 0.6f);
        info.performClick();
        ShadowLooper.idleMainLooper();
        AlertDialog d = a.aboutDialog();
        assertTrue(d.isShowing());
        TextView tv = findText(d.getWindow().getDecorView());
        String s = tv.getText().toString();
        assertTrue(s, s.contains("Version " + BuildConfig.VERSION_NAME));
        assertTrue(s, s.contains("github.com/solutions418/bank-shot"));
        renderDialog(d, "12_about");
    }

    @Test
    public void noPermissions() throws Exception {
        PackageInfo pi = RuntimeEnvironment.getApplication().getPackageManager().getPackageInfo(
                RuntimeEnvironment.getApplication().getPackageName(), PackageManager.GET_PERMISSIONS);
        assertNull(pi.requestedPermissions);
    }

    @Test
    public void icon() throws Exception {
        Drawable icon = RuntimeEnvironment.getApplication().getDrawable(R.mipmap.ic_launcher);
        int size = 432;
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        icon.setBounds(0, 0, size, size);
        icon.draw(new Canvas(bmp));
        save(bmp, "icon");
    }

    private static TextView findText(View v) {
        if (v instanceof TextView && ((TextView) v).getText().toString().contains("Version")) return (TextView) v;
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                TextView t = findText(g.getChildAt(i));
                if (t != null) return t;
            }
        }
        return null;
    }

    private void render(android.app.Activity a, String name) throws Exception {
        ShadowLooper.idleMainLooper();
        View root = a.getWindow().getDecorView();
        Bitmap bmp = Bitmap.createBitmap(root.getWidth(), root.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        c.drawColor(a.getColor(R.color.background));
        root.draw(c);
        save(bmp, name);
    }

    private void renderDialog(AlertDialog d, String name) throws Exception {
        View root = d.getWindow().getDecorView();
        Bitmap bmp = Bitmap.createBitmap(Math.max(1, root.getWidth()), Math.max(1, root.getHeight()),
                Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(bmp));
        save(bmp, name);
    }

    private static void save(Bitmap bmp, String name) throws Exception {
        File dir = new File("build/screenshots");
        dir.mkdirs();
        try (FileOutputStream out = new FileOutputStream(new File(dir, name + ".png"))) {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }
}
