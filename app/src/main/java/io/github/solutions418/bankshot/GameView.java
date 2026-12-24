package io.github.solutions418.bankshot;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BlendMode;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Build;
import android.util.AttributeSet;
import android.view.Choreographer;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import java.util.Random;

/**
 * Draws everything and turns touches into shots. All drawing is done in world
 * units (the arena is 1000 x 1600) on a scaled canvas, so every screen shows the
 * same arena; the bands above and below hold the level name, shots and buttons.
 */
public class GameView extends View implements Game.Listener, Choreographer.FrameCallback {

    public interface Host {
        /** Stars won on a level so far (0 = not cleared yet). */
        int stars(int level);

        void saveStars(int level, int stars);

        /** The level last played, to open the level list on it. */
        int lastLevel();

        void setLastLevel(int level);

        Sound sound();
    }

    enum Phase { TITLE, SELECT, PLAY }

    // colours
    private static final int BG = 0xFF060912;
    private static final int ARENA_TOP = 0xFF101A30, ARENA_BOTTOM = 0xFF0A1022;
    private static final int GRID = 0x10FFFFFF;
    private static final int STEEL = 0xFF9DB2D8, STEEL_DARK = 0xFF5C6E92, STEEL_LIGHT = 0xFFD7E2F7;
    private static final int PINK = 0xFFFF4FA3, PINK_LIGHT = 0xFFFFB3D6;
    private static final int VIOLET = 0xFFA77BFF;
    private static final int TEAL = 0xFF3FE0C5;
    private static final int ORANGE = 0xFFFF9500;
    private static final int GOLD = 0xFFFFD45C;
    private static final int DIM = 0xFF8592B0;
    private static final int TEXT = 0xFFECEFF4;
    private static final int BALL_GLOW = 0xFFFFE2B0;

    /** World units above and below the arena. */
    static final float TOP = 250f, BOTTOM = 190f, MARGIN = 22f;
    /** Pulling back this far (world units) is full power. */
    static final float PULL_MAX = 460f;
    /** A pull shorter than this is no shot. */
    static final float PULL_DEAD = 34f;
    /** How much of the path the aiming line shows. */
    static final float TRACE_LEN = 270f;

    private Host host;
    private Phase phase = Phase.TITLE;
    private int levelNo = 1;
    private Game game;

    // aiming
    private boolean aiming;
    private float downX, downY, dragX, dragY;
    private double aimAngle, aimPower;
    private boolean aimValid;
    private final float[] trace = new float[2 * 400];
    private int traceN;
    private boolean holding;

    // timers
    private float resultTime = -1f;
    private float clock;
    private float levelTime;
    private float shotsFlash = 9f;
    private float moverShow, rewindFrom, rewindAge = 9f;
    private float lastMoverT;
    private float sinkAge = 9f, sinkX, sinkY;
    private final float[] targetAge = new float[64];
    private float lastBounceSound;

    // title demo
    private Game demo;
    private float demoWait;
    private int demoShot;

    private boolean running, attached;
    private long lastFrame;

    // layout
    private float scale = 1f, originX, originY;
    private int insetTop, insetBottom;

    // particles, world units
    private static final int MAX_PARTS = 600;
    private final float[] px = new float[MAX_PARTS], py = new float[MAX_PARTS];
    private final float[] pvx = new float[MAX_PARTS], pvy = new float[MAX_PARTS];
    private final float[] plife = new float[MAX_PARTS], pmax = new float[MAX_PARTS], psize = new float[MAX_PARTS];
    private final int[] pcol = new int[MAX_PARTS];
    private final boolean[] pring = new boolean[MAX_PARTS];
    private int nextPart;
    private final Random fx = new Random();

    // ball trail
    private static final int TRAIL = 22;
    private final float[] tx = new float[TRAIL], ty = new float[TRAIL];
    private int trailHead, trailCount;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final RectF src = new RectF();
    private final Path star = new Path();
    private final Path tmp = new Path();
    private final Typeface heavy = Typeface.create("sans-serif-black", Typeface.NORMAL);
    private final Typeface medium = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private final Bitmap glowSprite;
    private final java.util.HashMap<Integer, Bitmap> glows = new java.util.HashMap<>();
    private final Shader arenaShader;
    private final Shader titleShade;
    private Shader[] pitShaders = new Shader[0];

    public GameView(Context c) {
        this(c, null);
    }

    public GameView(Context c, AttributeSet a) {
        super(c, a);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        text.setTextAlign(Paint.Align.CENTER);
        glow.setBlendMode(BlendMode.PLUS);
        glowSprite = makeGlow();
        arenaShader = new LinearGradient(0, 0, 0, (float) Game.H, ARENA_TOP, ARENA_BOTTOM, Shader.TileMode.CLAMP);
        titleShade = new RadialGradient((float) Game.W / 2, 700, 600, new int[]{0xD0060912, 0x80060912, 0x00060912},
                new float[]{0f, 0.6f, 1f}, Shader.TileMode.CLAMP);
        makeStar();
        setFocusable(true);
        setContentDescription(c.getString(R.string.game_description));
        loadLevel(1);
        startDemo();
    }

    public void setHost(Host h) {
        host = h;
        levelNo = Math.max(1, Math.min(Levels.count(), h.lastLevel()));
        loadLevel(levelNo);
    }

    public void setInsets(int top, int bottom) {
        insetTop = top;
        insetBottom = bottom;
        layout(getWidth(), getHeight());
        invalidate();
    }

    // ------------------------------------------------------------ frame loop

    public void setRunning(boolean r) {
        if (r == running) return;
        running = r;
        lastFrame = 0;
        if (!r) {
            aiming = false;
            holding = false;
        }
        if (r && attached) Choreographer.getInstance().postFrameCallback(this);
        if (!r) Choreographer.getInstance().removeFrameCallback(this);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached = true;
        if (running) Choreographer.getInstance().postFrameCallback(this);
    }

    @Override
    protected void onDetachedFromWindow() {
        attached = false;
        Choreographer.getInstance().removeFrameCallback(this);
        super.onDetachedFromWindow();
    }

