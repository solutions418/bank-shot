package io.github.solutions418.bankshot;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.junit.Test;

/** The rules and physics, without Android. */
public class GameTest {

    /**
     * A known way through each level, as (angle in degrees, power) pairs, found by
     * a search over every angle and power. Each one clears its level within par.
     */
    static final double[][] SOLUTIONS = {
        {88.5, 0.90}, // 1 First Shot
        {88.5, 0.90}, // 2 In a Row
        {224.0, 0.80}, // 3 Off the Wall
        {233.5, 0.80, 64.5, 0.80, 311.5, 0.80}, // 4 Carry On
        {0.0, 0.70}, // 5 Kick
        {227.0, 0.90, 71.0, 0.70}, // 6 Posts
        {30.5, 0.80, 219.0, 0.80}, // 7 Pit Stop
        {35.0, 0.90, 292.0, 0.90, 241.5, 0.90}, // 8 Soft Touch
        {240.0, 0.90, 17.5, 0.70}, // 9 Pocket
        {38.0, 0.90, 117.0, 0.70, 33.5, 0.90}, // 10 Zig Zag
        {227.0, 0.90, 68.5, 0.60}, // 11 Diamond
        {14.0, 0.80, 254.5, 0.90}, // 12 Rebound
        {37.5, 0.90, 235.0, 0.90, 118.5, 0.90}, // 13 Funnel
        {246.5, 0.70, 163.0, 0.80}, // 14 Side Door
        {32.0, 0.90, 292.0, 0.80, 237.0, 0.70}, // 15 Pit Row
        {283.5, 0.70, 238.0, 0.90}, // 16 Post Grid
        {271.5, 0.90}, // 17 Gate
        {73.0, 0.90, 12.0, 0.90}, // 18 Turnstile
        {269.5, 0.90, 253.0, 0.41}, // 19 Two Gates
        {1.5, 0.70, 182.0, 0.90, 236.0, 0.80}, // 20 Box Room
        {92.5, 0.90, 3.5, 0.90, 39.0, 0.90}, // 21 Hallway
        {303.0, 0.80, 131.0, 0.90}, // 22 Sweeper
        {64.0, 0.90, 319.5, 0.90, 49.0, 0.50}, // 23 Islands
        {272.5, 0.70, 314.5, 0.90}, // 24 Mirrors
        {49.5, 0.80, 107.5, 0.90, 318.0, 0.80}, // 25 Trapdoor
        {268.0, 0.80, 1.5, 0.90}, // 26 Clockwork
        {266.0, 0.80, 175.5, 0.90}, // 27 Pinball
        {246.5, 0.90, 312.0, 0.80}, // 28 Rush Hour
        {33.0, 0.90, 65.0, 0.26, 50.5, 0.90, 148.0, 0.90, 336.0, 0.90}, // 29 Ricochet
        {197.0, 0.70, 56.0, 0.80, 88.5, 0.80, 11.0, 0.60, 316.5, 0.90}, // 30 Coves
        {242.0, 0.90, 3.0, 0.90, 72.0, 0.70, 89.0, 0.90, 41.5, 0.70, 54.0, 0.90}, // 31 Narrows
        {296.5, 1.00, 212.0, 0.80, 51.0, 0.80, 218.5, 0.80}, // 32 Grand Bank
    };

    private static Game play(Level lv, double[] shots) {
        Game g = new Game(lv);
        for (int i = 0; i < shots.length; i += 2) {
            assertTrue(g.shoot(Math.toRadians(shots[i]), shots[i + 1]));
            g.finishShot();
        }
        return g;
    }

    @Test
    public void thereAreEnoughLevels() {
        assertTrue(Levels.count() >= 30);
        assertEquals(Levels.count(), SOLUTIONS.length);
    }

