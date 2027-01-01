package dev.alfil;

import java.io.*;
import java.util.*;

public class RulesTest {
    static long perft(Position p, int depth) {
        if (depth == 0) return 1;
        List<Integer> list = p.legal();
        if (depth == 1) return list.size();
        long n = 0;
        for (int m : list) n += perft(p.after(m), depth - 1);
        return n;
    }

    public static void main(String[] args) throws Exception {
        Position p = Position.start();
        check(perft(p, 4), 197281);
        check(
                perft(
                        Position.parse(
                                "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0"
                                    + " 1"),
                        3),
                97862);
        check(perft(Position.parse("8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1"), 4), 43238);
        check(
                perft(
                        Position.parse(
                                "r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1"),
                        3),
                9467);
        check(
                perft(
                        Position.parse("rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8"),
                        3),
                62379);
        System.out.println("Perft OK");
        if (args.length > 0)
            try (BufferedReader fin = new BufferedReader(new FileReader(args[0]))) {
                int count = 0, total = 0;
                String line;
                while ((line = fin.readLine()) != null) {
                    String[] parts = line.split("\t", -1);
                    p = Position.parse(parts[0]);
                    List<Integer> legal = p.legal();
                    Set<String> expected = new HashSet<>(Arrays.asList(parts[1].split(" ")));
                    expected.remove("");
                    for (int m : legal) {
                        String san = p.san(m, legal);
                        String pair = Position.uci(m) + ":" + san;
                        if (!expected.remove(pair) || p.resolve(san, legal) != m)
                            throw new AssertionError(pair + " -- " + line);
                        total++;
                    }
                    if (!expected.isEmpty() || !parts[0].equals(p.fen()))
                        throw new AssertionError(line + " -- " + expected);
                    count++;
                }
                System.out.println(count + " positions, " + total + " moves + notation OK");
            }
    }

    static void check(long got, long expected) {
        if (got != expected) throw new AssertionError(got + " instead of " + expected);
    }
}
