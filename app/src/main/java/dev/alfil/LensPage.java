package dev.alfil;

import static dev.alfil.Position.*;
import static dev.alfil.Ui.*;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.projection.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;

import java.util.*;

final class LensPage {
    static final int PROJECTION = 602, OVERLAY = 603;
    final MainActivity a;
    final Ui u;
    boolean asked;

    LensPage(MainActivity activity) {
        a = activity;
        u = a.u;
        LensService.page = new java.lang.ref.WeakReference<>(this);
    }

    void render() {
        LinearLayout p = a.page(18);
        a.heading(
                p,
                "Lente",
                R.drawable.ic_sliders_horizontal,
                "Configuración del motor",
                () -> a.options.show(true));
        LinearLayout feature = u.add(p, u.panel());
        u.pad(feature, 15, 16, 14, 16);
        feature.setBackground(u.shape(0xff23312a, 21, 0xff344b3e));
        LinearLayout row = u.add(feature, u.row());
        LinearLayout words = u.flex(row, u.col(), WRAP);
        TextView cap = u.add(words, u.label("Stockfish 19"));
        cap.setTextColor(ACCENT);
        u.space(words, 8);
        u.add(words, u.text("Lee un tablero\nde otra app", 20, INK, 800));
        u.space(words, 9);
        u.add(
                words,
                u.text("Para análisis, estudios y práctica contra la computadora.", 13, SUB, 550));
        u.space(row, 9);
        int dim = Math.min(140, (a.pageWidth() - 70) * 43 / 100);
        BoardView mini = new BoardView(a, a.cfg);
        mini.small();
        Position sample = Position.parse("6k1/5ppp/8/8/8/8/5PPP/4R1K1 w - - 0 1");
        mini.render(sample, Collections.emptyList(), 0, false, false);
        mini.arrows(code("e1e8"));
        u.add(row, mini, dim, dim);
        u.space(feature, 17);
        if (LensService.active) {
            u.add(
                    feature,
                    u.button(
                            "Detener lente",
                            R.drawable.ic_circle_stop,
                            RED,
                            ON,
                            () -> {
                                a.stopService(new Intent(a, LensService.class));
                            }),
                    MATCH,
                    49);
        } else
            u.add(
                    feature,
                    u.primary("Activar lente flotante", R.drawable.ic_scan_eye, this::permissions),
                    MATCH,
                    49);
        u.space(p, 11);
        u.add(
                p,
                u.second("Abrir una captura", R.drawable.ic_image_plus, () -> a.library.pick(true)),
                MATCH,
                48);
        u.space(p, 20);
        u.add(p, u.label("Cómo se usa"));
        u.space(p, 7);
        step(
                p,
                1,
                "Abre un tablero 2D completo",
                "Usa una posición de estudio en Chess.com, Lichess u otra app. Evita gráficos sobre"
                    + " las piezas.");
        step(
                p,
                2,
                "Toca el escáner flotante",
                "Toca el asa para cambiar la barra de lado o arrástrala. Si empiezas en la posición"
                    + " inicial, la lente aprende el diseño de las piezas.");
        step(
                p,
                3,
                "Confirma el turno y la orientación",
                "Toca B o N para cambiar el turno. Usa el botón de giro si las piezas de abajo no"
                    + " coinciden.");
        u.space(p, 8);
        u.divider(p);
        u.space(p, 7);
        u.add(
                p,
                u.setting(
                        "Seguir el tablero",
                        "Mientras la lente esté activa, vuelve a leer el tablero cada dos segundos."
                            + " Puedes pausarlo en la barra.",
                        a.cfg.follow,
                        v -> {
                            a.cfg.follow = v;
                            a.cfg.save();
                            if (LensService.active) LensService.setFollow(v);
                        }));
        u.space(p, 10);
        u.add(
                p,
                u.item(
                        "Privacidad y uso permitido",
                        "Procesamiento en el dispositivo",
                        R.drawable.ic_shield_check,
                        ACCENT,
                        () -> a.options.about()));
    }

