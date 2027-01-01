package dev.alfil;

import static dev.alfil.Position.*;

import android.content.Context;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class StudyData {
    final LinkedHashMap<String, Opening> openings = new LinkedHashMap<>();
    final ArrayList<Puzzle> puzzles = new ArrayList<>();
    final HashMap<String, Puzzle> ids = new HashMap<>();
    static final String[] THEMES = {
        "Mate en 1",
        "Mate en 2",
        "Mate en 3",
        "Principiante",
        "Intermedio",
        "Avanzado",
        "Experto",
        "Maestro"
    };
    volatile boolean ready;

    static String normalized(String q) {
        return java.text.Normalizer.normalize(
                        q.toLowerCase(Locale.ROOT), java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .trim();
    }

    static class Opening {
        final String eco, name, steps, key, search;

        Opening(String[] parts) {
            key = parts[0];
            eco = parts[1];
            name = parts[2];
            steps = parts[3];
            search = normalized(eco + " " + name);
        }

        String shortName() {
            return name.split(" · ")[0];
        }

        Game create() {
            Game game = new Game(Position.start());
            game.event = name;
            for (String token : steps.split(" ")) game.play(code(token));
            return game;
        }
    }

    static class Puzzle {
        int group, rating;
        String id, fen, tags;
        int[] moves;

        Puzzle(String[] p) {
            id = p[1];
            fen = p[2];
            group = Integer.parseInt(p[0]);
            rating = Integer.parseInt(p[4]);
            tags = p[5];
            String[] all = p[3].split(" ");
            moves = new int[all.length];
            for (int i = 0; i < all.length; i++) moves[i] = code(all[i]);
        }

        String idea() {
            String[] tagsEN = {
                "doubleCheck",
                "smotheredMate",
                "backRankMate",
                "discoveredAttack",
                "deflection",
                "hangingPiece",
                "fork",
                "pin",
                "sacrifice",
                "skewer",
                "clearance",
                "attraction",
                "trappedPiece",
                "promotion",
                "zugzwang",
                "interference",
                "xRayAttack",
                "kingsideAttack",
                "queensideAttack",
                "capturingDefender",
                "endgame",
                "middlegame",
                "opening"
            };
            String[] tips = {
                "Busca un jaque doble.",
                "Intenta encerrar al rey con sus propias piezas.",
                "Revisa la última fila del rival.",
                "Al mover una pieza puedes abrir una línea de ataque.",
                "Aleja a un defensor de su casilla.",
                "Busca una pieza que ha quedado sin defensa.",
                "Intenta atacar dos objetivos en una sola jugada.",
                "Busca una pieza que no pueda moverse sin perder material.",
                "Calcula si compensa entregar material.",
                "Busca dos objetivos alineados.",
                "Despeja una casilla o una diagonal.",
                "Atrae al rival a una casilla vulnerable.",
                "Fíjate en las piezas que no tienen una salida segura.",
                "Busca una opción de coronar.",
                "Intenta que todas las respuestas del rival empeoren su posición.",
                "Corta la comunicación entre dos piezas.",
                "Revisa qué hay detrás de las piezas alineadas.",
                "Examina el flanco de rey.",
                "Examina el flanco de dama.",
                "¿Puedes eliminar al defensor?",
                "En los finales también cuenta la actividad del rey.",
                "Compara los jaques, las capturas y las amenazas.",
                "Aprovecha la falta de desarrollo."
            };
            for (int i = 0; i < tagsEN.length; i++) if (tags.contains(tagsEN[i])) return tips[i];
            return "Busca jaques, capturas y amenazas.";
        }
    }

    void load(Context app) throws IOException {
        try (BufferedReader r =
                new BufferedReader(
                        new InputStreamReader(
                                app.getAssets().open("aperturas.tsv"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                Opening o = new Opening(line.split("\t"));
                openings.put(o.key, o);
            }
        }
        try (BufferedReader r =
                new BufferedReader(
                        new InputStreamReader(
                                app.getAssets().open("retos.tsv"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                Puzzle p = new Puzzle(line.split("\t"));
                puzzles.add(p);
                ids.put(p.id, p);
            }
        }
        ready = true;
    }

    Opening lookup(Game.Node n) {
        if (!ready) return null;
        for (; n != null; n = n.parent) {
            if (n.ply > 70 && n.parent != null) continue;
            Opening name = openings.get(n.pos.key());
            if (name != null) return name;
        }
        return null;
    }

    Puzzle day() {
        if (!ready) return null;
        return puzzles.get(
                (int) Math.floorMod(java.time.LocalDate.now().toEpochDay() * 313L, puzzles.size()));
    }

    static String plan(Position p, int move) {
        if (move == 0) return "";
        int type = Math.abs(p.cells[a(move)]), to = b(move), from = a(move);
        Position next = p.after(move);
        String piece = pieceName(type);
        String action;
        if (p.castling(move)) action = "El enroque protege al rey y activa la torre.";
        else if (promo(move) != 0)
            action = "Corona en " + sq(to) + " y elige " + pieceName(promo(move)) + ".";
        else if (p.capture(move)) {
            int taken = p.cells[to] == 0 ? P : Math.abs(p.cells[to]);
            action =
                    "Captura "
                            + new String[] {
                                        "",
                                        "el peón",
                                        "el caballo",
                                        "el alfil",
                                        "la torre",
                                        "la dama",
                                        "el rey"
                                    }
                                    [taken]
                            + " de "
                            + (to == p.ep && type == P ? sq(to - 8 * p.side) + " al paso" : sq(to))
                            + ".";
        } else if ((type == B || type == N)
                && (from / 8 == (p.side == 1 ? 0 : 7))
                && p.number <= 18)
            action =
                    "Desarrolla el "
                            + piece
                            + " hacia "
                            + sq(to)
                            + " y evita perder tiempos con la misma pieza.";
        else if ((to == 27 || to == 28 || to == 35 || to == 36) && type == P)
            action = "Ocupa el centro con el peón de " + sq(from) + " y gana espacio.";
        else if (type == K && p.inCheck(p.side))
            action = "Lleva el rey a " + sq(to) + " para salir del jaque.";
        else
            action =
                    "Mueve "
                            + (type == Q || type == ROOK ? "la " : "el ")
                            + piece
                            + " de "
                            + sq(from)
                            + " a "
                            + sq(to)
                            + ".";
        if (next.inCheck(next.side)) {
            if (next.legal().isEmpty())
                return "Jaque mate. El rey rival no puede escapar, bloquear el jaque ni capturar la"
                           + " pieza que lo amenaza.";
            return action + " Es jaque, así que el rival debe responder.";
        }
        ArrayList<String> attacked = new ArrayList<>();
        for (int s = 0; s < 64; s++) {
            if (next.cells[s] * p.side >= -1 || Math.abs(next.cells[s]) == K) continue;
            if (next.attacked(s, p.side) && !p.attacked(s, p.side)) attacked.add(sq(s));
        }
        if (!attacked.isEmpty())
            action += " Añade presión sobre " + String.join(" y ", attacked) + ".";
        return action;
    }
}
