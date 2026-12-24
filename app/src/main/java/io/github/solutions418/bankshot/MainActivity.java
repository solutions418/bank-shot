package io.github.solutions418.bankshot;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Insets;
import android.os.Build;
import android.os.Bundle;
import android.text.Html;
import android.text.method.LinkMovementMethod;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.ImageButton;
import android.widget.TextView;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

public class MainActivity extends Activity implements GameView.Host {

    static final String PREFS = "bank_shot";
    /** One digit per level: the most stars won there (0 = not cleared). */
    static final String KEY_STARS = "stars";
    static final String KEY_LAST = "last";
    static final String KEY_MUTED = "muted";

    private GameView game;
    private View about;
    private ImageButton soundButton;
    private Sound sound;
    private AlertDialog aboutDialog;
    private boolean resumed;
    private boolean focused;
    private OnBackInvokedCallback backCallback;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        setContentView(R.layout.activity_main);
        sound = new Sound(this);
        sound.setMuted(muted());
        game = findViewById(R.id.game);
        about = findViewById(R.id.about);
        soundButton = findViewById(R.id.sound);
        game.setHost(this);
        about.setOnClickListener(v -> showAbout());
        soundButton.setOnClickListener(v -> {
            boolean m = !muted();
            prefs().edit().putBoolean(KEY_MUTED, m).apply();
            sound.setMuted(m);
            showSoundState();
        });
        showSoundState();

        if (Build.VERSION.SDK_INT >= 33) {
            backCallback = () -> {
                if (!game.back()) finish();
            };
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, backCallback);
        }

        View root = findViewById(R.id.root);
        if (Build.VERSION.SDK_INT >= 30) {
            // draw under the status and navigation bars; keep the buttons clear of them
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                placeForInsets(i.top, i.bottom, i.left, i.right);
                return WindowInsets.CONSUMED;
            });
        } else {
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                placeForInsets(insets.getSystemWindowInsetTop(), insets.getSystemWindowInsetBottom(),
                        insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetRight());
                return insets.consumeSystemWindowInsets();
            });
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    @android.annotation.SuppressLint("GestureBackNavigation") // Android 13+ uses the callback above
    public void onBackPressed() {
        // only reached before Android 13
        if (!game.back()) super.onBackPressed();
    }

    private void placeForInsets(int top, int bottom, int left, int right) {
        int m = Math.round(6 * getResources().getDisplayMetrics().density);
        ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) about.getLayoutParams();
        lp.topMargin = top + m;
        lp.rightMargin = right + m;
        about.setLayoutParams(lp);
        ViewGroup.MarginLayoutParams sp = (ViewGroup.MarginLayoutParams) soundButton.getLayoutParams();
        sp.topMargin = top + m;
        sp.leftMargin = left + m;
        soundButton.setLayoutParams(sp);
        game.setInsets(top, bottom);
    }

    private void showSoundState() {
        boolean m = muted();
        soundButton.setImageResource(m ? R.drawable.ic_sound_off : R.drawable.ic_sound_on);
        soundButton.setContentDescription(getString(m ? R.string.sound_on : R.string.sound_off));
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        updateRunning();
    }

    @Override
    protected void onPause() {
        resumed = false;
        updateRunning();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (backCallback != null && Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(backCallback);
        }
        sound.release();
        super.onDestroy();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        focused = hasFocus;
        updateRunning();
    }

    /** The game only runs while it is in front and nothing (like the info box) covers it. */
    private void updateRunning() {
        boolean dialogUp = aboutDialog != null && aboutDialog.isShowing();
        game.setRunning(resumed && focused && !dialogUp);
    }

    private SharedPreferences prefs() {
        return getSharedPreferences(PREFS, MODE_PRIVATE);
    }

    boolean muted() {
        return prefs().getBoolean(KEY_MUTED, false);
    }

    @Override
    public int stars(int level) {
        String s = prefs().getString(KEY_STARS, "");
        if (level < 1 || level > s.length()) return 0;
        int v = s.charAt(level - 1) - '0';
        return v >= 0 && v <= 3 ? v : 0;
    }

    @Override
    public void saveStars(int level, int stars) {
        StringBuilder s = new StringBuilder(prefs().getString(KEY_STARS, ""));
        while (s.length() < level) s.append('0');
        s.setCharAt(level - 1, (char) ('0' + stars));
        prefs().edit().putString(KEY_STARS, s.toString()).apply();
    }

    @Override
    public int lastLevel() {
        return Math.max(1, prefs().getInt(KEY_LAST, 1));
    }

    @Override
    public void setLastLevel(int level) {
        prefs().edit().putInt(KEY_LAST, level).apply();
    }

    @Override
    public Sound sound() {
        return sound;
    }

    private void showAbout() {
        TextView tv = new TextView(this);
        int pad = Math.round(24 * getResources().getDisplayMetrics().density);
        tv.setPadding(pad, pad / 2, pad, 0);
        tv.setTextSize(15);
        tv.setTextColor(getColor(R.color.text_primary));
        tv.setLinkTextColor(getColor(R.color.accent));
        tv.setText(Html.fromHtml(getString(R.string.about_html, BuildConfig.VERSION_NAME),
                Html.FROM_HTML_MODE_LEGACY));
        tv.setMovementMethod(LinkMovementMethod.getInstance());
        aboutDialog = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(R.string.app_name)
                .setIcon(R.mipmap.ic_launcher)
                .setView(tv)
                .setPositiveButton(R.string.close, null)
                .create();
        aboutDialog.setOnDismissListener(d -> updateRunning());
        aboutDialog.show();
        updateRunning();
    }

    // ------------------------------------------------------------ tests

    GameView gameView() {
        return game;
    }

    AlertDialog aboutDialog() {
        return aboutDialog;
    }
}