    @Test
    public void everyLevelCanBeClearedWithinPar() {
        for (int n = 1; n <= Levels.count(); n++) {
            Level lv = Levels.get(n);
            Game g = play(lv, SOLUTIONS[n - 1]);
            assertEquals("level " + n + " " + lv.name, Game.State.CLEARED, g.state);
            assertEquals("level " + n + " three stars", 3, g.stars);
            assertTrue("level " + n + " par within limit", lv.par < lv.limit);
        }
    }

    @Test
    public void theSameShotAlwaysPlaysTheSame() {
        Level lv = Levels.get(Levels.count());
        for (double deg = 0; deg < 360; deg += 7.3) {
            Game a = new Game(lv), b = new Game(lv);
            a.shoot(Math.toRadians(deg), 0.83);
            b.shoot(Math.toRadians(deg), 0.83);
            a.finishShot();
            // the other copy runs on uneven "frames", as a real screen would
            double[] frames = {0.016, 0.0071, 0.033, 0.0167, 0.05, 0.0004};
            for (int i = 0; b.rolling; i++) b.update(frames[i % frames.length]);
            assertEquals(a.x, b.x, 0);
            assertEquals(a.y, b.y, 0);
            assertEquals(a.hits, b.hits);
        }
    }

    @Test
    public void movingBlockersRestartWithEveryShot() {
        // level with sliders: the same aim from the same place gives the same result on any shot
        int n = firstWithMovers();
        Level lv = Levels.get(n);
        Game a = new Game(lv);
        a.shoot(Math.toRadians(-80), 0.7);
        a.finishShot();
        Game b = new Game(lv);
        b.shoot(Math.toRadians(100), 0.05); // a tiny first shot that goes nowhere much
        b.finishShot();
        b.x = lv.ballX;
        b.y = lv.ballY;
        b.hits = 0;
        b.hitCount = 0;
        b.shoot(Math.toRadians(-80), 0.7);
        b.finishShot();
        assertEquals(a.x, b.x, 0);
        assertEquals(a.y, b.y, 0);
    }

    private static int firstWithMovers() {
        for (int n = 1; n <= Levels.count(); n++) if (Levels.get(n).hasMovers()) return n;
        throw new AssertionError("no level with moving blockers");
    }

    @Test
    public void wallsKeepTheAngle() {
        // shoot at the left edge at 30 degrees; it must leave at 30 degrees
        Level lv = new Level("t", 1, null).ball(500, 800);
        Game g = new Game(lv);
        double a = Math.toRadians(180 + 30);
        g.shoot(a, 0.6);
        double before = Math.atan2(g.vy, g.vx);
        while (g.vx < 0 && g.rolling) g.step();
        double after = Math.atan2(g.vy, g.vx);
        assertEquals(Math.PI - before, after > 0 ? after : after + 2 * Math.PI, 1e-9);
    }

    @Test
    public void bumpersKickWallsSlow() {
        Level lv = new Level("t", 1, null).ball(500, 800).bumper(200, 600, 200, 1000).wall(800, 600, 800, 1000);
        Game g = new Game(lv);
        g.shoot(Math.PI, 0.5);
        double s0 = Math.hypot(g.vx, g.vy);
        while (g.vx < 0) g.step();
        assertTrue("bumper adds speed", Math.hypot(g.vx, g.vy) > s0);
        double s1 = Math.hypot(g.vx, g.vy);
        while (g.vx > 0 && g.rolling) g.step();
        assertTrue("wall takes some away", Math.hypot(g.vx, g.vy) < s1 * 0.8);
    }

    @Test
    public void aPitSendsTheBallBack() {
        Level lv = new Level("t", 1, null).ball(500, 1400).pit(500, 800, 80).target(500, 200);
        Game g = new Game(lv);
        g.shoot(-Math.PI / 2, 0.8);
        g.finishShot();
        assertTrue(g.sunk);
        assertEquals(500, g.x, 0);
        assertEquals(1400, g.y, 0);
        assertEquals(1, g.shots);
        assertEquals(Game.State.AIM, g.state);
    }

