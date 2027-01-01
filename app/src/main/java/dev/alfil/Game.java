package dev.alfil;

import static dev.alfil.Position.*;

import java.util.*;
import java.util.regex.*;

/** A PGN tree. First child is the original main line, active is the current selection. */
final class Game {
    static final int MAX_PLIES = 6000, MAX_NODES = 12000;
    static final Pattern HEADER =
            Pattern.compile(
                    "(?m)^\\s*\\[([A-Za-z0-9_]+)\\s+\"((?:[^\"\\\\\\r"
                        + "\\n"
                        + "]|\\\\.)*)\"\\s*\\][ \\t]*");
    static final Pattern TOKENS = Pattern.compile("\\{[^}]*\\}|;[^\\r\\n]*|\\(|\\)|[^\\s{}();]+");
    static final Pattern RESULT = Pattern.compile("1-0|0-1|1/2-1/2|\\*");
    static final Pattern NAG = Pattern.compile("\\$\\d+");
    static final Pattern NUMBER = Pattern.compile("^(?:\\d+\\.+|\\.+)");
    static final Pattern DIVIDER = Pattern.compile("(?mi)^\\s*(?=\\[Event\\s+\")");

    static class Node {
        final Position pos;
        final String san;
        final Node parent;
        final ArrayList<Node> children = new ArrayList<>();
        final int move, ply;
        String note = "";
        int active;
        // Cache evaluations only for the active session. PGN export stays independent.
        int analysisDepth, evaluation, preferred;

        void remember(int depth, int score, int move) {
            if (depth >= analysisDepth) {
                analysisDepth = depth;
                evaluation = score;
                preferred = move;
            }
        }

        Node(Node parent, int m, Position pos, String san) {
            this.parent = parent;
            this.move = m;
            this.pos = pos;
            this.san = san;
            ply = parent == null ? 0 : parent.ply + 1;
        }

        Node next() {
            return children.isEmpty() ? null : children.get(active);
        }

        Node end() {
            Node n = this;
            while (n.next() != null) n = n.next();
            return n;
        }

        boolean repeated() {
            int times = 1;
            String key = pos.key();
            for (Node n = parent; n != null && ply - n.ply <= pos.half; n = n.parent) {
                if (n.pos.side == pos.side
                        && Arrays.equals(n.pos.cells, pos.cells)
                        && key.equals(n.pos.key())
                        && ++times >= 3) return true;
            }
            return false;
        }

        String outcome(List<Integer> moves) {
            if (moves.isEmpty()) return pos.inCheck(pos.side) ? "Jaque mate" : "Tablas por ahogado";
            if (pos.insufficient()) return "Tablas por material insuficiente";
            if (pos.half >= 100) return "Tablas por la regla de 50 jugadas";
            if (repeated()) return "Tablas por repetición";
            return null;
        }

        String result(List<Integer> moves) {
            String state = outcome(moves);
            if (state == null) return "*";
            if (state.startsWith("Jaque")) return pos.side == 1 ? "0-1" : "1-0";
            return "1/2-1/2";
        }

        String before() {
            return parent == null ? "" : parent.pos.number + (parent.pos.side == 1 ? "." : "...");
        }

        String notation(boolean es) {
            return es ? Position.es(san) : san;
        }

        boolean main() {
            for (Node n = this; n.parent != null; n = n.parent)
                if (n != n.parent.children.get(0)) return false;
            return true;
        }

        /** Use the reversible history so Stockfish can evaluate repetitions. */
        String enginePosition() {
            Node n = this;
            ArrayDeque<String> mv = new ArrayDeque<>();
            while (n.parent != null && n.pos.half > 0 && mv.size() < 100) {
                mv.addFirst(uci(n.move));
                n = n.parent;
            }
            return "position fen "
                    + n.pos.fen()
                    + (mv.isEmpty() ? "" : " moves " + String.join(" ", mv));
        }
    }

    final Node root;
    Node now;
    String white = "Blancas",
            black = "Negras",
            event = "Análisis",
            site = "Alfil",
            date = "????.??.??",
            result = "*";
    int nodes;
    long savedId;

    Game(Position p) {
        root = now = new Node(null, 0, p, "");
    }

