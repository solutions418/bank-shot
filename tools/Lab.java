package io.github.solutions418.bankshot;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;
import javax.imageio.ImageIO;

/** Dev tool: draws each level and finds short solutions with a beam search. */
public class Lab {
    static final double[] POWERS = {0.1, 0.15, 0.2, 0.26, 0.33, 0.41, 0.5, 0.6, 0.7, 0.8, 0.9, 1.0};
    static final double ASTEP = 0.5; static int KEEP = Integer.getInteger("keep", 10), MOVES = Integer.getInteger("moves", 24);
    static ExecutorService pool = Executors.newFixedThreadPool(4);

    static final class St {
        double x, y; long hits; int hc; boolean move; List<double[]> shots = new ArrayList<>(); double rob;
    }

    static Game place(Level lv, St s) {
        Game g = new Game(lv); g.x = s.x; g.y = s.y; g.hits = s.hits; g.hitCount = s.hc; g.shots = 0; return g;
    }

    static Game sim(Level lv, St s, double deg, double p) {
        Game g = place(lv, s); g.shoot(Math.toRadians(deg), p); g.finishShot(); return g;
    }

    /** All shots from a state: results[a][p] = game after. */
    static Game[][] fan(Level lv, St s) throws Exception {
        int na = (int) (360 / ASTEP);
        Game[][] r = new Game[na][POWERS.length];
        List<Future<?>> fs = new ArrayList<>();
        for (int t = 0; t < 4; t++) {
            final int tt = t;
            fs.add(pool.submit(() -> {
                for (int a = tt; a < na; a += 4)
                    for (int p = 0; p < POWERS.length; p++) r[a][p] = sim(lv, s, a * ASTEP, POWERS[p]);
            }));
        }
        for (Future<?> f : fs) f.get();
        return r;
    }

    static int bits(long v) { return Long.bitCount(v); }

    /** Robustness: neighbours (±1 angle step, ±1 power step) reaching the same hits. */
    static int robust(Game[][] r, int a, int p) {
        int na = r.length, n = 0; long h = r[a][p].hits;
        for (int da = -1; da <= 1; da++) for (int dp = -1; dp <= 1; dp++) {
            int aa = (a + da + na) % na, pp = p + dp;
            if (pp < 0 || pp >= POWERS.length) continue;
            if ((r[aa][pp].hits & h) == h) n++;
        }
        return n;
    }

    static String solve(int n, Level lv, StringBuilder code) throws Exception {
        St s0 = new St(); s0.x = lv.ballX; s0.y = lv.ballY;
        int all = lv.targets.size();
        List<St> beam = List.of(s0);
        String firstInfo = "";
        for (int depth = 1; depth <= 6; depth++) {
            List<St> next = new ArrayList<>();
            Map<Integer, St> moves = new HashMap<>();
            St win = null; int winRob = -1;
            for (St s : beam) {
                Game[][] r = fan(lv, s);
                if (depth == 1) {
                    int clear = 0, any = 0, tot = 0;
                    for (Game[] row : r) for (Game g : row) { tot++; if (g.hitCount == all) clear++; if (g.hitCount > 0) any++; }
                    firstInfo = String.format("1-shot clear %.2f%% any-hit %.1f%%", 100.0 * clear / tot, 100.0 * any / tot);
                }
                for (int a = 0; a < r.length; a++) for (int p = 0; p < POWERS.length; p++) {
                    Game g = r[a][p];
                    int rob = robust(r, a, p);
                    if (g.hits == s.hits) {
                        if (rob < 8 || g.sunk) continue;
                        int cell = (int) (g.x / 200) * 100 + (int) (g.y / 200) + 10000 * Long.bitCount(s.hits);
                        St old = moves.get(cell);
                        if (old == null || old.shots.size() > s.shots.size() + 1) {
                            St ns = new St(); ns.x = g.x; ns.y = g.y; ns.hits = g.hits; ns.hc = g.hitCount;
                            ns.shots = new ArrayList<>(s.shots); ns.shots.add(new double[]{a * ASTEP, POWERS[p]});
                            ns.rob = s.rob + rob; ns.move = true;
                            moves.put(cell, ns);
                        }
                        continue;
                    }
                    St ns = new St(); ns.x = g.x; ns.y = g.y; ns.hits = g.hits; ns.hc = g.hitCount;
                    ns.shots = new ArrayList<>(s.shots); ns.shots.add(new double[]{a * ASTEP, POWERS[p]});
                    ns.rob = s.rob + rob;
                    if (g.hitCount == all) { if (rob >= 5 && rob > winRob) { win = ns; winRob = rob; } continue; }
                    if (rob >= 5) next.add(ns);
                }
            }
            if (win != null) {
                code.append("        {");
                for (double[] sh : win.shots) code.append(String.format(Locale.US, "%.1f, %.2f, ", sh[0], sh[1]));
                code.setLength(code.length() - 2);
                code.append("}, // ").append(n).append(" ").append(lv.name).append("\n");
                draw(n, lv, win.shots);
                return String.format("L%2d %-12s par %d: robust %d shots (rob %d) | %s", n, lv.name, lv.par, depth, winRob, firstInfo);
            }
            // keep the best diverse states
            next.sort((a, b) -> a.hc != b.hc ? b.hc - a.hc : Double.compare(b.rob, a.rob));
            List<St> keep = new ArrayList<>();
            Map<Long, Integer> perMask = new HashMap<>();
            for (St s : next) {
                int c = perMask.getOrDefault(s.hits, 0);
                if (c >= 4) continue;
                boolean near = false;
                for (St k : keep) if (k.hits == s.hits && Math.hypot(k.x - s.x, k.y - s.y) < 80) { near = true; break; }
                if (near) continue;
                perMask.put(s.hits, c + 1); keep.add(s);
                if (keep.size() >= KEEP) break;
            }
            System.out.println("  depth " + depth + " next " + next.size() + " keep " + keep.size() + (keep.isEmpty() ? "" : " best hc " + keep.get(0).hc));
            // positioning shots that hit nothing new, one per area, from the best states only
            List<St> mv = new ArrayList<>(moves.values());
            mv.sort((a, b) -> a.hc != b.hc ? b.hc - a.hc : Double.compare(b.rob, a.rob));
            int maxHc = keep.isEmpty() ? s0.hc : keep.get(0).hc;
            int added = 0;
            for (St m : mv) { if (m.hc >= maxHc - 1 && added < MOVES) { keep.add(m); added++; } }
            if (keep.isEmpty()) break;
            beam = keep;
        }
        draw(n, lv, List.of());
        code.append("        {}, // ").append(n).append(" UNSOLVED\n");
        return String.format("L%2d %-12s par %d: NOT SOLVED | %s", n, lv.name, lv.par, firstInfo);
    }