    @Override
    public void doFrame(long nanos) {
        if (!running) return;
        float dt = lastFrame == 0 ? 0f : (nanos - lastFrame) / 1e9f;
        lastFrame = nanos;
        advance(dt);
        invalidate();
        Choreographer.getInstance().postFrameCallback(this);
    }

    void advance(float dt) {
        dt = Math.min(dt, 0.05f);
        clock += dt;
        levelTime += dt;
        shotsFlash += dt;
        sinkAge += dt;
        lastBounceSound += dt;
        for (int i = 0; i < targetAge.length; i++) targetAge[i] += dt;
        if (resultTime >= 0) resultTime += dt;

        if (phase == Phase.TITLE) {
            stepDemo(dt);
        } else if (phase == Phase.PLAY) {
            // holding a finger down while the ball rolls plays it three times as fast
            game.update(holding && game.rolling ? dt * 3 : dt);
            if (game.rolling) {
                lastMoverT = (float) game.t;
                moverShow = lastMoverT;
                rewindAge = 9f;
            } else {
                rewindAge += dt;
                float k = Math.min(1f, rewindAge / 0.5f);
                moverShow = rewindFrom * (1f - k * k * (3 - 2 * k));
            }
            recordTrail(game);
        }

        float drag = (float) Math.exp(-dt * 3f);
        for (int i = 0; i < MAX_PARTS; i++) {
            if (plife[i] <= 0) continue;
            plife[i] -= dt;
            px[i] += pvx[i] * dt;
            py[i] += pvy[i] * dt;
            pvx[i] *= drag;
            pvy[i] *= drag;
        }
    }

    private void recordTrail(Game g) {
        if (!g.rolling) {
            if (trailCount > 0) trailCount--;
            return;
        }
        trailHead = (trailHead + 1) % TRAIL;
        tx[trailHead] = (float) g.x;
        ty[trailHead] = (float) g.y;
        if (trailCount < TRAIL) trailCount++;
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        layout(w, h);
    }

    private void layout(int w, int h) {
        if (w <= 0 || h <= 0) return;
        float availH = h - insetTop - insetBottom;
        float needW = (float) Game.W + 2 * MARGIN;
        float needH = TOP + (float) Game.H + BOTTOM;
        scale = Math.min(w / needW, availH / needH);
        originX = (w - (float) Game.W * scale) / 2f;
        originY = insetTop + (availH - needH * scale) / 2f + TOP * scale;
    }

    // ------------------------------------------------------------ levels

    private void loadLevel(int n) {
        levelNo = n;
        game = new Game(Levels.get(n));
        game.setListener(this);
        aiming = false;
        aimValid = false;
        resultTime = -1f;
        levelTime = 0;
        moverShow = rewindFrom = lastMoverT = 0;
        rewindAge = 9f;
        sinkAge = 9f;
        trailCount = 0;
        java.util.Arrays.fill(targetAge, 9f);
        for (int i = 0; i < MAX_PARTS; i++) plife[i] = 0;
    }

    void playLevel(int n) {
        loadLevel(n);
        phase = Phase.PLAY;
        if (host != null) host.setLastLevel(n);
        invalidate();
    }

    private boolean unlocked(int n) {
        return n == 1 || (host != null && host.stars(n - 1) > 0) || (host != null && host.stars(n) > 0);
    }

    int totalStars() {
        int s = 0;
        if (host != null) for (int i = 1; i <= Levels.count(); i++) s += host.stars(i);
        return s;
    }

    /** Back: from a level to the list, from the list to the title. False = leave the app. */
    boolean back() {
        if (phase == Phase.PLAY) {
            phase = Phase.SELECT;
            aiming = false;
        } else if (phase == Phase.SELECT) {
            phase = Phase.TITLE;
            startDemo();
        } else {
            return false;
        }
        invalidate();
        return true;
    }

    // ------------------------------------------------------------ title demo

    /** A little arena on the title screen that plays the same bank shot over and over. */
    private static final Level DEMO = new Level("demo", 1, null)
            .wall(260, 860, 740, 860)
            .bumper(820, 260, 980, 420)
            .target(200, 350).target(450, 100);

    private void startDemo() {
        demo = new Game(DEMO);
        demoWait = 0.6f;
        demoShot = 0;
    }

    private void stepDemo(float dt) {
        if (demo.rolling) {
            demo.update(dt);
        } else {
            demoWait -= dt;
            if (demoWait <= 0) {
                if (demo.state != Game.State.AIM || demoShot >= 1) {
                    demo = new Game(DEMO);
                    demoShot = 0;
                }
                demo.shoot(Math.toRadians(-122), 0.86);
                demoShot++;
                demoWait = 1.4f;
            }
        }
        recordTrail(demo);
    }

    // ------------------------------------------------------------ input

    float worldX(float sx) {
        return (sx - originX) / scale;
    }

    float worldY(float sy) {
        return (sy - originY) / scale;
    }

    float[] toScreen(float wx, float wy) {
        return new float[]{originX + wx * scale, originY + wy * scale};
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float wx = worldX(e.getX()), wy = worldY(e.getY());
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                touchDown(wx, wy);
                return true;
            case MotionEvent.ACTION_MOVE:
                touchMove(wx, wy);
                return true;
            case MotionEvent.ACTION_UP:
                touchUp(wx, wy);
                performClick();
                return true;
            case MotionEvent.ACTION_CANCEL:
                aiming = false;
                holding = false;
                invalidate();
                return true;
        }
        return super.onTouchEvent(e);
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    void touchDown(float wx, float wy) {
        if (phase == Phase.PLAY && resultTime < 0 && game.state == Game.State.AIM && !game.rolling
                && wy > 0 && wy < Game.H) {
            aiming = true;
            downX = dragX = wx;
            downY = dragY = wy;
            aimValid = false;
        } else if (phase == Phase.PLAY && game.rolling) {
            holding = true;
        }
        invalidate();
    }

    void touchMove(float wx, float wy) {
        if (!aiming) return;
        dragX = wx;
        dragY = wy;
        updateAim();
        invalidate();
    }

