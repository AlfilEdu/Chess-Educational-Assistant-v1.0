package dev.alfil;

import java.util.*;
import java.util.regex.*;

/** Standard chess. a1=0, h8=63. Positive pieces belong to White. */
final class Position {
    static final int P = 1, N = 2, B = 3, ROOK = 4, Q = 5, K = 6;
    static final String PIECES = " PNBRQK", SPANISH = " PCATDR";
    static final String INITIAL = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";
    static final int[] DF = {1, -1, 0, 0, 1, 1, -1, -1, 1, -1, 1, -1, 2, 2, -2, -2};
    static final int[] DR = {0, 0, 1, -1, 1, -1, 1, -1, 2, 2, -2, -2, 1, -1, 1, -1};
    static final int[][] NEXT = new int[64][16];
    static final int[] CASTLE_MASK = new int[64];

    static {
        Arrays.fill(CASTLE_MASK, 15);
        CASTLE_MASK[0] = 13;
        CASTLE_MASK[4] = 12;
        CASTLE_MASK[7] = 14;
        CASTLE_MASK[56] = 7;
        CASTLE_MASK[60] = 3;
        CASTLE_MASK[63] = 11;
        for (int s = 0; s < 64; s++)
            for (int k = 0; k < 16; k++) {
                int x = (s & 7) + DF[k], y = (s >> 3) + DR[k];
                NEXT[s][k] = (x < 0 || x > 7 || y < 0 || y > 7) ? -1 : x + y * 8;
            }
    }

    byte[] cells = new byte[64];
    int side = 1, castle = 0, ep = -1, half = 0, number = 1;

    Position() {}

    Position(Position p) {
        cells = p.cells.clone();
        side = p.side;
        castle = p.castle;
        ep = p.ep;
        half = p.half;
        number = p.number;
    }

    static int move(int a, int b) {
        return a | (b << 6);
    }

    static int a(int m) {
        return m & 63;
    }

    static int b(int m) {
        return (m >> 6) & 63;
    }

    static int promo(int m) {
        return (m >> 12) & 7;
    }

    static char file(int s) {
        return (char) ('a' + (s & 7));
    }

    static char rank(int s) {
        return (char) ('1' + (s >> 3));
    }

    static String sq(int s) {
        return "" + file(s) + rank(s);
    }

    static int square(String s) {
        if (s.length() != 2) return -1;
        int x = s.charAt(0) - 'a', y = s.charAt(1) - '1';
        return x < 0 || x > 7 || y < 0 || y > 7 ? -1 : y * 8 + x;
    }

    static String uci(int m) {
        return m == 0
                ? ""
                : sq(a(m))
                        + sq(b(m))
                        + (promo(m) == 0
                                ? ""
                                : Character.toString(
                                        Character.toLowerCase(PIECES.charAt(promo(m)))));
    }

    static int code(String u) {
        if (u == null || u.length() < 4 || u.length() > 5) return 0;
        int a = square(u.substring(0, 2)), b = square(u.substring(2, 4));
        if (a < 0 || b < 0 || a == b) return 0;
        int type = u.length() == 5 ? PIECES.indexOf(Character.toUpperCase(u.charAt(4))) : 0;
        if (type < 0 || type == 1 || type > 5) return 0;
        return move(a, b) | (type << 12);
    }

    static Position start() {
        return parse(INITIAL);
    }

