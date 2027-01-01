package dev.alfil;

import android.util.JsonReader;

import org.json.*;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;

/** Read-only public endpoints. No arbitrary URLs, cookies, authentication, or uploads. */
final class Sources {
    static final int MAX = 24 * 1024 * 1024;
    private static long limitedUntil;
    static final Pattern LICHESS_ID =
            Pattern.compile(
                    "(?i)(?:https?://)?(?:www\\.)?lichess\\.org/(?:game/(?:export/)?)?([a-z0-9]{8})(?:[a-z0-9]{4})?(?=[/#?\\s]|$)");
    static final Pattern CHESS_ID =
            Pattern.compile(
                    "(?i)chess\\.com/(?:analysis/)?(?:game/(?:live/|daily/)?|live/game/|daily/game/)([a-z0-9-]+)");
    static final Pattern NAME = Pattern.compile("[a-zA-Z0-9_-]{1,40}");
    static final Pattern MONTH = Pattern.compile("(20\\d\\d)[-/](0[1-9]|1[012])");

    static final class Pick {
        String pgn, white, black, date, result, info;

        Pick(String block) {
            pgn = block;
            Map<String, String> tags =
                    Game.tags(block.substring(0, Math.min(block.length(), 5000)));
            white = Game.read(tags, "White", "Blancas");
            black = Game.read(tags, "Black", "Negras");
            date = Game.read(tags, "Date", "").replace('.', '/');
            result = Game.read(tags, "Result", "*").replace("1/2-1/2", "½–½");
            info = Game.read(tags, "Event", "Partida");
        }
    }

    static List<Pick> list(String input, boolean finished) {
        List<Pick> out = new ArrayList<>();
        for (String pgn : Game.split(input)) {
            if (pgn.contains("[Variant \"")
                    && !pgn.contains("[Variant \"Standard\"]")
                    && !pgn.contains("[Variant \"From Position\"]")
                    && !pgn.contains("[Variant \"Chess\"]")) continue;
            Pick p = new Pick(pgn);
            if (finished && p.result.equals("*")) continue;
            out.add(p);
        }
        return out;
    }