    void touchUp(float wx, float wy) {
        holding = false;
        if (aiming) {
            dragX = wx;
            dragY = wy;
            updateAim();
            aiming = false;
            if (aimValid) shoot(aimAngle, aimPower);
            aimValid = false;
            invalidate();
            return;
        }
        tap(wx, wy);
    }

    private void updateAim() {
        float pxv = downX - dragX, pyv = downY - dragY;
        float len = (float) Math.hypot(pxv, pyv);
        aimValid = len >= PULL_DEAD;
        if (!aimValid) return;
        aimAngle = Math.atan2(pyv, pxv);
        aimPower = Math.min(1f, len / PULL_MAX);
        traceN = game.trace(aimAngle, aimPower, TRACE_LEN, trace);
    }

    /** Take a shot (also used by tests). */
    boolean shoot(double angle, double power) {
        if (!game.shoot(angle, power)) return false;
        trailCount = 0;
        shotsFlash = 0;
        Sound s = sound();
        if (s != null) s.shot(power);
        return true;
    }

    /** A tap (touch that wasn't an aim) at world coordinates. */
    void tap(float wx, float wy) {
        switch (phase) {
            case TITLE:
                phase = Phase.SELECT;
                break;
            case SELECT: {
                int n = tileAt(wx, wy);
                if (n > 0 && unlocked(n)) {
                    click();
                    playLevel(n);
                } else if (inRect(wx, wy, BACK_BTN)) {
                    click();
                    back();
                }
                break;
            }
            case PLAY:
                if (resultTime >= 0) {
                    if (resultTime < 0.5f) break;
                    if (inRect(wx, wy, PANEL_LEFT)) {
                        click();
                        playLevel(levelNo);
                    } else if (inRect(wx, wy, PANEL_RIGHT)) {
                        click();
                        if (game.state == Game.State.CLEARED && levelNo < Levels.count()) playLevel(levelNo + 1);
                        else back();
                    }
                    break;
                }
                if (inRect(wx, wy, LEVELS_BTN)) {
                    click();
                    back();
                } else if (inRect(wx, wy, RETRY_BTN)) {
                    click();
                    playLevel(levelNo);
                }
                break;
        }
        invalidate();
    }

    private void click() {
        Sound s = sound();
        if (s != null) s.click();
    }

    // buttons, in world units: left, top, right, bottom
    static final float[] LEVELS_BTN = {0, 1640, 280, 1760};
    static final float[] RETRY_BTN = {720, 1640, 1000, 1760};
    static final float[] PANEL = {110, 470, 890, 1130};
    static final float[] PANEL_LEFT = {150, 980, 485, 1090};
    static final float[] PANEL_RIGHT = {515, 980, 850, 1090};
    static final float[] BACK_BTN = {0, 1640, 280, 1760};

    private static boolean inRect(float x, float y, float[] r) {
        return x >= r[0] && x <= r[2] && y >= r[1] && y <= r[3];
    }

    static final int COLS = 4;

    private static int rows() {
        return (Levels.count() + COLS - 1) / COLS;
    }

    /** Level number under a point on the level list, or 0. */
    static int tileAt(float wx, float wy) {
        if (wx < 0 || wx >= Game.W || wy < 0 || wy >= Game.H) return 0;
        int col = (int) (wx / (Game.W / COLS));
        int row = (int) (wy / (Game.H / rows()));
        int n = row * COLS + col + 1;
        return n <= Levels.count() ? n : 0;
    }

    /** Centre of a level's tile on the list. */
    static float[] tileCentre(int n) {
        float tw = (float) Game.W / COLS, th = (float) Game.H / rows();
        return new float[]{((n - 1) % COLS + 0.5f) * tw, ((n - 1) / COLS + 0.5f) * th};
    }

    // ------------------------------------------------------------ game events

    @Override
    public void onBounce(int kind, double x, double y, double strength) {
        if (game == null || phase != Phase.PLAY) return;
        if (kind == Game.BUMPER_HIT) {
            ring((float) x, (float) y, PINK, 70f);
            sparks((float) x, (float) y, PINK_LIGHT, 8, 0.7f);
        } else if (strength > 300) {
            ring((float) x, (float) y, kind == Game.MOVER_HIT ? VIOLET : STEEL_LIGHT, 40f);
        }
        Sound s = sound();
        if (s != null && lastBounceSound > 0.05f && strength > 60) {
            lastBounceSound = 0;
            if (kind == Game.BUMPER_HIT) s.bumper();
            else s.wall((float) Math.min(1, strength / 1600));
        }
    }

    @Override
    public void onTarget(int index, int hitSoFar) {
        if (phase != Phase.PLAY) return;
        targetAge[index] = 0;
        double[] t = game.level.targets.get(index);
        sparks((float) t[0], (float) t[1], TEAL, 22, 1.1f);
        ring((float) t[0], (float) t[1], TEAL, 110f);
        Sound s = sound();
        if (s != null) s.target(hitSoFar);
        if (Build.VERSION.SDK_INT >= 30) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
    }

    @Override
    public void onSunk(int pit, double x, double y) {
        if (phase != Phase.PLAY) return;
        sinkAge = 0;
        sinkX = (float) x;
        sinkY = (float) y;
        trailCount = 0;
        Sound s = sound();
        if (s != null) s.sink();
    }

    @Override
    public void onCleared(int stars) {
        if (phase != Phase.PLAY) return;
        resultTime = 0;
        aiming = false;
        if (host != null && stars > host.stars(levelNo)) host.saveStars(levelNo, stars);
        Sound s = sound();
        if (s != null) s.cleared();
        if (Build.VERSION.SDK_INT >= 30) performHapticFeedback(HapticFeedbackConstants.CONFIRM);
        for (int k = 0; k < 50; k++) {
            float x = fx.nextFloat() * (float) Game.W, y = (float) Game.H * (0.25f + 0.5f * fx.nextFloat());
            spawn(x, y, (fx.nextFloat() - 0.5f) * 160f, -80f - fx.nextFloat() * 200f,
                    0.9f + fx.nextFloat() * 0.9f, 6f + fx.nextFloat() * 6f, k % 3 == 0 ? GOLD : k % 3 == 1 ? ORANGE : TEAL);
        }
    }