    static Position parse(String fen) {
        Position p = new Position();
        String[] parts = fen.trim().split("\\s+");
        String[] rows = parts[0].split("/", -1);
        if (rows.length != 8) throw problem("El tablero debe tener ocho filas.");
        for (int r = 0; r < 8; r++) {
            int col = 0;
            for (char c : rows[r].toCharArray()) {
                if (c >= '1' && c <= '8') {
                    col += c - '0';
                    continue;
                }
                int value = PIECES.indexOf(Character.toUpperCase(c));
                if (value < 1 || col >= 8)
                    throw problem(
                            "Hay una pieza o una casilla incorrecta en la fila " + (8 - r) + ".");
                p.cells[(7 - r) * 8 + col++] = (byte) (Character.isUpperCase(c) ? value : -value);
            }
            if (col != 8) throw problem("Revisa la fila " + (8 - r) + " de la posición FEN.");
        }
        if (parts.length > 1) {
            if ("b".equals(parts[1])) p.side = -1;
            else if (!"w".equals(parts[1])) throw problem("Indica el turno con w o b.");
        }
        if (parts.length > 2 && !"-".equals(parts[2])) {
            for (char c : parts[2].toCharArray()) {
                int i = "KQkq".indexOf(c);
                if (i < 0) throw problem("Solo se admite el enroque del ajedrez clásico.");
                p.castle |= 1 << i;
            }
        }
        if (parts.length > 3 && !"-".equals(parts[3])) {
            p.ep = square(parts[3]);
            if (p.ep < 0) throw problem("La casilla de captura al paso no es válida.");
        }
        try {
            if (parts.length > 4) p.half = Integer.parseInt(parts[4]);
            if (parts.length > 5) p.number = Math.max(1, Integer.parseInt(parts[5]));
        } catch (NumberFormatException e) {
            throw problem("Los dos últimos campos FEN deben ser números.");
        }
        if (parts.length > 6 || p.half < 0 || p.half > 10000 || p.number > 100000)
            throw problem("Revisa los campos de la posición FEN.");
        p.validate();
        return p;
    }

    static IllegalArgumentException problem(String msg) {
        return new IllegalArgumentException(msg);
    }

    int possibleCastling() {
        int x = 0;
        if (cells[4] == K) {
            if (cells[7] == ROOK) x |= 1;
            if (cells[0] == ROOK) x |= 2;
        }
        if (cells[60] == -K) {
            if (cells[63] == -ROOK) x |= 4;
            if (cells[56] == -ROOK) x |= 8;
        }
        return x;
    }

    void validate() {
        for (int c : new int[] {1, -1}) {
            int[] cnt = new int[7];
            int total = 0;
            for (int s = 0; s < 64; s++)
                if (c * cells[s] > 0) {
                    int t = c * cells[s];
                    cnt[t]++;
                    total++;
                    if (t == P && (s < 8 || s >= 56))
                        throw problem("Un peón no puede estar en la primera o la última fila.");
                }
            if (cnt[K] != 1) throw problem("Coloca un solo rey de cada color.");
            if (total > 16 || cnt[P] > 8) throw problem("Hay demasiadas piezas de un mismo color.");
            int extra =
                    Math.max(0, cnt[Q] - 1)
                            + Math.max(0, cnt[ROOK] - 2)
                            + Math.max(0, cnt[B] - 2)
                            + Math.max(0, cnt[N] - 2);
            if (extra + cnt[P] > 8)
                throw problem("Hay demasiadas piezas para los peones disponibles.");
        }
        if (inCheck(-side))
            throw problem("El rey del bando que acaba de jugar quedó en jaque. Revisa el turno.");
        if ((castle & possibleCastling()) != castle)
            throw problem("Faltan el rey o las torres para el enroque indicado.");
        if (ep != -1
                && ((ep >> 3) != (side == 1 ? 5 : 2)
                        || cells[ep] != 0
                        || cells[ep - 8 * side] != -side * P
                        || cells[ep + 8 * side] != 0))
            throw problem("La captura al paso no concuerda con el último avance.");
    }

    String boardFen() {
        StringBuilder out = new StringBuilder(78);
        for (int row = 7; row >= 0; row--) {
            int empty = 0;
            for (int x = 0; x < 8; x++) {
                int t = cells[row * 8 + x];
                if (t == 0) {
                    empty++;
                    continue;
                }
                if (empty > 0) {
                    out.append(empty);
                    empty = 0;
                }
                char c = PIECES.charAt(Math.abs(t));
                out.append(t > 0 ? c : Character.toLowerCase(c));
            }
            if (empty > 0) out.append(empty);
            if (row > 0) out.append('/');
        }
        return out.toString();
    }

    String key() {
        String rights = "";
        for (int i = 0; i < 4; i++) if ((castle & (1 << i)) != 0) rights += "KQkq".charAt(i);
        boolean capturable = false;
        if (ep >= 0)
            for (int m : legal())
                if (b(m) == ep && Math.abs(cells[a(m)]) == P) {
                    capturable = true;
                    break;
                }
        return boardFen()
                + (side == 1 ? " w " : " b ")
                + (rights.isEmpty() ? "-" : rights)
                + " "
                + (capturable ? sq(ep) : "-");
    }

