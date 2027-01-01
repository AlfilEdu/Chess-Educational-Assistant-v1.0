package dev.alfil;

import static dev.alfil.Position.*;
import static dev.alfil.Ui.*;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.graphics.*;
import android.hardware.display.*;
import android.media.*;
import android.media.projection.*;
import android.os.*;
import android.view.*;
import android.widget.*;

import java.io.*;
import java.lang.ref.WeakReference;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.concurrent.*;

/** User-initiated projection. The virtual display has a surface only for a requested scan. */
public final class LensService extends Service {
    static final String STOP = "dev.alfil.STOP", CHANNEL = "lente";
    static volatile boolean active;
    private static WeakReference<LensService> current = new WeakReference<>(null);
    private static Vision.Result review;

    static Vision.Result take() {
        Vision.Result r = review;
        review = null;
        return r;
    }

    static void setFollow(boolean on) {
        LensService s = current.get();
        if (s != null) s.follow(on);
    }

    static void settingsChanged() {
        LensService running = current.get();
        if (running != null && running.alive) {
            running.cfg = new Settings(running);
            if (!running.reading && running.last != null) running.analyze();
        }
    }

    static WeakReference<LensPage> page = new WeakReference<>(null);

    static void notifyPage() {
        LensPage ui = page.get();
        if (ui != null && ui.a.foreground && ui.a.page == MainActivity.LENS && ui.a.editor == null)
            ui.a.post(
                    () -> {
                        if (ui.a.foreground
                                && ui.a.page == MainActivity.LENS
                                && ui.a.editor == null) ui.a.redraw();
                    });
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private MediaProjection projection;
    private VirtualDisplay display;
    private ImageReader capture;
    private WindowManager wm;
    private WindowManager.LayoutParams barParams;
    private LinearLayout bar, infoBox;
    private TextView summary, sub, color;
    private ImageView auto;
    private Draw arrows;
    private int width, height, sw, sh;
    private boolean reading, alive, follow, expanded;
    private int orientation, sideChoice;
    private Ui u;
    private Settings cfg;
    private Engine engine;
    private Vision.Result last;
    private Vision.Calibration calibration = new Vision.Calibration();
    private Engine.Analysis analysis;
    private final Runnable repeat =
            () -> {
                if (alive && follow) read();
            };
    private final Runnable timeout =
            () -> {
                if (!reading || !alive) return;
                closeFrame();
                reading = false;
                message("No llegó la imagen", "Vuelve a tocar el escáner");
                again();
            };
    private final MediaProjection.Callback projectionCb =
            new MediaProjection.Callback() {
                @Override
                public void onStop() {
                    stopSelf();
                }
            };
    private final BroadcastReceiver screen =
            new BroadcastReceiver() {
                public void onReceive(Context ctx, Intent i) {
                    if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) stopSelf();
                }
            };

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        u = new Ui(this);
        wm = getSystemService(WindowManager.class);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (alive) return START_NOT_STICKY;
        try {
            cfg = new Settings(this);
            foreground();
            MediaProjectionManager manager = getSystemService(MediaProjectionManager.class);
            projection =
                    manager.getMediaProjection(
                            intent.getIntExtra("result", Activity.RESULT_CANCELED),
                            intent.getParcelableExtra("token"));
            if (projection == null || !android.provider.Settings.canDrawOverlays(this)) {
                stopSelf();
                return START_NOT_STICKY;
            }
            projection.registerCallback(projectionCb, main);
            dimensions();
            display =
                    projection.createVirtualDisplay(
                            "Alfil · Lente",
                            sw,
                            sh,
                            getResources().getDisplayMetrics().densityDpi,
                            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                            null,
                            null,
                            main);
            engine = new Engine(this);
            alive = active = true;
            current = new WeakReference<>(this);
            registerReceiver(screen, new IntentFilter(Intent.ACTION_SCREEN_OFF));
            overlay();
            follow(cfg.follow);
            notifyPage();
        } catch (Exception e) {
            android.util.Log.w("Alfil", "Lente no disponible", e);
            u.toast("No se pudo iniciar la lente. Comprueba los permisos.");
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    void foreground() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(
                new NotificationChannel(
                        CHANNEL, "Lente de entrenamiento", NotificationManager.IMPORTANCE_LOW));
        PendingIntent end =
                PendingIntent.getService(
                        this,
                        701,
                        new Intent(this, LensService.class).setAction(STOP),
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent open =
                PendingIntent.getActivity(
                        this,
                        702,
                        new Intent(this, MainActivity.class)
                                .addFlags(
                                        Intent.FLAG_ACTIVITY_NEW_TASK
                                                | Intent.FLAG_ACTIVITY_SINGLE_TOP),
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n =
                new Notification.Builder(this, CHANNEL)
                        .setSmallIcon(R.drawable.logo)
                        .setColor(ACCENT)
                        .setContentTitle("Lente de Alfil activa")
                        .setContentText("Lectura de pantalla en este dispositivo")
                        .setOngoing(true)
                        .setContentIntent(open)
                        .setCategory(Notification.CATEGORY_SERVICE)
                        .addAction(
                                new Notification.Action.Builder(
                                                android.graphics.drawable.Icon.createWithResource(
                                                        this, R.drawable.ic_x),
                                                "Detener",
                                                end)
                                        .build())
                        .build();
        if (Build.VERSION.SDK_INT >= 29)
            startForeground(745, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        else startForeground(745, n);
    }

    void dimensions() {
        if (Build.VERSION.SDK_INT >= 30) {
            Rect bounds = wm.getMaximumWindowMetrics().getBounds();
            width = bounds.width();
            height = bounds.height();
        } else {
            Point size = new Point();
            wm.getDefaultDisplay().getRealSize(size);
            width = size.x;
            height = size.y;
        }
        float scale = Math.min(1f, 1600f / Math.max(width, height));
        sw = Math.round(width * scale);
        sh = Math.round(height * scale);
    }

    WindowManager.LayoutParams params(int w, int h, boolean passive) {
        int flags =
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL;
        if (passive)
            flags |=
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
        WindowManager.LayoutParams p =
                new WindowManager.LayoutParams(
                        w,
                        h,
                        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                        flags,
                        PixelFormat.TRANSLUCENT);
        if (passive) {
            p.alpha = .77f;
            if (Build.VERSION.SDK_INT >= 30) p.setFitInsetsTypes(0);
            if (Build.VERSION.SDK_INT >= 28)
                p.layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        p.gravity = Gravity.TOP | Gravity.LEFT;
        return p;
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    void overlay() {
        arrows = new Draw();
        arrows.setVisibility(View.GONE);
        wm.addView(arrows, params(MATCH, MATCH, true));
        bar = u.row();
        bar.setBackground(u.shape(0xff15201a, 20, 0xff4d654f));
        bar.setElevation(u.dp(6));
        u.pad(bar, 2, 5, 6, 5);
        barParams = params(Math.min(width - u.dp(8), u.dp(370)), WRAP, false);
        barParams.x = (width - barParams.width) / 2;
        barParams.y = u.dp(12);
        ImageView drag = u.add(bar, u.icon(R.drawable.ic_grip_vertical, SUB), 24, 37);
        drag.setContentDescription("Mover barra");
        drag.setOnClickListener(
                v -> {
                    barParams.y =
                            barParams.y < height / 2
                                    ? Math.max(0, height - bar.getHeight() - u.dp(100))
                                    : u.dp(12);
                    if (bar.isAttachedToWindow()) wm.updateViewLayout(bar, barParams);
                });
        drag.setOnTouchListener(
                new View.OnTouchListener() {
                    float x, y;
                    int left, top;

                    public boolean onTouch(View v, MotionEvent e) {
                        if (e.getAction() == MotionEvent.ACTION_DOWN) {
                            x = e.getRawX();
                            y = e.getRawY();
                            left = barParams.x;
                            top = barParams.y;
                            return true;
                        }
                        if (e.getAction() == MotionEvent.ACTION_MOVE) {
                            barParams.x =
                                    Math.max(
                                            0,
                                            Math.min(
                                                    width - bar.getWidth(),
                                                    left + Math.round(e.getRawX() - x)));
                            barParams.y =
                                    Math.max(
                                            0,
                                            Math.min(
                                                    height - bar.getHeight() - u.dp(32),
                                                    top + Math.round(e.getRawY() - y)));
                            if (bar.isAttachedToWindow()) wm.updateViewLayout(bar, barParams);
                            return true;
                        }
                        if (e.getAction() == MotionEvent.ACTION_UP
                                && Math.hypot(e.getRawX() - x, e.getRawY() - y) < u.dp(5))
                            v.performClick();
                        return true;
                    }
                });
        u.add(
                bar,
                u.action(
                        R.drawable.ic_scan_line,
                        "Leer tablero",
                        ON,
                        ACCENT,
                        40,
                        22,
                        () -> {
                            sideChoice = 0;
                            read();
                        }),
                40,
                40);
        u.space(bar, 7);
        infoBox = u.flex(bar, u.col(), WRAP);
        summary = u.add(infoBox, u.line("Toca el escáner", 13, INK, 800), MATCH, 22);
        sub = u.add(infoBox, u.line("Práctica y estudio", 10.5f, SUB, 600), MATCH, 17);
        infoBox.setOnClickListener(
                v -> {
                    if (last == null) read();
                    else if (!last.valid() || last.uncertain.length > 0) review();
                    else expand();
                });
        infoBox.setOnLongClickListener(
                v -> {
                    if (last != null) review();
                    return true;
                });
        color = u.add(bar, u.center("B", 14, ON, 800), 33, 36);
        color.setBackground(u.tap(INK, 11, 0));
        color.setContentDescription("Cambiar turno");
        color.setOnClickListener(v -> changeSide());
        u.add(
                bar,
                u.action(R.drawable.ic_repeat_2, "Girar orientación", INK, 0, 36, 19, this::flip),
                36,
                38);
        auto =
                u.add(
                        bar,
                        u.action(
                                R.drawable.ic_play,
                                "Seguir tablero",
                                ACCENT,
                                0,
                                36,
                                18,
                                () -> follow(!follow)),
                        36,
                        38);
        u.add(
                bar,
                u.action(R.drawable.ic_x, "Cerrar lente", SUB, 0, 36, 20, this::stopSelf),
                36,
                38);
        wm.addView(bar, barParams);
    }

    void expand() {
        expanded = !expanded;
        if (!expanded) sub.setSingleLine();
        else {
            sub.setSingleLine(false);
            sub.setMaxLines(6);
        }
        sub.getLayoutParams().height = expanded ? WRAP : u.dp(17);
        sub.requestLayout();
        if (analysis != null && last != null) showResult(analysis);
    }

    void follow(boolean value) {
        follow = value;
        main.removeCallbacks(repeat);
        if (auto != null) {
            auto.setImageResource(value ? R.drawable.ic_pause : R.drawable.ic_play);
            auto.setContentDescription(value ? "Pausar seguimiento" : "Seguir tablero");
            auto.setTooltipText(value ? "Pausar seguimiento" : "Seguir tablero");
        }
        if (value) main.postDelayed(repeat, 1100);
    }

    void again() {
        main.removeCallbacks(repeat);
        if (follow && alive) main.postDelayed(repeat, 1800);
    }

    void message(String text, String caption) {
        if (summary != null) {
            summary.setText(text);
            sub.setText(caption);
        }
    }

    void showTurn() {
        int side = last == null ? (sideChoice == 0 ? 1 : sideChoice) : last.pos.side;
        color.setText(side == 1 ? "B" : "N");
        color.setTextColor(side == 1 ? ON : INK);
        color.setBackground(u.tap(side == 1 ? INK : 0xff36413b, 11, 0));
        color.setContentDescription(
                side == 1 ? "Juegan blancas. Cambiar turno" : "Juegan negras. Cambiar turno");
    }

    void changeSide() {
        if (reading) return;
        if (last == null) sideChoice = sideChoice == 0 ? -1 : -sideChoice;
        else {
            Position p = last.pos;
            p.side = -p.side;
            p.ep = -1;
            sideChoice = p.side;
            analyze();
        }
        showTurn();
    }

    void flip() {
        if (reading) return;
        orientation = last == null ? (orientation < 0 ? 1 : -1) : (last.flipped ? 1 : -1);
        last = null;
        analysis = null;
        engine.cancel();
        sideChoice = 0;
        read();
    }

    void read() {
        if (!alive || reading || projection == null) return;
        main.removeCallbacks(repeat);
        reading = true;
        arrows.setVisibility(View.GONE);
        if (!follow || last == null) message("Leyendo…", "Mantén el tablero visible");
        main.postDelayed(
                () -> {
                    if (!alive || !reading) return;
                    try {
                        capture = ImageReader.newInstance(sw, sh, PixelFormat.RGBA_8888, 2);
                        capture.setOnImageAvailableListener(this::frame, main);
                        display.setSurface(capture.getSurface());
                        main.postDelayed(timeout, 3700);
                    } catch (RuntimeException e) {
                        reading = false;
                        closeFrame();
                        message("Sin captura", "Reinicia la lente");
                        follow(false);
                    }
                },
                95);
    }

    private void frame(ImageReader reader) {
        if (capture != reader || !alive || !reading) return;
        Bitmap picture = null;
        try (Image image = reader.acquireLatestImage()) {
            if (image == null) return;
            Image.Plane plane = image.getPlanes()[0];
            ByteBuffer pixels = plane.getBuffer();
            int padded = plane.getRowStride() / plane.getPixelStride();
            Bitmap temp = Bitmap.createBitmap(padded, sh, Bitmap.Config.ARGB_8888);
            temp.copyPixelsFromBuffer(pixels);
            picture = padded == sw ? temp : Bitmap.createBitmap(temp, 0, 0, sw, sh);
            if (temp != picture) temp.recycle();
        } catch (Exception | OutOfMemoryError e) {
            if (picture != null) picture.recycle();
            message("Imagen no válida", "Prueba otra vez");
            closeFrame();
            reading = false;
            again();
            return;
        }
        closeFrame();
        Bitmap b = picture;
        Vision.Result prev = last;
        int orient = orientation;
        int turn = prev == null ? sideChoice : 0;
        worker.execute(
                () -> {
                    try {
                        Vision.Result found =
                                Vision.analyze(
                                        getApplicationContext(),
                                        b,
                                        null,
                                        orient,
                                        turn,
                                        prev == null ? null : prev.pos,
                                        calibration);
                        main.post(
                                () -> {
                                    if (!alive) return;
                                    reading = false;
                                    if (found == null) {
                                        last = null;
                                        engine.cancel();
                                        analysis = null;
                                        message("Sin tablero", "Muestra las 64 casillas");
                                        again();
                                        return;
                                    }
                                    boolean same =
                                            prev != null
                                                    && found.pos.fen().equals(prev.pos.fen())
                                                    && found.flipped == prev.flipped;
                                    last = found;
                                    showTurn();
                                    if (same
                                            && analysis != null
                                            && analysis.top() != null
                                            && found.valid()) showResult(analysis);
                                    else analyze();
                                    again();
                                });
                    } catch (Exception | OutOfMemoryError e) {
                        main.post(
                                () -> {
                                    if (alive) {
                                        reading = false;
                                        message("No se pudo leer", "Prueba una captura");
                                        follow(false);
                                    }
                                });
                    } finally {
                        b.recycle();
                    }
                });
    }

    void closeFrame() {
        main.removeCallbacks(timeout);
        if (display != null)
            try {
                display.setSurface(null);
            } catch (RuntimeException ignored) {
            }
        if (capture != null) {
            capture.setOnImageAvailableListener(null, null);
            capture.close();
            capture = null;
        }
    }

    void analyze() {
        engine.cancel();
        arrows.setVisibility(View.GONE);
        analysis = null;
        if (last == null) return;
        showTurn();
        if (!last.valid()) {
            message("Revisar tablero", "Toca para corregir");
            return;
        }
        Game game = new Game(last.pos);
        List<Integer> legal = last.pos.legal();
        String outcome = game.now.outcome(legal);
        if (outcome != null) {
            message(outcome, "Mantén para abrir");
            return;
        }
        cfg = new Settings(this);
        Engine.Params p = new Engine.Params(cfg);
        p.lines = Math.min(p.lines, legal.size());
        message("Analizando…", last.pos.who());
        engine.analyze(
                game.root,
                p,
                result -> {
                    if (!alive || last == null) return;
                    analysis = result;
                    if (result.error != null) {
                        message("Motor detenido", "Reinicia la lente");
                        return;
                    }
                    if (!reading && result.top() != null) showResult(result);
                });
    }

    void showResult(Engine.Analysis result) {
        if (result == null || last == null || result.top() == null) return;
        Engine.Line l = result.top();
        List<Integer> legal = last.pos.legal();
        if (!legal.contains(l.move())) return;
        StringBuilder extra = new StringBuilder();
        if (last.uncertain.length > 0) extra.append("Revisar · ");
        extra.append(l.label()).append(" · P").append(l.depth);
        if (last.calibrated) extra.append(" · ✓");
        if (expanded)
            for (int i = 1; i < result.lines.length; i++) {
                Engine.Line o = result.lines[i];
                if (o != null && legal.contains(o.move()))
                    extra.append("\n")
                            .append(i + 1)
                            .append(". ")
                            .append(last.text(o.move(), cfg.spanish))
                            .append("  ")
                            .append(o.label());
            }
        message(last.text(l.move(), cfg.spanish), extra.toString());
        arrows.setVisibility(cfg.arrows == 0 ? View.GONE : View.VISIBLE);
        arrows.invalidate();
    }

    void review() {
        if (last == null) return;
        review = last;
        try {
            startActivity(
                    new Intent(this, MainActivity.class)
                            .setAction("dev.alfil.REVIEW_CAPTURE")
                            .addFlags(
                                    Intent.FLAG_ACTIVITY_NEW_TASK
                                            | Intent.FLAG_ACTIVITY_SINGLE_TOP
                                            | Intent.FLAG_ACTIVITY_CLEAR_TOP));
            stopSelf();
        } catch (Exception e) {
            u.toast("Abre la captura desde Alfil.");
        }
    }

    final class Draw extends View {
        final int[] origin = new int[2];
        final BoardView.ArrowLayer layer = new BoardView.ArrowLayer();
        final int[][] arrays = {{}, new int[1], new int[2], new int[3], new int[4], new int[5]};

        Draw() {
            super(LensService.this);
        }

        protected void onDraw(Canvas c) {
            if (last == null || analysis == null || analysis.top() == null) return;
            getLocationOnScreen(origin);
            float sx = width / (float) last.width, sy = height / (float) last.height;
            float x = last.x * sx - origin[0],
                    y = last.y * sy - origin[1],
                    cell = last.side * sx / 8;
            int count = Math.min(cfg.arrows, analysis.lines.length);
            int[] shown = arrays[count];
            java.util.Arrays.fill(shown, 0);
            for (int i = 0; i < count; i++)
                if (analysis.lines[i] != null) shown[i] = analysis.lines[i].move();
            layer.draw(c, x, y, cell, last.flipped, shown);
        }
    }

    @Override
    public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        if (!alive) return;
        if (getResources().getDisplayMetrics().widthPixels != width) {
            u.toast("Vuelve a activar la lente para la nueva orientación.");
            stopSelf();
        }
    }

    @Override
    public void onDestroy() {
        active = alive = false;
        current.clear();
        notifyPage();
        main.removeCallbacksAndMessages(null);
        if (engine != null) engine.close();
        worker.shutdownNow();
        closeFrame();
        if (display != null) display.release();
        if (projection != null) {
            projection.unregisterCallback(projectionCb);
            projection.stop();
        }
        if (wm != null) {
            if (arrows != null && arrows.isAttachedToWindow()) wm.removeViewImmediate(arrows);
            if (bar != null && bar.isAttachedToWindow()) wm.removeViewImmediate(bar);
        }
        try {
            unregisterReceiver(screen);
        } catch (IllegalArgumentException ignored) {
        }
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
}