    @Override
    public void onFailed() {
        if (phase != Phase.PLAY) return;
        resultTime = 0;
        Sound s = sound();
        if (s != null) s.failed();
        if (Build.VERSION.SDK_INT >= 30) performHapticFeedback(HapticFeedbackConstants.REJECT);
    }

    @Override
    public void onShotOver() {
        rewindFrom = lastMoverT;
        rewindAge = 0;
    }

    private Sound sound() {
        return host != null ? host.sound() : null;
    }

    private void sparks(float x, float y, int col, int n, float power) {
        for (int k = 0; k < n; k++) {
            float a = fx.nextFloat() * 6.2832f;
            float sp = (120f + fx.nextFloat() * 380f) * power;
            spawn(x, y, (float) Math.cos(a) * sp, (float) Math.sin(a) * sp,
                    0.35f + fx.nextFloat() * 0.45f, 5f + fx.nextFloat() * 5f, col);
        }
    }

    private void ring(float x, float y, int col, float size) {
        int i = spawn(x, y, 0, 0, 0.35f, size, col);
        pring[i] = true;
    }

    private int spawn(float x, float y, float vx, float vy, float life, float size, int color) {
        int i = nextPart;
        nextPart = (nextPart + 1) % MAX_PARTS;
        px[i] = x; py[i] = y; pvx[i] = vx; pvy[i] = vy;
        plife[i] = life; pmax[i] = life; psize[i] = size; pcol[i] = color;
        pring[i] = false;
        return i;
    }

    // ------------------------------------------------------------ drawing

    @Override
    protected void onDraw(Canvas c) {
        if (getWidth() == 0) return;
        c.drawColor(BG);
        c.save();
        c.translate(originX, originY);
        c.scale(scale, scale);
        drawArenaBack(c);
        switch (phase) {
            case TITLE:
                c.save();
                c.clipRect(0, 0, (float) Game.W, (float) Game.H);
                drawLevel(c, demo, (float) demo.t, 0.55f);
                drawBall(c, demo, 0.55f);
                c.restore();
                drawTitle(c);
                break;
            case SELECT:
                drawSelect(c);
                break;
            case PLAY:
                c.save();
                c.clipRect(0, 0, (float) Game.W, (float) Game.H);
                drawLevel(c, game, moverShow, 1f);
                drawParticles(c);
                if (aiming && aimValid) drawAim(c);
                drawSink(c);
                drawBall(c, game, 1f);
                c.restore();
                drawHud(c);
                if (resultTime >= 0) drawResult(c);
                break;
        }
        drawArenaEdge(c);
        c.restore();
    }

    private void drawArenaBack(Canvas c) {
        fill.setShader(arenaShader);
        rect.set(0, 0, (float) Game.W, (float) Game.H);
        c.drawRoundRect(rect, 26, 26, fill);
        fill.setShader(null);
        if (phase == Phase.SELECT) return;
        stroke.setStrokeWidth(2f);
        stroke.setColor(GRID);
        for (int x = 100; x < Game.W; x += 100) c.drawLine(x, 0, x, (float) Game.H, stroke);
        for (int y = 100; y < Game.H; y += 100) c.drawLine(0, y, (float) Game.W, y, stroke);
    }

    private void drawArenaEdge(Canvas c) {
        stroke.setStrokeWidth(10f);
        stroke.setColor(STEEL_DARK);
        rect.set(-5, -5, (float) Game.W + 5, (float) Game.H + 5);
        c.drawRoundRect(rect, 30, 30, stroke);
        stroke.setStrokeWidth(3f);
        stroke.setColor(STEEL);
        rect.set(-9, -9, (float) Game.W + 9, (float) Game.H + 9);
        c.drawRoundRect(rect, 33, 33, stroke);
    }

