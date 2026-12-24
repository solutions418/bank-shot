package io.github.solutions418.bankshot;

import java.util.ArrayList;
import java.util.List;

/** The hand-made levels, easiest first. The arena is 1000 x 1600, y down. */
final class Levels {

    private Levels() {}

    private static List<Level> all;

    static synchronized List<Level> all() {
        if (all == null) all = build();
        return all;
    }

    static int count() {
        return all().size();
    }

    /** Level n, counted from 1. */
    static Level get(int n) {
        return all().get(n - 1);
    }

    private static List<Level> build() {
        ArrayList<Level> l = new ArrayList<>();

        // ---------------------------------------------------------- learning

        l.add(new Level("First Shot", 1, 3,
                "Drag back from the ball, then let go to shoot.")
                .target(500, 520));

        l.add(new Level("In a Row", 1, 3,
                "Hit every target to clear the level.")
                .target(500, 1060).target(500, 740).target(500, 420));

        l.add(new Level("Off the Wall", 1, 3,
                "The ball leaves a wall at the same angle it hit it.")
                .wall(200, 820, 800, 820)
                .target(500, 440));

        l.add(new Level("Carry On", 3,
                "The ball stays where it stops. Your next shot starts there.")
                .wall(500, 0, 500, 980)
                .target(250, 380).target(750, 380));

        l.add(new Level("Kick", 1, 3,
                "Pink bumpers kick the ball away faster.")
                .ball(150, 1400)
                .wall(620, 180, 620, 1250)
                .bumper(790, 1500, 990, 1300)
                .target(870, 330));

        l.add(new Level("Posts", 2,
                "Round posts are bumpers too.")
                .post(500, 860, 46).post(320, 690, 38).post(680, 690, 38)
                .target(500, 330).target(130, 960).target(870, 960));

        l.add(new Level("Pit Stop", 2,
                "Dark pits swallow the ball. It goes back to where you shot from.")
                .pit(500, 800, 90)
                .target(500, 1150).target(500, 400));

        l.add(new Level("Soft Touch", 3,
                "A softer shot stops sooner. Watch the power ring.")
                .pit(160, 860, 80).pit(500, 860, 80).pit(840, 860, 80)
                .target(500, 1040).target(250, 520).target(750, 520));

        // ---------------------------------------------------------- banking

        l.add(new Level("Pocket", 2, null)
                .ball(820, 1400)
                .wall(230, 0, 230, 250).wall(0, 250, 110, 250)
                .target(95, 95).target(880, 640));

        l.add(new Level("Zig Zag", 3, null)
                .ball(150, 1420)
                .wall(0, 1120, 700, 1120).wall(300, 760, 1000, 760).wall(0, 400, 700, 400)
                .target(850, 940).target(150, 580).target(850, 200));

        l.add(new Level("Diamond", 2, null)
                .path(500, 520, 720, 800, 500, 1080, 280, 800, 500, 520)
                .target(500, 320).target(110, 800).target(890, 800));

        l.add(new Level("Rebound", 2, null)
                .ball(500, 1250)
                .wall(360, 1400, 640, 1400)
                .wall(250, 700, 750, 700)
                .target(500, 1530).target(500, 300));

        l.add(new Level("Funnel", 3, null)
                .path(80, 480, 450, 900).path(920, 480, 550, 900)
                .block(500, 1130, 60)
                .target(500, 300).target(140, 1250).target(860, 1250));

        l.add(new Level("Side Door", 2, null)
                .ball(300, 1400)
                .path(600, 300, 600, 150, 960, 150, 960, 560, 600, 560, 600, 430)
                .target(780, 355).target(180, 300));

        l.add(new Level("Pit Row", 3, null)
                .pit(140, 820, 78).pit(380, 820, 78).pit(620, 820, 78).pit(860, 820, 78)
                .wall(500, 300, 500, 600)
                .target(260, 360).target(740, 360).target(500, 1120));

        l.add(new Level("Post Grid", 2, null)
                .post(250, 520, 34).post(500, 520, 34).post(750, 520, 34)
                .post(250, 820, 34).post(500, 820, 34).post(750, 820, 34)
                .post(250, 1120, 34).post(500, 1120, 34).post(750, 1120, 34)
                .target(375, 670).target(625, 970).target(500, 250).target(110, 970));

        // ---------------------------------------------------------- moving parts

        l.add(new Level("Gate", 1, 3,
                "Moving blocks start when you shoot, the same way every time.")
                .wall(0, 800, 410, 800).wall(590, 800, 1000, 800)
                .slider(140, 760, 360, 760, 500, 0, 2.4, 0)
                .target(500, 330));

        l.add(new Level("Turnstile", 2, null)
                .spinner(500, 760, 230, 0, 0.35)
                .target(500, 330).target(160, 520).target(840, 520));

        l.add(new Level("Two Gates", 2, null)
                .wall(0, 1000, 420, 1000).wall(580, 1000, 1000, 1000)
                .wall(0, 560, 420, 560).wall(580, 560, 1000, 560)
                .slider(150, 960, 370, 960, 480, 0, 2.0, 0)
                .slider(630, 520, 850, 520, -480, 0, 2.0, 0)
                .target(500, 780).target(500, 280));

        l.add(new Level("Box Room", 3, null)
                .path(250, 640, 250, 450, 750, 450, 750, 950, 250, 950, 250, 760)
                .bumper(0, 220, 220, 0).bumper(780, 1600, 1000, 1380)
                .target(500, 700).target(860, 250).target(140, 1150));

        l.add(new Level("Hallway", 3, null)
                .ball(150, 1450)
                .wall(300, 1600, 300, 600).wall(300, 600, 560, 600)
                .wall(700, 1000, 700, 0)
                .target(150, 300).target(500, 380).target(850, 1250));

        l.add(new Level("Sweeper", 2, null)
                .spinner(500, 820, 260, 90, -0.3)
                .pit(500, 500, 70)
                .target(250, 380).target(750, 380).target(500, 1150));

        l.add(new Level("Islands", 3, null)
                .pit(500, 500, 110).pit(220, 950, 90).pit(780, 950, 90)
                .block(500, 960, 70).block(250, 260, 50).block(750, 260, 50)
                .target(500, 180).target(90, 560).target(910, 560).target(500, 1180));

        l.add(new Level("Mirrors", 2, null)
                .ball(120, 1450)
                .wall(380, 1300, 520, 1440)
                .wall(860, 1240, 1000, 1100)
                .wall(500, 700, 640, 560)
                .wall(0, 620, 120, 500)
                .wall(250, 1000, 750, 1000)
                .target(560, 250).target(150, 300).target(880, 800));

        l.add(new Level("Trapdoor", 3, null)
                .wall(320, 0, 320, 300).wall(680, 0, 680, 300)
                .wall(320, 300, 440, 300).wall(560, 300, 680, 300)
                .slider(100, 370, 300, 370, 600, 0, 2.5, 0)
                .target(500, 140).target(140, 1000).target(860, 1000));

        l.add(new Level("Clockwork", 2, null)
                .spinner(300, 700, 160, 0, 0.5).spinner(700, 700, 160, 90, -0.5)
                .wall(0, 980, 380, 980).wall(620, 980, 1000, 980)
                .target(500, 300).target(130, 400).target(870, 400));

        l.add(new Level("Pinball", 2, null)
                .post(300, 600, 40).post(700, 600, 40).post(500, 420, 40)
                .bumper(80, 1150, 330, 1320).bumper(920, 1150, 670, 1320)
                .wall(0, 1000, 80, 1150).wall(1000, 1000, 920, 1150)
                .pit(500, 1520, 110)
                .ball(500, 1200)
                .target(500, 200).target(150, 300).target(850, 300).target(500, 800));

        l.add(new Level("Rush Hour", 2, null)
                .slider(0, 1150, 260, 1150, 740, 0, 3.2, 0)
                .slider(740, 850, 1000, 850, -740, 0, 2.6, 0)
                .slider(0, 550, 260, 550, 740, 0, 2.0, 0.25)
                .target(300, 1000).target(700, 700).target(300, 400).target(700, 150));

        // ---------------------------------------------------------- the hardest

        l.add(new Level("Ricochet", 5, null)
                .ball(860, 1420)
                .wall(0, 300, 760, 300).wall(760, 300, 760, 180)
                .wall(240, 600, 1000, 600)
                .wall(0, 900, 760, 900)
                .target(120, 150).target(880, 760).target(120, 1200));

        l.add(new Level("Coves", 5, null)
                .path(150, 200, 350, 200, 350, 370, 150, 370)
                .path(850, 680, 650, 680, 650, 850, 850, 850)
                .path(150, 1080, 350, 1080, 350, 1250, 150, 1250)
                .target(270, 285).target(730, 765).target(270, 1165));

        l.add(new Level("Narrows", 6, null)
                .wall(230, 1600, 230, 420).wall(770, 1600, 770, 420)
                .wall(230, 420, 430, 420).wall(570, 420, 770, 420)
                .post(500, 900, 50)
                .target(115, 1250).target(885, 1250).target(500, 170).target(500, 640));

        l.add(new Level("Grand Bank", 4, null)
                .ball(500, 1460)
                .path(140, 1250, 420, 1250).path(580, 1250, 860, 1250)
                .wall(500, 1050, 500, 700)
                .bumper(80, 560, 260, 380).bumper(920, 560, 740, 380)
                .spinner(500, 450, 150, 0, 0.4)
                .pit(250, 900, 70).pit(750, 900, 70)
                .wall(380, 200, 620, 200)
                .target(500, 110).target(250, 700).target(750, 700).target(100, 1000).target(900, 1000));

        return l;
    }
}