    Node add(int m, List<Integer> legal) {
        for (int i = 0; i < now.children.size(); i++)
            if (now.children.get(i).move == m) {
                now.active = i;
                return now = now.children.get(i);
            }
        if (m == 0 || !legal.contains(m)) throw problem("La jugada no es legal en esta posición.");
        if (now.ply >= MAX_PLIES || nodes >= MAX_NODES)
            throw problem("El árbol de variantes es demasiado grande.");
        Node n = new Node(now, m, now.pos.after(m), now.pos.san(m, legal));
        now.active = now.children.size();
        now.children.add(n);
        nodes++;
        return now = n;
    }

    Node play(int m) {
        return add(m, now.pos.legal());
    }

    void go(Node n) {
        for (Node j = n; j.parent != null; j = j.parent)
            j.parent.active = j.parent.children.indexOf(j);
        now = n;
    }

    List<Node> line() {
        ArrayList<Node> a = new ArrayList<>();
        for (Node n = root; n != null; n = n.next()) a.add(n);
        return a;
    }

    String cursor() {
        StringBuilder s = new StringBuilder();
        for (Node n = root.next(); n != null; n = n.next()) s.append(uci(n.move)).append(' ');
        return now.ply + "|" + s;
    }

    void restore(String cursor) {
        if (cursor == null || !cursor.contains("|")) return;
        String[] parts = cursor.split("\\|", 2);
        Node n = root, selected = root;
        int which;
        try {
            which = Integer.parseInt(parts[0]);
        } catch (Exception e) {
            return;
        }
        for (String token : parts[1].split(" ")) {
            int m = code(token);
            boolean ok = false;
            for (int i = 0; i < n.children.size(); i++)
                if (n.children.get(i).move == m) {
                    n.active = i;
                    n = n.next();
                    if (n.ply <= which) selected = n;
                    ok = true;
                    break;
                }
            if (!ok) break;
        }
        now = selected;
    }

    String name() {
        return (white.equals("Blancas") && black.equals("Negras")) ? event : white + " – " + black;
    }

    static List<String> split(String input) {
        ArrayList<String> out = new ArrayList<>();
        String s = input.replace("\ufeff", "").trim();
        Matcher m = DIVIDER.matcher(s);
        int prev = 0;
        while (m.find()) {
            if (m.start() > prev) {
                String block = s.substring(prev, m.start()).trim();
                if (!block.isEmpty()) out.add(block);
                if (out.size() >= 5000)
                    throw problem("Elige un archivo con menos de 5000 partidas.");
            }
            prev = m.start();
        }
        String last = s.substring(prev).trim();
        if (!last.isEmpty()) out.add(last);
        return out;
    }

    static Map<String, String> tags(String text) {
        Matcher m = HEADER.matcher(text);
        Map<String, String> tags = new LinkedHashMap<>();
        while (m.find() && tags.size() < 120) {
            String v = m.group(2).replace("\\\"", "\"").replace("\\\\", "\\");
            tags.put(m.group(1), v.substring(0, Math.min(512, v.length())));
        }
        return tags;
    }

    static String read(Map<String, String> t, String name, String def) {
        String s = t.get(name);
        return s == null || s.trim().isEmpty() || s.equals("?") ? def : s.trim();
    }