    static void draw(int n, Level lv, List<double[]> shots) throws Exception {
        int S = 2; // px per 4 units => 500x800 image
        BufferedImage im = new BufferedImage(500, 800, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = im.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.scale(0.5, 0.5);
        g.setColor(new Color(16, 22, 40)); g.fillRect(0, 0, 1000, 1600);
        g.setStroke(new BasicStroke((float) (2 * Game.WALL), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(150, 170, 200));
        for (double[] w : lv.walls) g.draw(new Line2D.Double(w[0], w[1], w[2], w[3]));
        for (double[] b : lv.blocks) g.fill(new Ellipse2D.Double(b[0] - b[2], b[1] - b[2], 2 * b[2], 2 * b[2]));
        g.setColor(new Color(255, 80, 160));
        g.setStroke(new BasicStroke((float) (2 * Game.BUMP), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (double[] b : lv.bumpers) g.draw(new Line2D.Double(b[0], b[1], b[2], b[3]));
        for (double[] b : lv.posts) g.fill(new Ellipse2D.Double(b[0] - b[2], b[1] - b[2], 2 * b[2], 2 * b[2]));
        g.setColor(Color.BLACK);
        for (double[] b : lv.pits) g.fill(new Ellipse2D.Double(b[0] - b[2], b[1] - b[2], 2 * b[2], 2 * b[2]));
        g.setColor(new Color(170, 120, 255));
        g.setStroke(new BasicStroke((float) (2 * Game.WALL), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (double[] m : lv.sliders) { g.draw(new Line2D.Double(m[0], m[1], m[2], m[3])); }
        g.setStroke(new BasicStroke(3));
        for (double[] m : lv.sliders) { g.draw(new Rectangle2D.Double(Math.min(m[0], m[0] + m[4]), m[1] - 3, Math.abs(m[4]) + m[2] - m[0], 6)); }
        for (double[] s : lv.spinners) {
            double a = Math.toRadians(s[3]);
            g.setStroke(new BasicStroke((float) (2 * Game.WALL), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(new Line2D.Double(s[0] - Math.cos(a) * s[2], s[1] - Math.sin(a) * s[2], s[0] + Math.cos(a) * s[2], s[1] + Math.sin(a) * s[2]));
            g.setStroke(new BasicStroke(2)); g.draw(new Ellipse2D.Double(s[0] - s[2], s[1] - s[2], 2 * s[2], 2 * s[2]));
        }
        g.setColor(new Color(80, 230, 200));
        for (double[] t : lv.targets) g.fill(new Ellipse2D.Double(t[0] - Game.TARGET_R, t[1] - Game.TARGET_R, 2 * Game.TARGET_R, 2 * Game.TARGET_R));
        // solution paths
        Color[] cs = {Color.YELLOW, Color.ORANGE, Color.CYAN, Color.GREEN, Color.MAGENTA, Color.WHITE};
        St s = new St(); s.x = lv.ballX; s.y = lv.ballY;
        g.setStroke(new BasicStroke(3));
        for (int i = 0; i < shots.size(); i++) {
            Game gm = place(lv, s);
            gm.shoot(Math.toRadians(shots.get(i)[0]), shots.get(i)[1]);
            Path2D.Double path = new Path2D.Double(); path.moveTo(gm.x, gm.y);
            while (gm.rolling) { gm.step(); if (!gm.sunk) path.lineTo(gm.x, gm.y); }
            g.setColor(cs[i % cs.length]); g.draw(path);
            s.x = gm.x; s.y = gm.y; s.hits = gm.hits; s.hc = gm.hitCount;
        }
        g.setColor(Color.WHITE);
        g.fill(new Ellipse2D.Double(lv.ballX - Game.R, lv.ballY - Game.R, 2 * Game.R, 2 * Game.R));
        g.setFont(new Font("SansSerif", Font.BOLD, 48));
        g.drawString(n + " " + lv.name, 30, 60);
        g.dispose();
        new File("out").mkdirs();
        ImageIO.write(im, "png", new File(String.format("out/%02d.png", n)));
    }

    public static void main(String[] args) throws Exception {
        List<Level> ls = Levels.all();
        StringBuilder code = new StringBuilder();
        int from = args.length > 0 ? Integer.parseInt(args[0]) : 1, to = args.length > 1 ? Integer.parseInt(args[1]) : ls.size();
        for (int i = from; i <= to; i++) {
            long t0 = System.currentTimeMillis();
            System.out.println(solve(i, ls.get(i - 1), code) + "  " + (System.currentTimeMillis() - t0) / 1000 + "s");
        }
        System.out.println(code);
        java.nio.file.Files.writeString(java.nio.file.Path.of("solutions.txt"), code.toString());
        pool.shutdown();
    }
}
