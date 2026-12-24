package io.github.solutions418.bankshot;

/**
 * The rules and the physics, with no Android in it.
 *
 * <p>Everything runs in fixed steps of {@link #STEP} seconds, so a shot plays out
 * exactly the same however fast the screen draws: the same aim and power always
 * give the same result. There is no randomness anywhere. Moving blockers are a
 * pure function of the time since the shot was taken, so they also start from the
 * same place on every shot.
 */
final class Game {

    static final double W = 1000, H = 1600;
    static final double R = 22;
    static final double WALL = 9, BUMP = 11, TARGET_R = 30;
    static final double STEP = 1 / 400.0;
    static final double MAX_SPEED = 2400, MIN_POWER = 0.04;
    /** Rolling slow-down: a steady part and a part that grows with speed. */
    static final double DECEL = 300, DRAG = 0.6;
    /** A wall takes away this share of the speed going straight into it (angles are kept). */
    static final double WALL_LOSS = 0.25;
    static final double KICK = 450, SPEED_CAP = 3000;
    static final double STOP_SPEED = 5, LONG_SHOT = 10;

    enum State { AIM, ROLLING, CLEARED, FAILED }

    /** Hit kinds for the listener. */
    static final int WALL_HIT = 0, BUMPER_HIT = 1, MOVER_HIT = 2;

    interface Listener {
        void onBounce(int kind, double x, double y, double strength);

        void onTarget(int index, int hitSoFar);

        void onSunk(int pit, double x, double y);

        void onCleared(int stars);

        void onFailed();

        void onShotOver();
    }

    final Level level;
    private Listener listener;

    double x, y, vx, vy;
    /** Where the current shot was taken from (a sunk ball goes back here). */
    double shotX, shotY;
    /** Seconds since the current shot was taken; 0 while aiming. */
    double t;
    int shots;
    long hits;
    int hitCount;
    boolean rolling;
    /** The last shot ended in a pit. */
    boolean sunk;
    State state = State.AIM;
    int stars;
    private double carry;

    Game(Level lv) {
        level = lv;
        x = lv.ballX;
        y = lv.ballY;
    }

    /** A copy with no listener, for aiming lines and the solver. */
    Game copy() {
        Game g = new Game(level);
        g.x = x; g.y = y; g.vx = vx; g.vy = vy;
        g.shotX = shotX; g.shotY = shotY;
        g.t = t; g.shots = shots; g.hits = hits; g.hitCount = hitCount;
        g.rolling = rolling; g.sunk = sunk; g.state = state; g.stars = stars;
        return g;
    }

    void setListener(Listener l) {
        listener = l;
    }

    int targetCount() {
        return level.targets.size();
    }

    boolean isHit(int i) {
        return (hits & (1L << i)) != 0;
    }

    int shotsLeft() {
        return level.limit - shots;
    }

    static int starsFor(Level lv, int shots) {
        return shots <= lv.par ? 3 : shots <= lv.par + 1 ? 2 : 1;
    }

    /** Ball speed for a power from 0 to 1. */
    static double speedFor(double power) {
        return MAX_SPEED * Math.max(MIN_POWER, Math.min(1, power));
    }

    /** Take a shot: angle in radians (0 = right, pi/2 = down), power 0..1. */
    boolean shoot(double angle, double power) {
        if (state != State.AIM || rolling || shots >= level.limit) return false;
        double s = speedFor(power);
        vx = StrictMath.cos(angle) * s;
        vy = StrictMath.sin(angle) * s;
        shotX = x;
        shotY = y;
        t = 0;
        shots++;
        sunk = false;
        rolling = true;
        state = State.ROLLING;
        return true;
    }

    /** Advance by real time; the physics itself always moves in whole fixed steps. */
    void update(double dt) {
        if (!rolling) {
            carry = 0;
            return;
        }
        carry += dt;
        while (carry >= STEP && rolling) {
            carry -= STEP;
            step();
        }
    }

    /** Run the current shot to its end at once (tests and the solver). */
    void finishShot() {
        while (rolling) step();
    }