    static String read(InputStream stream) throws IOException {
        if (stream == null) throw new IOException("Sin contenido");
        try (InputStream input = stream;
                ByteArrayOutputStream buffer = new ByteArrayOutputStream()) {
            byte[] bytes = new byte[32768];
            int n;
            while ((n = input.read(bytes)) != -1) {
                if (buffer.size() + n > MAX)
                    throw Position.problem(
                            "El archivo supera los 24 MB. Elige un PGN más pequeño.");
                buffer.write(bytes, 0, n);
            }
            return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private static synchronized String get(String endpoint, boolean json) {
        if (System.currentTimeMillis() < limitedUntil)
            throw Position.problem(
                    "La plataforma pidió una pausa. Vuelve a intentarlo en un minuto.");
        HttpURLConnection h = null;
        try {
            URL url = new URL(endpoint);
            if (!"https".equals(url.getProtocol())
                    || !("lichess.org".equals(url.getHost())
                            || "api.chess.com".equals(url.getHost()))) throw new IOException();
            h = (HttpURLConnection) url.openConnection();
            h.setConnectTimeout(14000);
            h.setReadTimeout(26000);
            h.setInstanceFollowRedirects(false);
            h.setRequestProperty("User-Agent", "Alfil/1.0 (Android; chess game analysis)");
            h.setRequestProperty("Accept", json ? "application/json" : "application/x-chess-pgn");
            int status = h.getResponseCode();
            if (status == 429) {
                limitedUntil = System.currentTimeMillis() + 61000L;
                throw Position.problem(
                        "Se alcanzó el límite temporal de la plataforma. Inténtalo en un minuto.");
            }
            if (status == 404)
                throw Position.problem(
                        "No se encontró ese usuario o partida pública. Revisa el nombre y la"
                            + " fecha.");
            if (status == 403)
                throw Position.problem(
                        "La plataforma no permitió esta consulta. También puedes importar el PGN"
                            + " desde la partida.");
            if (status != 200)
                throw Position.problem(
                        "La plataforma no está disponible ahora (HTTP "
                                + status
                                + "). Puedes abrir el PGN manualmente.");
            return read(h.getInputStream());
        } catch (SocketTimeoutException e) {
            throw Position.problem(
                    "La descarga tardó demasiado. Revisa tu conexión o elige otro mes.");
        } catch (IOException e) {
            throw Position.problem(
                    "No se pudo conectar. Comprueba internet o usa un PGN guardado.");
        } finally {
            if (h != null) h.disconnect();
        }
    }

    static String lichessId(String input) {
        Matcher m = LICHESS_ID.matcher(input);
        return m.find() ? m.group(1) : null;
    }

    static String chessId(String input) {
        Matcher m = CHESS_ID.matcher(input);
        return m.find() ? m.group(1) : null;
    }

    static List<Pick> lichess(String input) {
        String value = input.trim();
        String id = lichessId(value);
        String source;
        if (id != null)
            source =
                    get(
                            "https://lichess.org/game/export/"
                                    + id
                                    + "?clocks=false&evals=false&opening=true",
                            false);
        else {
            String user =
                    value.replaceFirst("(?i)^(https?://)?(www\\.)?lichess\\.org/@/", "")
                            .replaceFirst("^@", "")
                            .replaceFirst("/$", "");
            if (!NAME.matcher(user).matches())
                throw Position.problem(
                        "Escribe un usuario de Lichess o pega el enlace de una partida.");
            source =
                    get(
                            "https://lichess.org/api/games/user/"
                                    + user
                                    + "?max=40&finished=true&ongoing=false&clocks=false&evals=false&opening=true",
                            false);
        }
        return list(source, true);
    }

    static List<Pick> chess(String name, String month, String id) {
        String user =
                name.trim()
                        .replaceFirst("(?i)^(?:https?://)?(?:www\\.)?chess\\.com/member/", "")
                        .replaceFirst("/$", "")
                        .toLowerCase(Locale.US);
        if (!NAME.matcher(user).matches())
            throw Position.problem("Escribe el usuario de uno de los jugadores de Chess.com.");
        String base = "https://api.chess.com/pub/player/" + user + "/games/";
        String date = month.trim();
        if (date.isEmpty()) {
            try {
                JSONArray items =
                        new JSONObject(get(base + "archives", true)).getJSONArray("archives");
                if (items.length() == 0) return new ArrayList<>();
                String address = items.getString(items.length() - 1);
                if (address.length() < 7) throw new JSONException("date");
                date = address.substring(address.length() - 7);
            } catch (JSONException e) {
                throw Position.problem(
                        "No se pudo leer el archivo del jugador. Prueba con un mes concreto.");
            }
        }
        if (!MONTH.matcher(date).matches())
            throw Position.problem("Usa año y mes con dos cifras, por ejemplo 2025-05.");
        String endpoint = base + date.replace('-', '/');
        if (id == null) return list(get(endpoint + "/pgn", false), true);
        List<Pick> picks = new ArrayList<>();
        Pick exact = null;
        try (JsonReader in = new JsonReader(new StringReader(get(endpoint, true)))) {
            in.beginObject();
            while (in.hasNext()) {
                if (!in.nextName().equals("games")) {
                    in.skipValue();
                    continue;
                }
                in.beginArray();
                while (in.hasNext()) {
                    String url = "", pgn = "", uuid = "", rules = "chess";
                    in.beginObject();
                    while (in.hasNext()) {
                        String field = in.nextName();
                        switch (field) {
                            case "url":
                                url = in.nextString();
                                break;
                            case "pgn":
                                pgn = in.nextString();
                                break;
                            case "uuid":
                                uuid = in.nextString();
                                break;
                            case "rules":
                                rules = in.nextString();
                                break;
                            default:
                                in.skipValue();
                        }
                    }
                    in.endObject();
                    if (rules.equals("chess") && !pgn.isEmpty()) {
                        Pick p = new Pick(pgn);
                        if (!p.result.equals("*")) {
                            picks.add(p);
                            if (url.endsWith("/" + id)
                                    || uuid.equalsIgnoreCase(id)
                                    || pgn.contains("/" + id + "\"")) exact = p;
                        }
                    }
                }
                in.endArray();
            }
            in.endObject();
        } catch (IOException | IllegalStateException e) {
            throw Position.problem(
                    "No se pudo leer el mes. Prueba a importar el PGN de la partida.");
        }
        if (exact != null) return Collections.singletonList(exact);
        Collections.reverse(picks);
        return picks;
    }
}