    void step(LinearLayout column, int n, String title, String body) {
        LinearLayout r = u.add(column, u.row());
        r.setGravity(Gravity.TOP);
        u.pad(r, 0, 8, 0, 8);
        TextView num = u.add(r, u.center("" + n, 13, ACCENT, 800), 29, 29);
        num.setBackground(u.shape(MOSS, 10));
        u.space(r, 12);
        LinearLayout text = u.flex(r, u.col(), WRAP);
        u.add(text, u.text(title, 14, INK, 750));
        u.space(text, 4);
        u.add(text, u.text(body, 13, SUB, 500));
    }

    void permissions() {
        Ui.Sheet s = u.sheet("Antes de activar la lente");
        s.message(
                "Android pedirá mostrar controles sobre otras apps y compartir la pantalla. Para"
                    + " colocar las flechas correctamente, usa la pantalla completa en vertical.");
        s.message(
                "Solo se procesan imágenes en tu teléfono al pulsar el escáner"
                        + (a.cfg.follow
                                ? " o cada dos segundos mientras esté activo el seguimiento."
                                : ". El seguimiento está desactivado.")
                        + " Las capturas no se guardan ni se envían.");
        s.message(
                "Cierra la lente con la X antes de abrir contenido sensible. No uses el motor"
                    + " durante partidas contra otras personas en Chess.com o Lichess.");
        s.actionButton(
                "Continuar",
                R.drawable.ic_arrow_right,
                () -> {
                    s.close();
                    start();
                });
        s.show();
    }