    void step() {
        if (!rolling) return;
        double s = Math.hypot(vx, vy);
        double drag = t > LONG_SHOT ? DRAG * 6 : DRAG;
        double ns = s - (DECEL + drag * s) * STEP;
        if (ns < STOP_SPEED) {
            endShot();
            return;
        }
        vx *= ns / s;
        vy *= ns / s;
        x += vx * STEP;
        y += vy * STEP;
        t += STEP;
        collide();
        touch();
    }

    // ------------------------------------------------------------ movers

    /** Slider i's offset along its track at time t: 0 at the start, 1 at the far end. */
    static double slideFrac(double[] m, double time) {
        return 0.5 - 0.5 * StrictMath.cos(2 * Math.PI * (time / m[6] + m[7]));
    }

    /** d(slideFrac)/dt. */
    static double slideRate(double[] m, double time) {
        return 0.5 * StrictMath.sin(2 * Math.PI * (time / m[6] + m[7])) * 2 * Math.PI / m[6];
    }

    /** Spinner angle in radians at time t. */
    static double spinAngle(double[] s, double time) {
        return Math.toRadians(s[3]) + 2 * Math.PI * s[4] * time;
    }

    // ------------------------------------------------------------ collisions

    private void collide() {
        // the arena edge
        if (x < R) { x = R; bounce(1, 0, 0, 0, WALL_HIT); }
        if (x > W - R) { x = W - R; bounce(-1, 0, 0, 0, WALL_HIT); }
        if (y < R) { y = R; bounce(0, 1, 0, 0, WALL_HIT); }
        if (y > H - R) { y = H - R; bounce(0, -1, 0, 0, WALL_HIT); }

        Level lv = level;
        for (double[] w : lv.walls) segment(w[0], w[1], w[2], w[3], WALL, 0, 0, 0, 0, 0, WALL_HIT);
        for (double[] b : lv.blocks) circle(b[0], b[1], b[2], WALL_HIT);
        for (double[] b : lv.bumpers) segment(b[0], b[1], b[2], b[3], BUMP, 0, 0, 0, 0, 0, BUMPER_HIT);
        for (double[] p : lv.posts) circle(p[0], p[1], p[2], BUMPER_HIT);
        for (double[] m : lv.sliders) {
            double f = slideFrac(m, t), r = slideRate(m, t);
            double ox = m[4] * f, oy = m[5] * f;
            segment(m[0] + ox, m[1] + oy, m[2] + ox, m[3] + oy, WALL, m[4] * r, m[5] * r, 0, 0, 0, MOVER_HIT);
        }
        for (double[] sp : lv.spinners) {
            double a = spinAngle(sp, t);
            double cx = sp[0], cy = sp[1], hl = sp[2];
            double dx = StrictMath.cos(a) * hl, dy = StrictMath.sin(a) * hl;
            segment(cx - dx, cy - dy, cx + dx, cy + dy, WALL, 0, 0, 2 * Math.PI * sp[4], cx, cy, MOVER_HIT);
        }
    }

    /**
     * Push the ball off a thick segment if it overlaps. (mvx, mvy) is the segment's
     * own velocity; omega/cx/cy describe a turning segment.
     */
    private void segment(double ax, double ay, double bx, double by, double half,
                         double mvx, double mvy, double omega, double cx, double cy, int kind) {
        double ex = bx - ax, ey = by - ay;
        double len2 = ex * ex + ey * ey;
        double u = len2 == 0 ? 0 : ((x - ax) * ex + (y - ay) * ey) / len2;
        if (u < 0) u = 0; else if (u > 1) u = 1;
        double px = ax + u * ex, py = ay + u * ey;
        double dx = x - px, dy = y - py;
        double rr = R + half;
        double d2 = dx * dx + dy * dy;
        if (d2 >= rr * rr) return;
        if (omega != 0) {
            mvx = -omega * (py - cy);
            mvy = omega * (px - cx);
        }
        double d = Math.sqrt(d2), nx, ny;
        if (d < 1e-9) {
            double l = Math.sqrt(len2);
            nx = -ey / l;
            ny = ex / l;
            if ((vx - mvx) * nx + (vy - mvy) * ny > 0) { nx = -nx; ny = -ny; }
        } else {
            nx = dx / d;
            ny = dy / d;
        }
        x = px + nx * rr;
        y = py + ny * rr;
        bounce(nx, ny, mvx, mvy, kind);
    }