    private void drawLevel(Canvas c, Game g, float moverT, float alpha) {
        Level lv = g.level;
        int a = Math.round(alpha * 255);

        // pits
        for (int pi = 0; pi < lv.pits.size(); pi++) {
            double[] p = lv.pits.get(pi);
            float x = (float) p[0], y = (float) p[1], r = (float) p[2];
            fill.setShader(pitShader(lv, pi));
            fill.setAlpha(a);
            c.drawCircle(x, y, r + 16, fill);
            fill.setShader(null);
            stroke.setStrokeWidth(3f);
            stroke.setColor(0x553D4C78);
            float sw = clock * 50f;
            for (int k = 0; k < 3; k++) {
                float rr = r * (0.35f + 0.2f * k);
                rect.set(x - rr, y - rr, x + rr, y + rr);
                c.drawArc(rect, sw + k * 120, 200, false, stroke);
            }
        }

        // targets
        for (int i = 0; i < lv.targets.size(); i++) {
            double[] t = lv.targets.get(i);
            float x = (float) t[0], y = (float) t[1];
            float r = (float) Game.TARGET_R;
            if (g.isHit(i) && g == game) {
                float k = Math.min(1f, targetAge[i] / 0.35f);
                stroke.setStrokeWidth(3f);
                stroke.setColor(withAlpha(TEAL, (int) (70 * alpha)));
                c.drawCircle(x, y, r, stroke);
                if (k < 1) {
                    fill.setColor(withAlpha(Color.WHITE, (int) (200 * (1 - k) * alpha)));
                    c.drawCircle(x, y, r * (1 + k), fill);
                }
                continue;
            }
            if (g.isHit(i)) continue;
            float pulse = 1f + 0.06f * (float) Math.sin(clock * 3.2f + i);
            drawGlow(c, x, y, r * 3.2f * pulse, TEAL, 0.35f * alpha);
            stroke.setStrokeWidth(7f);
            stroke.setColor(withAlpha(TEAL, a));
            c.drawCircle(x, y, r * pulse, stroke);
            fill.setColor(withAlpha(0xFFB8FFF1, a));
            tmp.reset();
            float d = r * 0.48f;
            tmp.moveTo(x, y - d);
            tmp.lineTo(x + d, y);
            tmp.lineTo(x, y + d);
            tmp.lineTo(x - d, y);
            tmp.close();
            c.drawPath(tmp, fill);
        }

        // walls
        for (double[] w : lv.walls) drawBar(c, w[0], w[1], w[2], w[3], (float) Game.WALL, STEEL, STEEL_LIGHT, a);
        for (double[] b : lv.blocks) {
            fill.setColor(withAlpha(STEEL, a));
            c.drawCircle((float) b[0], (float) b[1], (float) b[2], fill);
            stroke.setStrokeWidth(3f);
            stroke.setColor(withAlpha(STEEL_LIGHT, a));
            c.drawCircle((float) b[0], (float) b[1], (float) b[2] - 5, stroke);
        }

        // bumpers
        for (double[] b : lv.bumpers) {
            float mx = (float) (b[0] + b[2]) / 2, my = (float) (b[1] + b[3]) / 2;
            float len = (float) Math.hypot(b[2] - b[0], b[3] - b[1]);
            drawGlow(c, mx, my, len * 0.75f, PINK, 0.22f * alpha);
            drawBar(c, b[0], b[1], b[2], b[3], (float) Game.BUMP, PINK, PINK_LIGHT, a);
        }
        for (double[] p : lv.posts) {
            float x = (float) p[0], y = (float) p[1], r = (float) p[2];
            drawGlow(c, x, y, r * 2.6f, PINK, 0.3f * alpha);
            fill.setColor(withAlpha(PINK, a));
            c.drawCircle(x, y, r, fill);
            fill.setColor(withAlpha(0xFF2A0E1E, a));
            c.drawCircle(x, y, r * 0.55f, fill);
            fill.setColor(withAlpha(PINK_LIGHT, a));
            c.drawCircle(x, y, r * 0.25f, fill);
        }

        // moving blockers, with their tracks
        for (double[] m : lv.sliders) {
            stroke.setStrokeWidth(4f);
            stroke.setColor(withAlpha(VIOLET, (int) (60 * alpha)));
            float x1 = (float) m[0], y1 = (float) m[1], x2 = (float) m[2], y2 = (float) m[3];
            float dx = (float) m[4], dy = (float) m[5];
            c.drawLine(x1, y1, x2 + dx, y2 + dy, stroke);
            c.drawLine(x1 + dx, y1 + dy, x1, y1, stroke);
            float f = (float) Game.slideFrac(m, moverT);
            drawBar(c, x1 + dx * f, y1 + dy * f, x2 + dx * f, y2 + dy * f, (float) Game.WALL, VIOLET, 0xFFE0D0FF, a);
        }
        for (double[] s : lv.spinners) {
            float cx = (float) s[0], cy = (float) s[1], hl = (float) s[2];
            stroke.setStrokeWidth(3f);
            stroke.setColor(withAlpha(VIOLET, (int) (50 * alpha)));
            c.drawCircle(cx, cy, hl, stroke);
            // which way it turns
            float dir = Math.signum((float) s[4]);
            rect.set(cx - hl - 14, cy - hl - 14, cx + hl + 14, cy + hl + 14);
            stroke.setStrokeWidth(4f);
            stroke.setColor(withAlpha(VIOLET, (int) (90 * alpha)));
            c.drawArc(rect, -60, dir * 40, false, stroke);
            double ang = Game.spinAngle(s, moverT);
            float ex = (float) Math.cos(ang) * hl, ey = (float) Math.sin(ang) * hl;
            drawBar(c, cx - ex, cy - ey, cx + ex, cy + ey, (float) Game.WALL, VIOLET, 0xFFE0D0FF, a);
            fill.setColor(withAlpha(0xFF2A1F48, a));
            c.drawCircle(cx, cy, 6, fill);
        }
    }

    private Shader pitShader(Level lv, int i) {
        if (pitShaders.length != lv.pits.size() || pitLevel != lv) {
            pitShaders = new Shader[lv.pits.size()];
            pitLevel = lv;
        }
        if (pitShaders[i] == null) {
            double[] p = lv.pits.get(i);
            pitShaders[i] = new RadialGradient((float) p[0], (float) p[1], (float) p[2] + 16,
                    new int[]{0xFF000000, 0xFF000000, 0xFF1A2440, 0x00000000},
                    new float[]{0f, 0.55f, 0.85f, 1f}, Shader.TileMode.CLAMP);
        }
        return pitShaders[i];
    }

    private Level pitLevel;

    private void drawBar(Canvas c, double x1, double y1, double x2, double y2, float half, int col, int light, int a) {
        stroke.setStrokeWidth(2 * half);
        stroke.setColor(withAlpha(col, a));
        c.drawLine((float) x1, (float) y1, (float) x2, (float) y2, stroke);
        stroke.setStrokeWidth(half * 0.6f);
        stroke.setColor(withAlpha(light, (int) (a * 0.8f)));
        c.drawLine((float) x1, (float) y1, (float) x2, (float) y2, stroke);
    }

    private void drawBall(Canvas c, Game g, float alpha) {
        if (g == game && sinkAge < 0.5f) {
            // the ball reappears where the shot was taken from
            float k = Math.min(1f, (sinkAge - 0.2f) / 0.3f);
            if (k <= 0) return;
            alpha *= k;
        }
        // trail
        for (int i = 0; i < trailCount; i++) {
            int idx = (trailHead - i + TRAIL) % TRAIL;
            float f = 1f - (float) i / TRAIL;
            fill.setColor(withAlpha(BALL_GLOW, (int) (90 * f * f * alpha)));
            c.drawCircle(tx[idx], ty[idx], (float) Game.R * (0.35f + 0.6f * f), fill);
        }
        float x = (float) g.x, y = (float) g.y, r = (float) Game.R;
        drawGlow(c, x, y, r * 3.4f, BALL_GLOW, 0.55f * alpha);
        fill.setColor(withAlpha(0xFFFFF8EC, (int) (255 * alpha)));
        c.drawCircle(x, y, r, fill);
        fill.setColor(withAlpha(0xFFFFFFFF, (int) (255 * alpha)));
        c.drawCircle(x - r * 0.3f, y - r * 0.3f, r * 0.35f, fill);
        if (g == game && g.state == Game.State.AIM && !g.rolling && !aiming && resultTime < 0) {
            // a soft ring to show where to start dragging
            float k = (clock % 1.6f) / 1.6f;
            stroke.setStrokeWidth(4f);
            stroke.setColor(withAlpha(Color.WHITE, (int) (110 * (1 - k))));
            c.drawCircle(x, y, r + 10 + 50 * k, stroke);
        }
    }

