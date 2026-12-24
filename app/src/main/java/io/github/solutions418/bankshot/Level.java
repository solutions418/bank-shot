package io.github.solutions418.bankshot;

import java.util.ArrayList;

/**
 * One hand-made arena. Coordinates are world units: the arena is
 * {@link Game#W} wide and {@link Game#H} tall, x to the right, y down.
 */
final class Level {

    final String name;
    final String hint;
    /** Shots for three stars. */
    final int par;
    /** Most shots allowed. */
    final int limit;

    double ballX = 500, ballY = 1400;

    /** Straight walls: x1, y1, x2, y2. */
    final ArrayList<double[]> walls = new ArrayList<>();
    /** Round walls: x, y, r. */
    final ArrayList<double[]> blocks = new ArrayList<>();
    /** Straight bumpers that kick the ball away faster: x1, y1, x2, y2. */
    final ArrayList<double[]> bumpers = new ArrayList<>();
    /** Round bumpers: x, y, r. */
    final ArrayList<double[]> posts = new ArrayList<>();
    /** Pits that swallow the ball: x, y, r. */
    final ArrayList<double[]> pits = new ArrayList<>();
    /** Targets: x, y. */
    final ArrayList<double[]> targets = new ArrayList<>();
    /** Sliding walls: x1, y1, x2, y2, dx, dy, period (s), phase (0..1). */
    final ArrayList<double[]> sliders = new ArrayList<>();
    /** Turning bars: cx, cy, half length, start angle (degrees), turns per second. */
    final ArrayList<double[]> spinners = new ArrayList<>();

    Level(String name, int par, String hint) {
        this(name, par, par + 2, hint);
    }

    Level(String name, int par, int limit, String hint) {
        this.name = name;
        this.par = par;
        this.limit = limit;
        this.hint = hint;
    }

    Level ball(double x, double y) {
        ballX = x;
        ballY = y;
        return this;
    }

    Level wall(double x1, double y1, double x2, double y2) {
        walls.add(new double[]{x1, y1, x2, y2});
        return this;
    }

    /** A chain of walls through the given points. */
    Level path(double... p) {
        for (int i = 0; i + 3 < p.length; i += 2) wall(p[i], p[i + 1], p[i + 2], p[i + 3]);
        return this;
    }

    Level block(double x, double y, double r) {
        blocks.add(new double[]{x, y, r});
        return this;
    }

    Level bumper(double x1, double y1, double x2, double y2) {
        bumpers.add(new double[]{x1, y1, x2, y2});
        return this;
    }

    Level post(double x, double y, double r) {
        posts.add(new double[]{x, y, r});
        return this;
    }

    Level pit(double x, double y, double r) {
        pits.add(new double[]{x, y, r});
        return this;
    }

    Level target(double x, double y) {
        targets.add(new double[]{x, y});
        return this;
    }

    Level slider(double x1, double y1, double x2, double y2, double dx, double dy, double period, double phase) {
        sliders.add(new double[]{x1, y1, x2, y2, dx, dy, period, phase});
        return this;
    }

    Level spinner(double cx, double cy, double half, double angleDeg, double turnsPerSecond) {
        spinners.add(new double[]{cx, cy, half, angleDeg, turnsPerSecond});
        return this;
    }

    boolean hasMovers() {
        return !sliders.isEmpty() || !spinners.isEmpty();
    }
}