    static Game parse(String input) {
        String s = input.replace("\ufeff", "").replace("\u00a0", " ").trim();
        if (s.isEmpty()) throw problem("Pega una posición FEN o una partida PGN.");
        if (s.length() > 2000000)
            throw problem("El archivo es demasiado grande para una sola partida.");
        if (s.matches("(?s)^[1-8rnbqkpRNBQKP]+/.*")) return new Game(Position.parse(s));
        Map<String, String> t = tags(s);
        String kind = read(t, "Variant", "Standard");
        if (!kind.matches("(?i)Standard|Chess|From Position|Normal|Classical"))
            throw problem("Esta partida es de una variante distinta del ajedrez clásico.");
        Game g = new Game(Position.parse(read(t, "FEN", INITIAL)));
        g.white = read(t, "White", "Blancas");
        g.black = read(t, "Black", "Negras");
        g.event = read(t, "Event", "Análisis");
        g.date = read(t, "Date", g.date);
        g.site = read(t, "Site", g.site);
        g.result = read(t, "Result", "*");
        if (!RESULT.matcher(g.result).matches()) g.result = "*";
        String body = HEADER.matcher(s).replaceAll(" ").replaceAll("(?m)^%.*$", "");
        Matcher lexer = TOKENS.matcher(body);
        ArrayDeque<Node> prev = new ArrayDeque<>();
        while (lexer.find()) {
            String tok = lexer.group();
            if (tok.startsWith("{") || tok.startsWith(";")) {
                String comment =
                        tok.substring(1, tok.length() - (tok.startsWith("{") ? 1 : 0))
                                .replaceAll("\\[%[^\\]]*\\]", "")
                                .trim();
                if (!comment.isEmpty() && g.now.note.length() < 3000) {
                    String all = (g.now.note + " " + comment).trim();
                    g.now.note = all.substring(0, Math.min(all.length(), 3000));
                }
                continue;
            }
            if (tok.equals("(")) {
                if (g.now.parent == null || prev.size() >= 32)
                    throw problem("La variante PGN está mal situada o anidada.");
                prev.push(g.now);
                g.now = g.now.parent;
                continue;
            }
            if (tok.equals(")")) {
                if (prev.isEmpty()) throw problem("Hay un paréntesis de más en la partida.");
                g.now = prev.pop();
                g.now.parent.active = g.now.parent.children.indexOf(g.now);
                continue;
            }
            tok = NUMBER.matcher(NAG.matcher(tok).replaceAll("")).replaceFirst("");
            if (tok.isEmpty() || tok.matches("[!?]+|e\\.p\\.|ep")) continue;
            if (RESULT.matcher(tok).matches()) {
                if (prev.isEmpty()) {
                    g.result = tok;
                    break;
                }
                continue;
            }
            if (tok.length() > 28) throw problem("No se reconoce la notación. Usa PGN o FEN.");
            List<Integer> moves = g.now.pos.legal();
            int code = g.now.pos.resolve(tok, moves);
            if (code == 0)
                throw problem(
                        "Revisa la jugada "
                                + g.now.pos.number
                                + (g.now.pos.side == 1 ? ". " : "... ")
                                + tok
                                + ". Usa notación PGN internacional.");
            g.add(code, moves);
        }
        if (!prev.isEmpty()) throw problem("Falta cerrar una variante del PGN.");
        if (g.nodes == 0 && !t.containsKey("FEN") && t.isEmpty())
            throw problem("No se encontraron jugadas. Usa PGN o FEN.");
        g.go(g.root.end());
        return g;
    }

    private static void tag(StringBuilder out, String k, String s) {
        out.append('[')
                .append(k)
                .append(" \"")
                .append(
                        s.replace("\\", "\\\\")
                                .replace("\"", "\\\"")
                                .replace('\n', ' ')
                                .replace('\r', ' '))
                .append("\"]\n");
    }

    String export() {
        StringBuilder out = new StringBuilder();
        Node main = root;
        while (!main.children.isEmpty()) main = main.children.get(0);
        String end = main.result(main.pos.legal());
        if (end.equals("*")) end = result;
        tag(out, "Event", event);
        tag(out, "Site", site);
        tag(out, "Date", date);
        tag(out, "Round", "-");
        tag(out, "White", white);
        tag(out, "Black", black);
        tag(out, "Result", end);
        if (!INITIAL.equals(root.pos.fen())) {
            tag(out, "SetUp", "1");
            tag(out, "FEN", root.pos.fen());
        }
        out.append('\n');
        comment(out, root);
        if (!root.children.isEmpty()) writeLine(out, root.children.get(0), false, 0);
        return out.append(end).toString();
    }

    private static void comment(StringBuilder out, Node n) {
        if (!n.note.isEmpty())
            out.append('{').append(n.note.replace('}', ' ').replace('{', ' ')).append("} ");
    }

    private static void writeLine(StringBuilder out, Node first, boolean alt, int level) {
        Node n = first;
        boolean prefix = true;
        while (n != null) {
            if (n.parent.pos.side == 1 || prefix) out.append(n.before()).append(' ');
            out.append(n.san).append(' ');
            comment(out, n);
            prefix = false;
            if (!(alt && n == first) && n.parent.children.size() > 1) {
                if (level >= 32) throw problem("Demasiadas variantes anidadas para exportar.");
                for (int i = 1; i < n.parent.children.size(); i++) {
                    out.append('(');
                    writeLine(out, n.parent.children.get(i), true, level + 1);
                    out.append(") ");
                }
                prefix = true;
            }
            n = n.children.isEmpty() ? null : n.children.get(0);
        }
    }
}