    private void drawSink(Canvas c) {
        if (sinkAge >= 0.4f) return;
        float k = sinkAge / 0.4f;
        fill.setColor(withAlpha(0xFFFFF8EC, (int) (255 * (1 - k))));
        c.drawCircle(sinkX, sinkY, (float) Game.R * (1 - k * 0.8f), fill);
    }

    private void drawAim(Canvas c) {
        float bx = (float) game.x, by = (float) game.y;
        float p = (float) aimPower;
        int col = powerColor(p);
        float ca = (float) Math.cos(aimAngle), sa = (float) Math.sin(aimAngle);

        // the pull: a tail back toward the finger
        float tail = 50 + p * 190;
        stroke.setStrokeWidth(16f);
        stroke.setColor(withAlpha(col, 60));
        c.drawLine(bx, by, bx - ca * tail, by - sa * tail, stroke);
        stroke.setStrokeWidth(5f);
        stroke.setColor(withAlpha(col, 150));
        c.drawLine(bx, by, bx - ca * tail, by - sa * tail, stroke);

        // power ring
        float rr = (float) Game.R + 26;
        rect.set(bx - rr, by - rr, bx + rr, by + rr);
        stroke.setStrokeWidth(8f);
        stroke.setColor(0x33FFFFFF);
        c.drawCircle(bx, by, rr, stroke);
        stroke.setColor(col);
        c.drawArc(rect, -90, 360 * p, false, stroke);

        // the first stretch of the true path, as fading dots
        float went = 0, next = 0;
        for (int i = 1; i < traceN; i++) {
            float x0 = trace[2 * i - 2], y0 = trace[2 * i - 1], x1 = trace[2 * i], y1 = trace[2 * i + 1];
            float seg = (float) Math.hypot(x1 - x0, y1 - y0);
            while (next <= went + seg && seg > 0) {
                float f = (next - went) / seg;
                float k = next / TRACE_LEN;
                fill.setColor(withAlpha(Color.WHITE, (int) (230 * (1 - k * 0.85f))));
                c.drawCircle(x0 + (x1 - x0) * f, y0 + (y1 - y0) * f, 7f * (1 - k * 0.5f), fill);
                next += 24;
            }
            went += seg;
        }

        // power number
        text.setTypeface(medium);
        text.setTextSize(34);
        text.setColor(withAlpha(col, 220));
        float lx = bx - ca * (tail + 40), ly = by - sa * (tail + 40) + 12;
        lx = Math.max(60, Math.min((float) Game.W - 60, lx));
        ly = Math.max(50, Math.min((float) Game.H - 20, ly));
        c.drawText(Math.round(p * 100) + "%", lx, ly, text);
    }

    private static int powerColor(float p) {
        if (p < 0.5f) return lerpColor(0xFF7BE07B, 0xFFFFD45C, p / 0.5f);
        return lerpColor(0xFFFFD45C, 0xFFFF6B4A, (p - 0.5f) / 0.5f);
    }

    private void drawParticles(Canvas c) {
        for (int i = 0; i < MAX_PARTS; i++) {
            if (plife[i] <= 0) continue;
            float k = plife[i] / pmax[i];
            if (pring[i]) {
                stroke.setStrokeWidth(5f * k);
                stroke.setColor(withAlpha(pcol[i], (int) (200 * k)));
                c.drawCircle(px[i], py[i], psize[i] * (1.2f - k), stroke);
            } else {
                fill.setColor(withAlpha(pcol[i], (int) (255 * Math.min(1f, k * 1.5f))));
                c.drawCircle(px[i], py[i], psize[i] * (0.4f + 0.6f * k), fill);
            }
        }
    }

    private void drawHud(Canvas c) {
        Level lv = game.level;
        float cx = (float) Game.W / 2;
        text.setTypeface(medium);
        text.setTextSize(30);
        text.setColor(DIM);
        c.drawText(getContext().getString(R.string.level_n, levelNo).toUpperCase(java.util.Locale.ROOT), cx, -192, text);
        text.setTypeface(heavy);
        text.setTextSize(52);
        text.setColor(TEXT);
        c.drawText(lv.name, cx, -136, text);

        // shots: one dot per shot allowed, lit while still to use
        int limit = lv.limit, left = game.shotsLeft();
        float gap = 46, x0 = cx - (limit - 1) * gap / 2;
        for (int i = 0; i < limit; i++) {
            float x = x0 + i * gap, y = -84;
            boolean lit = i < left;
            if (lit) {
                fill.setColor(TEXT);
                c.drawCircle(x, y, 13, fill);
            } else {
                stroke.setStrokeWidth(3f);
                stroke.setColor(0x55FFFFFF);
                c.drawCircle(x, y, 12, stroke);
            }
            if (i == left && shotsFlash < 0.4f) {
                stroke.setStrokeWidth(4f);
                stroke.setColor(withAlpha(GOLD, (int) (255 * (1 - shotsFlash / 0.4f))));
                c.drawCircle(x, y, 13 + shotsFlash * 60, stroke);
            }
        }

        // hint for the early levels, until the first shot
        String hint = lv.hint;
        if (hint != null) {
            float a = game.shots == 0 ? 1f : Math.max(0f, 1f - shotsFlash / 0.6f);
            if (a > 0) {
                text.setTypeface(medium);
                text.setTextSize(31);
                text.setColor(withAlpha(0xFFFFE2B0, (int) (230 * a)));
                drawWrapped(c, hint, cx, -30, 900, 36);
            }
        } else {
            text.setTypeface(medium);
            text.setTextSize(28);
            text.setColor(DIM);
            c.drawText(getContext().getString(R.string.targets_left, game.targetCount() - game.hitCount,
                    game.targetCount()), cx, -30, text);
        }

        // bottom band: buttons and what each star needs
        drawButton(c, LEVELS_BTN, getContext().getString(R.string.levels), false);
        drawButton(c, RETRY_BTN, getContext().getString(R.string.retry), false);
        text.setTypeface(medium);
        text.setTextSize(28);
        float y = 1690;
        for (int s = 3; s >= 1; s--) {
            float sx = cx - 150 + (3 - s) * 150;
            int need = s == 3 ? lv.par : s == 2 ? lv.par + 1 : lv.limit;
            for (int k = 0; k < s; k++) drawStar(c, sx - (s - 1) * 13 + k * 26, y, 13, GOLD);
            text.setColor(DIM);
            c.drawText(getContext().getString(R.string.in_n, need), sx, y + 52, text);
        }
    }