    @Test
    public void runningOutOfShotsFails() {
        Level lv = Levels.get(1);
        Game g = new Game(lv);
        for (int i = 0; i < lv.limit; i++) {
            assertTrue(g.shoot(0, 0.1));
            g.finishShot();
        }
        assertEquals(Game.State.FAILED, g.state);
        assertTrue(!g.shoot(0, 0.5));
    }

    @Test
    public void starsForShots() {
        Level lv = new Level("t", 2, null);
        assertEquals(3, Game.starsFor(lv, 1));
        assertEquals(3, Game.starsFor(lv, 2));
        assertEquals(2, Game.starsFor(lv, 3));
        assertEquals(1, Game.starsFor(lv, 4));
    }

    /**
     * Skill, not luck: from the start, very few of all possible shots clear a level
     * that needs more than one, and aimless full-power shots seldom hit everything.
     */
    @Test
    public void wildShotsRarelyWin() {
        for (int n = 1; n <= Levels.count(); n++) {
            Level lv = Levels.get(n);
            if (lv.par < 2) continue;
            int wins = 0, tries = 0;
            for (double deg = 0; deg < 360; deg += 1) {
                for (double p = 0.3; p <= 1.0; p += 0.35) {
                    Game g = new Game(lv);
                    g.shoot(Math.toRadians(deg), p);
                    g.finishShot();
                    tries++;
                    if (g.state == Game.State.CLEARED) wins++;
                }
            }
            assertTrue("level " + n + " one-shot wins " + wins, wins * 200 <= tries);
        }
    }

    @Test
    public void levelsAreSound() {
        for (int n = 1; n <= Levels.count(); n++) {
            Level lv = Levels.get(n);
            Game g = new Game(lv);
            assertTrue(lv.name, !lv.targets.isEmpty() && lv.targets.size() < 64);
            // the ball doesn't start touching anything
            double bx = g.x, by = g.y;
            g.shoot(0, Game.MIN_POWER);
            g.step();
            assertEquals(lv.name, by, g.y, 0.5);
            // targets sit in the open, clear of walls and pits
            for (double[] t : lv.targets) {
                for (double[] w : lv.walls) assertTrue(lv.name, segDist(t, w) > Game.TARGET_R + Game.WALL - 1);
                for (double[] p : lv.pits) assertTrue(lv.name, Math.hypot(t[0] - p[0], t[1] - p[1]) > p[2] + Game.TARGET_R);
                assertTrue(lv.name, t[0] > Game.TARGET_R && t[0] < Game.W - Game.TARGET_R);
                assertTrue(lv.name, t[1] > Game.TARGET_R && t[1] < Game.H - Game.TARGET_R);
            }
            assertTrue(Math.abs(bx - lv.ballX) < 1e-9);
        }
    }

    private static double segDist(double[] p, double[] w) {
        double ex = w[2] - w[0], ey = w[3] - w[1];
        double u = ((p[0] - w[0]) * ex + (p[1] - w[1]) * ey) / (ex * ex + ey * ey);
        u = Math.max(0, Math.min(1, u));
        return Math.hypot(p[0] - (w[0] + u * ex), p[1] - (w[1] + u * ey));
    }

    @Test
    public void aimingLineIsTheTruePath() {
        Level lv = Levels.get(3);
        Game g = new Game(lv);
        float[] out = new float[800];
        int n = g.trace(Math.toRadians(-120), 0.9, GameView.TRACE_LEN, out);
        assertTrue(n > 5);
        Game real = new Game(lv);
        real.shoot(Math.toRadians(-120), 0.9);
        double went = 0, lx = real.x, ly = real.y;
        while (went < GameView.TRACE_LEN - 10) {
            real.step();
            went += Math.hypot(real.x - lx, real.y - ly);
            lx = real.x;
            ly = real.y;
        }
        // the last traced point is on the real path, and the trace stops short
        double last = Math.hypot(out[2 * n - 2] - real.x, out[2 * n - 1] - real.y);
        assertTrue("trace end " + last, last < 20);
        List<double[]> unused = lv.targets;
        assertTrue(unused.size() > 0);
    }
}
