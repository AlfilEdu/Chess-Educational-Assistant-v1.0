package dev.alfil;

import java.io.*;
import java.util.*;

public class GamesTest {
    static void check(boolean cond, String why) {
        if (!cond) throw new AssertionError(why);
    }

    public static void main(String[] args) throws Exception {
        String pgn =
                "[Event \"Prueba\"]\n"
                    + "[White \"Uno\"]\n"
                    + "[Black \"Dos\"]\n\n"
                    + "1.e4 e5 2. Nf3 $1 (2.Bc4 {nota} Nf6 (2... Nc6)) Nc6 3. Bb5 a6 4.Ba4 Nf6 5."
                    + " O-O *";
        Game g = Game.parse(pgn);
        check(Game.split(pgn + "\n\n" + pgn).size() == 2, "split");
        String p = g.export();
        Game h = Game.parse(p);
        check(h.export().equals(p) && h.nodes == g.nodes && h.now.ply == 9, p);
        h.go(h.root.next().next().children.get(1));
        String cursor = h.cursor();
        g.restore(cursor);
        check(g.now.note.equals("nota") && g.now.pos.fen().equals(h.now.pos.fen()), cursor);
        check(Game.parse("1. e4 d5 2. exd5 Qxd5 3. Nc3 Qd8").nodes == 6, "captures");
        check(Game.parse("1. f3 e5 2. g4 Qh4# 0-1").export().endsWith("0-1"), "mate");
        int count = 0;
        for (String set : new String[] {"aperturas", "retos"})
            try (BufferedReader r =
                    new BufferedReader(new FileReader("app/src/main/assets/" + set + ".tsv"))) {
                String line;
                int n = 0;
                while ((line = r.readLine()) != null) {
                    String[] t = line.split("\t");
                    boolean opening = set.equals("aperturas");
                    Position pos = opening ? Position.start() : Position.parse(t[2]);
                    Game game = new Game(pos);
                    for (String m : t[3].split(" ")) {
                        int v = Position.code(m);
                        try {
                            game.play(v);
                        } catch (Exception e) {
                            throw new AssertionError(m + " " + line, e);
                        }
                        count++;
                    }
                    if (opening)
                        check(t[0].equals(game.now.pos.key()), line + " --- " + game.now.pos.key());
                    else if (Integer.parseInt(t[0]) < 3)
                        check("Jaque mate".equals(game.now.outcome(game.now.pos.legal())), line);
                    if (n % 10 == 0)
                        check(
                                Game.parse(game.export()).now.pos.fen().equals(game.now.pos.fen()),
                                line);
                    n++;
                }
                System.out.println(set + ": " + n + " OK");
            }
        System.out.println("Moves in datasets: " + count);
        for (String file : args) {
            List<String> blocks =
                    Game.split(java.nio.file.Files.readString(new File(file).toPath()));
            int ok = 0;
            for (String block : blocks) {
                if (block.contains("[Variant \"") && !block.contains("[Variant \"Standard\"]"))
                    continue;
                Game one = Game.parse(block);
                check(
                        Game.parse(one.export()).now.pos.fen().equals(one.now.pos.fen()),
                        "roundtrip " + one.name());
                ok++;
            }
            System.out.println(file + " " + ok + "/" + blocks.size() + " standard games parsed");
        }
    }
}