    private void drawWrapped(Canvas c, String s, float x, float y, float maxW, float lineH) {
        if (text.measureText(s) <= maxW) {
            c.drawText(s, x, y, text);
            return;
        }
        int mid = s.length() / 2, cut = s.lastIndexOf(' ', mid);
        int cut2 = s.indexOf(' ', mid);
        if (cut < 0 || (cut2 >= 0 && cut2 - mid < mid - cut)) cut = cut2;
        if (cut < 0) {
            c.drawText(s, x, y, text);
            return;
        }
        c.drawText(s.substring(0, cut), x, y - lineH / 2, text);
        c.drawText(s.substring(cut + 1), x, y + lineH / 2, text);
    }

    private void drawButton(Canvas c, float[] r, String label, boolean bright) {
        rect.set(r[0] + 6, r[1] + 6, r[2] - 6, r[3] - 6);
        fill.setColor(bright ? ORANGE : 0xFF18223C);
        c.drawRoundRect(rect, 30, 30, fill);
        if (!bright) {
            stroke.setStrokeWidth(3f);
            stroke.setColor(0x669DB2D8);
            c.drawRoundRect(rect, 30, 30, stroke);
        }
        text.setTypeface(heavy);
        text.setTextSize(38);
        text.setColor(bright ? 0xFF1A1206 : TEXT);
        c.drawText(label, rect.centerX(), rect.centerY() + 13, text);
    }

    private void drawResult(Canvas c) {
        float k = Math.min(1f, resultTime / 0.3f);
        fill.setColor(withAlpha(0xFF04060C, (int) (140 * k)));
        c.drawRect(0, 0, (float) Game.W, (float) Game.H, fill);
        boolean won = game.state == Game.State.CLEARED;
        float lift = (1 - k) * 60;
        c.save();
        c.translate(0, lift);
        rect.set(PANEL[0], PANEL[1], PANEL[2], PANEL[3]);
        fill.setColor(withAlpha(0xFF141E36, (int) (245 * k)));
        c.drawRoundRect(rect, 40, 40, fill);
        stroke.setStrokeWidth(4f);
        stroke.setColor(withAlpha(won ? ORANGE : STEEL_DARK, (int) (255 * k)));
        c.drawRoundRect(rect, 40, 40, stroke);
        float cx = (float) Game.W / 2;
        text.setTypeface(heavy);
        text.setTextSize(64);
        text.setColor(withAlpha(TEXT, (int) (255 * k)));
        c.drawText(getContext().getString(won ? R.string.cleared : R.string.out_of_shots), cx, 580, text);
        if (won) {
            for (int s = 0; s < 3; s++) {
                float appear = Math.max(0f, Math.min(1f, (resultTime - 0.3f - s * 0.22f) / 0.25f));
                boolean got = s < game.stars;
                float size = 62 * (got ? (appear < 1 ? 0.6f + 0.6f * appear : 1f) : 1f);
                float sx = cx + (s - 1) * 160, sy = 730 + (s == 1 ? -24 : 0);
                drawStar(c, sx, sy, 62, 0x33FFFFFF);
                if (got && appear > 0) drawStar(c, sx, sy, size, GOLD);
            }
            text.setTypeface(medium);
            text.setTextSize(38);
            text.setColor(withAlpha(TEXT, (int) (230 * k)));
            c.drawText(getResources().getQuantityString(R.plurals.cleared_in, game.shots, game.shots), cx, 860, text);
            text.setTextSize(30);
            text.setColor(withAlpha(DIM, (int) (255 * k)));
            String tip = game.stars < 3 ? getContext().getString(R.string.three_stars_in, game.level.par)
                    : getContext().getString(R.string.perfect);
            c.drawText(tip, cx, 915, text);
        } else {
            text.setTypeface(medium);
            text.setTextSize(38);
            text.setColor(withAlpha(TEXT, (int) (230 * k)));
            c.drawText(getContext().getString(R.string.hit_of, game.hitCount, game.targetCount()), cx, 720, text);
            text.setTextSize(30);
            text.setColor(withAlpha(DIM, (int) (255 * k)));
            c.drawText(getContext().getString(R.string.same_every_time_1), cx, 800, text);
            c.drawText(getContext().getString(R.string.same_every_time_2), cx, 845, text);
        }
        boolean last = levelNo >= Levels.count();
        drawButton(c, PANEL_LEFT, getContext().getString(R.string.retry), !won);
        drawButton(c, PANEL_RIGHT, getContext().getString(won && !last ? R.string.next : R.string.levels), won);
        c.restore();
    }

    private void drawTitle(Canvas c) {
        float cx = (float) Game.W / 2;
        fill.setShader(titleShade);
        c.drawRect(0, 0, (float) Game.W, (float) Game.H, fill);
        fill.setShader(null);
        text.setTypeface(heavy);
        text.setTextSize(150);
        text.setColor(TEXT);
        c.drawText(getContext().getString(R.string.title_1), cx, 640, text);
        text.setColor(ORANGE);
        c.drawText(getContext().getString(R.string.title_2), cx, 790, text);
        text.setTypeface(medium);
        text.setTextSize(36);
        text.setColor(0xFFD7DEEC);
        c.drawText(getContext().getString(R.string.tagline_1), cx, 880, text);
        c.drawText(getContext().getString(R.string.tagline_2), cx, 926, text);
        int total = totalStars();
        if (total > 0) {
            drawStar(c, cx - 90, 1010, 22, GOLD);
            text.setTextAlign(Paint.Align.LEFT);
            text.setColor(TEXT);
            text.setTextSize(40);
            c.drawText(getContext().getString(R.string.stars_of, total, Levels.count() * 3), cx - 58, 1024, text);
            text.setTextAlign(Paint.Align.CENTER);
        }
        float a = 0.55f + 0.45f * (float) Math.sin(clock * 3);
        text.setTypeface(heavy);
        text.setTextSize(46);
        text.setColor(withAlpha(GOLD, (int) (255 * a)));
        c.drawText(getContext().getString(R.string.tap_to_play), cx, 1460, text);
    }