    String fen() {
        String rights = "";
        for (int i = 0; i < 4; i++) if ((castle & (1 << i)) != 0) rights += "KQkq".charAt(i);
        return boardFen()
                + (side == 1 ? " w " : " b ")
                + (rights.isEmpty() ? "-" : rights)
                + " "
                + (ep < 0 ? "-" : sq(ep))
                + " "
                + half
                + " "
                + number;
    }

    int king(int color) {
        for (int i = 0; i < 64; i++) if (cells[i] == color * K) return i;
        return -1;
    }

    boolean inCheck(int color) {
        int s = king(color);
        return s >= 0 && attacked(s, -color);
    }

    boolean attacked(int s, int by) {
        for (int d = 0; d < 8; d++) {
            int t = NEXT[s][d];
            boolean near = true;
            while (t >= 0) {
                int x = cells[t] * by;
                if (x != 0) {
                    if (x == Q
                            || x == (d < 4 ? ROOK : B)
                            || (near && (x == K || (x == P && d >= 4 && DR[d] == -by))))
                        return true;
                    break;
                }
                near = false;
                t = NEXT[t][d];
            }
        }
        for (int d = 8; d < 16; d++) {
            int t = NEXT[s][d];
            if (t >= 0 && cells[t] == by * N) return true;
        }
        return false;
    }

    boolean capture(int m) {
        return cells[b(m)] != 0 || (b(m) == ep && Math.abs(cells[a(m)]) == P);
    }

    boolean castling(int m) {
        return Math.abs(cells[a(m)]) == K && Math.abs(b(m) - a(m)) == 2;
    }

    Position after(int m) {
        Position p = new Position(this);
        int a = a(m), b = b(m), t = Math.abs(cells[a]);
        p.cells[b] = cells[a];
        p.cells[a] = 0;
        p.ep = -1;
        p.half = (t == P || cells[b] != 0) ? 0 : half + 1;
        p.castle &= CASTLE_MASK[a] & CASTLE_MASK[b];
        if (t == P) {
            if (b == ep) p.cells[b - side * 8] = 0;
            if (Math.abs(b - a) == 16) p.ep = (a + b) / 2;
            if (promo(m) != 0) p.cells[b] = (byte) (side * promo(m));
        }
        if (t == K && Math.abs(b - a) == 2) {
            int rook = b > a ? a + 3 : a - 4;
            p.cells[(a + b) / 2] = cells[rook];
            p.cells[rook] = 0;
        }
        if (side < 0) p.number++;
        p.side = -side;
        return p;
    }

    private void candidate(List<Integer> result, int from, int to) {
        if (Math.abs(cells[to]) == K) return;
        int m = move(from, to);
        if (!after(m).inCheck(side)) {
            if (cells[from] * side == P && (to < 8 || to >= 56)) {
                for (int p = Q; p >= N; p--) result.add(m | (p << 12));
            } else result.add(m);
        }
    }

    List<Integer> legal() {
        ArrayList<Integer> list = new ArrayList<>(42);
        for (int s = 0; s < 64; s++) {
            int t = cells[s] * side;
            if (t <= 0) continue;
            if (t == P) {
                int to = s + 8 * side;
                if (to < 0 || to >= 64) continue;
                if (cells[to] == 0) {
                    candidate(list, s, to);
                    if (s / 8 == (side == 1 ? 1 : 6) && cells[to + side * 8] == 0)
                        candidate(list, s, to + side * 8);
                }
                for (int k = -1; k <= 1; k += 2) {
                    int d = to + k;
                    if ((s & 7) + k < 0 || (s & 7) + k > 7) continue;
                    if (cells[d] * side < 0 || d == ep) candidate(list, s, d);
                }
                continue;
            }
            if (t == K && castle != 0 && s == (side == 1 ? 4 : 60) && !attacked(s, -side)) {
                int rights = (side == 1 ? castle : castle >> 2);
                if ((rights & 1) != 0
                        && cells[s + 1] == 0
                        && cells[s + 2] == 0
                        && !attacked(s + 1, -side)) candidate(list, s, s + 2);
                if ((rights & 2) != 0
                        && cells[s - 1] == 0
                        && cells[s - 2] == 0
                        && cells[s - 3] == 0
                        && !attacked(s - 1, -side)) candidate(list, s, s - 2);
            }
            int lo = t == N ? 8 : t == B ? 4 : 0, hi = t == N ? 16 : t == ROOK ? 4 : 8;
            for (int d = lo; d < hi; d++) {
                for (int to = NEXT[s][d]; to >= 0 && cells[to] * side <= 0; to = NEXT[to][d]) {
                    candidate(list, s, to);
                    if (cells[to] != 0 || t == K || t == N) break;
                }
            }
        }
        return list;
    }