    void start() {
        if (!android.provider.Settings.canDrawOverlays(a)) {
            try {
                a.startActivityForResult(
                        new Intent(
                                android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:" + a.getPackageName())),
                        OVERLAY);
            } catch (ActivityNotFoundException e) {
                u.alert(
                        "Permiso de superposición",
                        "Autoriza a Alfil para mostrarse sobre otras apps en los ajustes de"
                            + " Android. También puedes importar una captura sin ese permiso.");
            }
            return;
        }
        if (Build.VERSION.SDK_INT >= 33
                && !asked
                && a.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
            asked = true;
            a.requestPermissions(
                    new String[] {android.Manifest.permission.POST_NOTIFICATIONS}, 601);
            return;
        }
        MediaProjectionManager mgr = a.getSystemService(MediaProjectionManager.class);
        try {
            Intent i =
                    Build.VERSION.SDK_INT >= 34
                            ? mgr.createScreenCaptureIntent(
                                    MediaProjectionConfig.createConfigForDefaultDisplay())
                            : mgr.createScreenCaptureIntent();
            a.startActivityForResult(i, PROJECTION);
        } catch (Exception e) {
            u.alert(
                    "Captura no disponible",
                    "Este dispositivo no permite compartir la pantalla. Puedes abrir una captura"
                        + " desde Archivos.");
        }
    }

    void result(int req, int code, Intent data) {
        if (req == OVERLAY) {
            if (android.provider.Settings.canDrawOverlays(a)) start();
            else u.toast("La lente necesita permiso para mostrarse sobre otras apps.");
        } else if (req == PROJECTION && code == Activity.RESULT_OK && data != null) {
            try {
                a.startForegroundService(
                        new Intent(a, LensService.class)
                                .putExtra("result", code)
                                .putExtra("token", data));

            } catch (Exception e) {
                u.alert(
                        "No se pudo iniciar la lente",
                        "Vuelve a abrir Alfil y concede los permisos de captura.");
            }
        }
    }

    void resume() {
        if (a.page == MainActivity.LENS
                && a.editor == null
                && a.stage != null
                && a.stage.getWidth() > 0) a.redraw();
    }

    void receive() {
        Vision.Result r = LensService.take();
        if (r != null) a.positionEditor(r.pos, r.uncertain, r.flipped);
    }

    void readImage(Uri uri) {
        Ui.Sheet wait = u.sheet("Leyendo el tablero");
        wait.message("Reconociendo las piezas en el dispositivo…");
        wait.show();
        a.io.execute(
                () -> {
                    try {
                        Bitmap b = Vision.decode(a, uri);
                        Vision.Result result = Vision.analyze(a, b, null, 0, 0, null, null);
                        a.post(
                                () -> {
                                    if (!wait.dialog.isShowing()) {
                                        b.recycle();
                                        return;
                                    }
                                    wait.close();
                                    if (result == null) crop(b);
                                    else {
                                        b.recycle();
                                        a.positionEditor(
                                                result.pos, result.uncertain, result.flipped);
                                    }
                                });
                    } catch (Exception | OutOfMemoryError e) {
                        a.post(
                                () -> {
                                    if (wait.dialog.isShowing()) {
                                        wait.close();
                                        u.alert(
                                                "Imagen no válida",
                                                "Prueba una captura más pequeña en la que se vean"
                                                    + " las 64 casillas del tablero.");
                                    }
                                });
                    }
                });
    }

    void crop(Bitmap image) {
        Ui.Sheet sheet = u.sheet("Ajusta el recuadro");
        sheet.message(
                "No se detectaron los bordes. Desliza el marco sobre las 64 casillas y ajusta el"
                    + " tamaño.");
        CropView v =
                u.add(
                        sheet.content,
                        new CropView(image),
                        MATCH,
                        Math.max(180, Math.min(380, u.height() - 430)));
        u.add(
                sheet.content,
                u.slider(
                        "Tamaño",
                        20,
                        100,
                        100,
                        " %",
                        pct -> {
                            v.scale = pct * .01f;
                            v.limit();
                            v.invalidate();
                        }));
        sheet.actionButton(
                "Leer selección",
                R.drawable.ic_scan,
                () -> {
                    Rect region = v.box();
                    sheet.close();
                    a.library.work(
                            "Leyendo selección",
                            () -> Vision.analyze(a, image, region, 0, 0, null, null),
                            r -> {
                                image.recycle();
                                if (r == null) u.toast("El tablero es demasiado pequeño.");
                                else a.positionEditor(r.pos, r.uncertain, r.flipped);
                            });
                });
        sheet.show();
    }

    final class CropView extends View {
        final Bitmap b;
        float x, y, zoom, dx, dy, scale = 1;
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

        CropView(Bitmap bitmap) {
            super(a);
            b = bitmap;
            x = b.getWidth() / 2f;
            y = b.getHeight() / 2f;
        }

        float half() {
            return .5f * scale * Math.min(b.getWidth(), b.getHeight());
        }

        void limit() {
            float s = half();
            x = Math.max(s, Math.min(x, b.getWidth() - s));
            y = Math.max(s, Math.min(y, b.getHeight() - s));
        }

        Rect box() {
            float h = half();
            int xx = Math.round(x - h), yy = Math.round(y - h), n = Math.round(2 * h);
            return new Rect(xx, yy, xx + n, yy + n);
        }

        @Override
        protected void onDraw(Canvas c) {
            zoom = Math.min(getWidth() / (float) b.getWidth(), getHeight() / (float) b.getHeight());
            dx = (getWidth() - b.getWidth() * zoom) / 2;
            dy = (getHeight() - b.getHeight() * zoom) / 2;
            c.save();
            c.translate(dx, dy);
            c.scale(zoom, zoom);
            c.drawBitmap(b, 0, 0, paint);
            paint.setColor(ACCENT);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(4 / zoom);
            c.drawRect(box(), paint);
            paint.setStrokeWidth(1 / zoom);
            paint.setColor(0x99b6f56a);
            for (int i = 1; i < 8; i++) {
                float d = half() * (i / 4f - 1);
                c.drawLine(x + d, y - half(), x + d, y + half(), paint);
                c.drawLine(x - half(), y + d, x + half(), y + d, paint);
            }
            c.restore();
        }

        float touchX, touchY;

        public boolean performClick() {
            super.performClick();
            return true;
        }

        public boolean onTouchEvent(MotionEvent e) {
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                getParent().requestDisallowInterceptTouchEvent(true);
                touchX = e.getX();
                touchY = e.getY();
            }
            if (e.getAction() == MotionEvent.ACTION_MOVE && zoom > 0) {
                x += (e.getX() - touchX) / zoom;
                y += (e.getY() - touchY) / zoom;
                touchX = e.getX();
                touchY = e.getY();
                limit();
                invalidate();
            }
            if (e.getAction() == MotionEvent.ACTION_UP) {
                performClick();
                getParent().requestDisallowInterceptTouchEvent(false);
            }
            return true;
        }
    }
}