    private void drawSelect(Canvas c) {
        float tw = (float) Game.W / COLS, th = (float) Game.H / rows();
        int last = host != null ? host.lastLevel() : 1;
        for (int n = 1; n <= Levels.count(); n++) {
            float[] ctr = tileCentre(n);
            boolean open = unlocked(n);
            int st = host != null ? host.stars(n) : 0;
            rect.set(ctr[0] - tw / 2 + 12, ctr[1] - th / 2 + 12, ctr[0] + tw / 2 - 12, ctr[1] + th / 2 - 12);
            fill.setColor(open ? (st > 0 ? 0xFF1A2846 : 0xFF223258) : 0xFF0F1628);
            c.drawRoundRect(rect, 26, 26, fill);
            stroke.setStrokeWidth(n == last && open ? 6f : 3f);
            stroke.setColor(n == last && open ? ORANGE : open ? 0x669DB2D8 : 0x33FFFFFF);
            c.drawRoundRect(rect, 26, 26, stroke);
            if (!open) {
                drawLock(c, ctr[0], ctr[1] - 6);
                continue;
            }
            text.setTypeface(heavy);
            text.setTextSize(64);
            text.setColor(TEXT);
            c.drawText(String.valueOf(n), ctr[0], ctr[1] + 6, text);
            for (int s = 0; s < 3; s++) {
                drawStar(c, ctr[0] + (s - 1) * 44, ctr[1] + 52, 17, s < st ? GOLD : 0x33FFFFFF);
            }
            text.setTypeface(medium);
            text.setTextSize(24);
            text.setColor(DIM);
            c.drawText(Levels.get(n).name, ctr[0], ctr[1] - 50, text);
        }
        float cx = (float) Game.W / 2;
        text.setTypeface(heavy);
        text.setTextSize(56);
        text.setColor(TEXT);
        c.drawText(getContext().getString(R.string.choose_level), cx, -130, text);
        drawStar(c, cx - 90, -62, 20, GOLD);
        text.setTypeface(medium);
        text.setTextSize(36);
        text.setTextAlign(Paint.Align.LEFT);
        text.setColor(DIM);
        c.drawText(getContext().getString(R.string.stars_of, totalStars(), Levels.count() * 3), cx - 60, -50, text);
        text.setTextAlign(Paint.Align.CENTER);
        drawButton(c, BACK_BTN, getContext().getString(R.string.back), false);
    }

    private void drawLock(Canvas c, float x, float y) {
        stroke.setStrokeWidth(7f);
        stroke.setColor(0x55FFFFFF);
        rect.set(x - 20, y - 42, x + 20, y + 2);
        c.drawArc(rect, 180, 180, false, stroke);
        c.drawLine(x - 20, y - 20, x - 20, y - 4, stroke);
        c.drawLine(x + 20, y - 20, x + 20, y - 4, stroke);
        fill.setColor(0x55FFFFFF);
        rect.set(x - 30, y - 6, x + 30, y + 38);
        c.drawRoundRect(rect, 8, 8, fill);
    }

    private void makeStar() {
        star.reset();
        for (int i = 0; i < 10; i++) {
            double a = -Math.PI / 2 + i * Math.PI / 5;
            float r = i % 2 == 0 ? 1f : 0.45f;
            float x = (float) Math.cos(a) * r, y = (float) Math.sin(a) * r;
            if (i == 0) star.moveTo(x, y); else star.lineTo(x, y);
        }
        star.close();
    }

    private void drawStar(Canvas c, float x, float y, float r, int col) {
        c.save();
        c.translate(x, y);
        c.scale(r, r);
        fill.setColor(col);
        c.drawPath(star, fill);
        c.restore();
    }

    private void drawGlow(Canvas c, float x, float y, float r, int col, float a) {
        if (a <= 0) return;
        Bitmap b = glows.get(col);
        if (b == null) {
            b = tint(glowSprite, col);
            glows.put(col, b);
        }
        glow.setAlpha(Math.min(255, Math.round(255 * a)));
        src.set(x - r, y - r, x + r, y + r);
        c.drawBitmap(b, null, src, glow);
    }

    private static Bitmap tint(Bitmap white, int col) {
        Bitmap b = Bitmap.createBitmap(white.getWidth(), white.getHeight(), Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
        p.setColorFilter(new android.graphics.PorterDuffColorFilter(col, android.graphics.PorterDuff.Mode.MULTIPLY));
        new Canvas(b).drawBitmap(white, 0, 0, p);
        return b;
    }

    private static Bitmap makeGlow() {
        int s = 96;
        Bitmap b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new RadialGradient(s / 2f, s / 2f, s / 2f,
                new int[]{0xFFFFFFFF, 0x66FFFFFF, 0x00FFFFFF}, new float[]{0f, 0.35f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(s / 2f, s / 2f, s / 2f, p);
        return b;
    }

    private static int withAlpha(int col, int a) {
        a = Math.max(0, Math.min(255, a));
        return (col & 0x00FFFFFF) | (a * ((col >>> 24) & 0xFF) / 255) << 24;
    }

    private static int lerpColor(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return 0xFF000000 | ((int) (ar + (br - ar) * t) << 16) | ((int) (ag + (bg - ag) * t) << 8) | (int) (ab + (bb - ab) * t);
    }

    // ------------------------------------------------------------ tests

    Phase phase() {
        return phase;
    }

    Game gameForTest() {
        return game;
    }

    int levelNo() {
        return levelNo;
    }

    float resultTime() {
        return resultTime;
    }

    int traceCount() {
        return traceN;
    }
}