    boolean insufficient() {
        int n = 0, b = 0, colors = 0;
        for (int s = 0; s < 64; s++)
            switch (Math.abs(cells[s])) {
                case N:
                    n++;
                    break;
                case B:
                    b++;
                    colors |= 1 << (((s & 7) + (s >> 3)) & 1);
                    break;
                case ROOK:
                case Q:
                case P:
                    return false;
            }
        return n + b <= 1 || (n == 0 && colors != 3);
    }

    String san(int m) {
        return san(m, legal());
    }

    String san(int m, List<Integer> legal) {
        int f = a(m), t = b(m), kind = Math.abs(cells[f]);
        StringBuilder out = new StringBuilder();
        if (castling(m)) out.append(t > f ? "O-O" : "O-O-O");
        else {
            boolean take = capture(m);
            if (kind != P) {
                out.append(PIECES.charAt(kind));
                boolean other = false, sameFile = false, sameRank = false;
                for (int alt : legal)
                    if (alt != m && b(alt) == t && cells[a(alt)] == cells[f]) {
                        other = true;
                        sameFile |= file(a(alt)) == file(f);
                        sameRank |= rank(a(alt)) == rank(f);
                    }
                if (other) {
                    if (!sameFile || sameRank) out.append(file(f));
                    if (sameFile) out.append(rank(f));
                }
            } else if (take) out.append(file(f));
            if (take) out.append('x');
            out.append(sq(t));
            if (promo(m) != 0) out.append('=').append(PIECES.charAt(promo(m)));
        }
        Position next = after(m);
        if (next.inCheck(next.side)) out.append(next.legal().isEmpty() ? '#' : '+');
        return out.toString();
    }

    static String es(String san) {
        if (san == null) return "";
        StringBuilder sb = new StringBuilder(san);
        for (int i = 0; i < sb.length(); i++) {
            int p = PIECES.indexOf(sb.charAt(i));
            if (p > 0) sb.setCharAt(i, SPANISH.charAt(p));
        }
        return sb.toString();
    }

    private static final Pattern ALG =
            Pattern.compile("^([KQRBNP]?)([a-h]?)([1-8]?)[x:]?([a-h][1-8])=?([QRBN]?)$");

    int resolve(String token, List<Integer> moves) {
        String z =
                token.replace('0', 'O')
                        .replace('–', '-')
                        .replaceAll("[+#!?]+$", "")
                        .replaceAll("(?i)e\\.?p\\.?$", "");
        if (z.equalsIgnoreCase("O-O") || z.equalsIgnoreCase("O-O-O")) {
            int m = move(side == 1 ? 4 : 60, (side == 1 ? 4 : 60) + (z.length() == 3 ? 2 : -2));
            return moves.contains(m) ? m : 0;
        }
        int code = code(z);
        if (code != 0 && moves.contains(code)) return code;
        Matcher match = ALG.matcher(z.replace("-", ""));
        if (!match.matches()) return 0;
        int type = match.group(1).isEmpty() ? P : PIECES.indexOf(match.group(1));
        int dest = square(match.group(4));
        int prom = match.group(5).isEmpty() ? 0 : PIECES.indexOf(match.group(5));
        int found = 0;
        for (int m : moves)
            if (b(m) == dest && side * cells[a(m)] == type && promo(m) == prom) {
                if (!match.group(2).isEmpty() && file(a(m)) != match.group(2).charAt(0)) continue;
                if (!match.group(3).isEmpty() && rank(a(m)) != match.group(3).charAt(0)) continue;
                if (found != 0) return 0;
                found = m;
            }
        return found;
    }

    String who() {
        return side == 1 ? "Blancas" : "Negras";
    }

    static String pieceName(int piece) {
        return new String[] {"casilla", "peón", "caballo", "alfil", "torre", "dama", "rey"}
                [Math.abs(piece)];
    }
}