    private void circle(double cx, double cy, double r, int kind) {
        double dx = x - cx, dy = y - cy;
        double rr = R + r;
        double d2 = dx * dx + dy * dy;
        if (d2 >= rr * rr) return;
        double d = Math.sqrt(d2);
        double nx = d < 1e-9 ? 0 : dx / d, ny = d < 1e-9 ? -1 : dy / d;
        x = cx + nx * rr;
        y = cy + ny * rr;
        bounce(nx, ny, 0, 0, kind);
    }

    /**
     * Mirror the velocity (relative to whatever was hit) in the surface. Walls take
     * a little speed away, bumpers add some; both keep the angle exactly.
     */
    private void bounce(double nx, double ny, double mvx, double mvy, int kind) {
        double rvx = vx - mvx, rvy = vy - mvy;
        double vn = rvx * nx + rvy * ny;
        if (vn >= 0) return;
        rvx -= 2 * vn * nx;
        rvy -= 2 * vn * ny;
        double s = Math.hypot(rvx, rvy);
        double ns = kind == BUMPER_HIT
                ? Math.min(SPEED_CAP, s + KICK * Math.min(1, -vn / 250))
                : s + WALL_LOSS * vn; // vn < 0
        if (s > 0) {
            rvx *= ns / s;
            rvy *= ns / s;
        }
        vx = rvx + mvx;
        vy = rvy + mvy;
        if (listener != null) listener.onBounce(kind, x - nx * R, y - ny * R, -vn);
    }

    // ------------------------------------------------------------ targets and pits

    private void touch() {
        Level lv = level;
        double reach = R + TARGET_R;
        for (int i = 0; i < lv.targets.size(); i++) {
            if (isHit(i)) continue;
            double[] p = lv.targets.get(i);
            double dx = x - p[0], dy = y - p[1];
            if (dx * dx + dy * dy < reach * reach) {
                hits |= 1L << i;
                hitCount++;
                if (listener != null) listener.onTarget(i, hitCount);
                if (hitCount == lv.targets.size() && state == State.ROLLING) {
                    state = State.CLEARED;
                    stars = starsFor(lv, shots);
                    if (listener != null) listener.onCleared(stars);
                }
            }
        }
        for (int i = 0; i < lv.pits.size(); i++) {
            double[] p = lv.pits.get(i);
            double dx = x - p[0], dy = y - p[1];
            if (dx * dx + dy * dy < p[2] * p[2]) {
                double sx = x, sy = y;
                sunk = true;
                x = shotX;
                y = shotY;
                if (listener != null) listener.onSunk(i, sx, sy);
                endShot();
                return;
            }
        }
    }

    private void endShot() {
        rolling = false;
        vx = vy = 0;
        t = 0;
        carry = 0;
        if (state == State.ROLLING) {
            if (shots >= level.limit) {
                state = State.FAILED;
                if (listener != null) listener.onFailed();
            } else {
                state = State.AIM;
            }
        }
        if (listener != null) listener.onShotOver();
    }

    /**
     * Where a shot would go, for the aiming line: up to {@code length} world units of
     * the true path, as x, y pairs. Returns the number of points written.
     */
    int trace(double angle, double power, double length, float[] out) {
        Game g = copy();
        g.state = State.AIM;
        g.rolling = false;
        g.shots = 0;
        g.shoot(angle, power);
        int n = 0;
        out[n++] = (float) g.x;
        out[n++] = (float) g.y;
        double went = 0, lx = g.x, ly = g.y;
        double gap = 0;
        while (g.rolling && went < length && n + 2 <= out.length) {
            g.step();
            if (g.sunk) break;
            double d = Math.hypot(g.x - lx, g.y - ly);
            went += d;
            gap += d;
            lx = g.x;
            ly = g.y;
            if (gap >= 6 || !g.rolling) {
                out[n++] = (float) g.x;
                out[n++] = (float) g.y;
                gap = 0;
            }
        }
        return n / 2;
    }
}
