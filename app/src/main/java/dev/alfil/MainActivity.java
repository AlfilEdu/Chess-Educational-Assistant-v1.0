package dev.alfil;

import static dev.alfil.Ui.*;

import android.app.*;
import android.content.*;
import android.content.res.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;

public final class MainActivity extends Activity {
    static final int BOARD = 0, LENS = 1, PRACTICE = 2, LIBRARY = 3;
    Ui u;
    Settings cfg;
    Engine engine;
    StudyData data = new StudyData();
    Game game = new Game(Position.start());
    Arena arena;
    Practice practice;
    Library library;
    LensPage lens;
    Options options;
    Editor editor;
    Review report;
    final Handler main = new Handler(Looper.getMainLooper());
    final ExecutorService io = Executors.newSingleThreadExecutor();
    final ExecutorService files = Executors.newSingleThreadExecutor();
    LinearLayout root, nav;
    FrameLayout stage;
    int page = 0, contentHeight;
    boolean flipped, enabled, foreground;
    final int[] navItems = {
        R.drawable.ic_grid_2x2,
        R.drawable.ic_scan_line,
        R.drawable.ic_target,
        R.drawable.ic_book_marked
    };
    final String[] navNames = {"Análisis", "Lente", "Entrenar", "Partidas"};

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        u = new Ui(this);
        cfg = new Settings(this);
        engine = new Engine(this);
        enabled = cfg.autoAnalysis;
        flipped = cfg.pref.getBoolean("flipped", false);
        arena = new Arena(this);
        practice = new Practice(this);
        library = new Library(this);
        lens = new LensPage(this);
        options = new Options(this);
        library.resume();
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(0xff141a17);
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        if (Build.VERSION.SDK_INT >= 33)
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, this::back);
        root = u.col();
        root.setBackgroundColor(BG);
        stage = u.grow(root, new FrameLayout(this));
        nav = u.add(root, u.row(), MATCH, 64);
        nav.setBackgroundColor(0xff141a17);
        nav.setGravity(Gravity.CENTER);
        if (Build.VERSION.SDK_INT >= 30)
            root.setOnApplyWindowInsetsListener(
                    (v, ins) -> {
                        Insets bar =
                                ins.getInsets(
                                        WindowInsets.Type.systemBars()
                                                | WindowInsets.Type.displayCutout()
                                                | WindowInsets.Type.ime());
                        v.setPadding(bar.left, bar.top, bar.right, bar.bottom);
                        return ins;
                    });
        setContentView(root);
        stage.post(
                () -> {
                    if (isFinishing()) return;
                    contentHeight = (int) (stage.getHeight() / u.density);
                    go(BOARD);
                    if (saved == null) handleIntent(getIntent());
                });
        files.execute(
                () -> {
                    try {
                        data.load(getApplicationContext());
                        main.post(
                                () -> {
                                    if (page == BOARD && arena.turn != null) {
                                        if (practice.mode >= Practice.PUZZLE) arena.refresh(false);
                                        else arena.updateTitle();
                                    } else if (page == PRACTICE) redraw();
                                });
                    } catch (Exception e) {
                        main.post(() -> u.toast("No se pudo abrir la colección de entrenamiento."));
                    }
                });
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    void handleIntent(Intent intent) {
        if (intent == null) return;
        if ("dev.alfil.REVIEW_CAPTURE".equals(intent.getAction())) {
            lens.receive();
            return;
        }
        if (Intent.ACTION_SEND.equals(intent.getAction())
                || Intent.ACTION_VIEW.equals(intent.getAction())) library.shared(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        foreground = true;
        if (lens != null) lens.resume();
        if (arena != null
                && arena.board != null
                && page == BOARD
                && editor == null
                && report == null) arena.analyze();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (library != null) library.persist();
    }

    @Override
    protected void onStop() {
        super.onStop();
        foreground = false;
        if (report != null) report.pause();
        arena.stop();
        engine.close();
        engine = new Engine(this);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        engine.close();
        io.shutdownNow();
        files.shutdown();
        main.removeCallbacksAndMessages(null);
    }

    @Override
    public void onConfigurationChanged(Configuration changed) {
        super.onConfigurationChanged(changed);
        // The first posted Runnable can run before the new display insets and size arrive.
        stage.getViewTreeObserver()
                .addOnPreDrawListener(
                        new ViewTreeObserver.OnPreDrawListener() {
                            @Override
                            public boolean onPreDraw() {
                                stage.getViewTreeObserver().removeOnPreDrawListener(this);
                                if (isDestroyed() || isFinishing()) return true;
                                contentHeight = (int) (stage.getHeight() / u.density);
                                redraw();
                                return false;
                            }
                        });
        stage.requestLayout();
    }

    // API 33+ is handled by the platform OnBackInvokedDispatcher registered in onCreate.
    @android.annotation.SuppressLint("GestureBackNavigation")
    @Override
    public void onBackPressed() {
        back();
    }

    void back() {
        if (editor != null) {
            editor.cancel();
            return;
        }
        if (report != null) {
            report.leave();
            return;
        }
        if (page != BOARD) {
            go(BOARD);
            return;
        }
        if (practice.mode != 0) {
            practice.exit();
            return;
        }
        moveTaskToBack(true);
    }

    void go(int id) {
        if (report != null) report.abort();
        editor = null;
        report = null;
        page = id;
        redraw();
    }

    void redraw() {
        if (stage == null || isDestroyed()) return;
        arena.stop();
        nav.removeAllViews();
        stage.removeAllViews();
        boolean full = editor != null || report != null;
        nav.setVisibility(full ? View.GONE : View.VISIBLE);
        for (int i = 0; i < 4; i++) {
            int at = i, color = idColor(i);
            LinearLayout tab = u.flex(nav, u.col(), MATCH);
            tab.setGravity(Gravity.CENTER);
            tab.setOnClickListener(v -> go(at));
            tab.setBackground(u.tap(0, 16, 0));
            tab.setFocusable(true);
            tab.setSelected(page == i);
            tab.setContentDescription(navNames[i]);
            ImageView mark = u.icon(navItems[i], color);
            u.pad(mark, 15, 5, 15, 5);
            u.add(tab, mark, 52, 32);
            if (i == page) mark.setBackground(u.shape(MOSS, 17));
            u.space(tab, 3);
            u.add(tab, u.center(navNames[i], 11.5f, color, i == page ? 800 : 600), MATCH, 17);
        }
        if (editor != null) editor.render();
        else if (report != null) report.render();
        else if (page == BOARD) arena.render();
        else if (page == LENS) lens.render();
        else if (page == PRACTICE) practice.render();
        else library.render();
    }

    int idColor(int i) {
        return page == i ? ACCENT : SUB;
    }

    int availableHeight() {
        int usable = root.getHeight() - root.getPaddingTop() - root.getPaddingBottom();
        return usable > 0 ? (int) (usable / u.density) - 64 : contentHeight;
    }

    int pageWidth() {
        return Math.min(510, (int) (stage.getWidth() / u.density));
    }

    LinearLayout page(int padding) {
        LinearLayout p = u.col();
        u.pad(p, padding, 0, padding, 14);
        ScrollView sc = u.scroll(p);
        sc.setFillViewport(true);
        stage.addView(
                sc,
                new FrameLayout.LayoutParams(
                        Math.min(stage.getWidth(), u.dp(510)), MATCH, Gravity.CENTER_HORIZONTAL));
        return p;
    }

    LinearLayout heading(LinearLayout parent, String title, int icon, String label, Runnable cb) {
        LinearLayout h = u.add(parent, u.row(), MATCH, 68);
        u.flex(h, u.line(title, 26, INK, 800), MATCH);
        if (icon != 0) u.add(h, u.action(icon, label, INK, SOFT, 42, 22, cb), 42, 42);
        return h;
    }

    void open(Game incoming, boolean flip) {
        library.beforeReplace();
        game = incoming;
        flipped = flip;
        practice.clear();
        enabled = cfg.autoAnalysis;
        go(BOARD);
        library.persist();
    }

    void newGame() {
        open(new Game(Position.start()), false);
    }

    void positionEditor(Position source, int[] uncertain, boolean flip) {
        editor = new Editor(this, source, uncertain, flip);
        redraw();
    }

    void review() {
        if (game.root.children.isEmpty()) {
            u.toast("Juega o importa una partida para revisarla.");
            return;
        }
        report = new Review(this);
        redraw();
        report.start();
    }

    void options() {
        options.show(false);
    }

    void moveTo(Game.Node node) {
        game.go(node);
        arena.refresh(false);
        library.persist();
    }

    void flip() {
        flipped = !flipped;
        cfg.pref.edit().putBoolean("flipped", flipped).apply();
        arena.board.flipped = flipped;
        arena.board.invalidate();
        arena.updateGauge();
    }

    void callback(int requestCode, int resultCode, Intent data) {
        if (requestCode >= 600) lens.result(requestCode, resultCode, data);
        else library.result(requestCode, resultCode, data);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        callback(requestCode, resultCode, data);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == 601) lens.start();
    }

    void post(Runnable r) {
        main.post(
                () -> {
                    if (!isDestroyed() && !isFinishing()) r.run();
                });
    }

    <T> void background(Callable<T> work, Consumer<T> success) {
        io.execute(
                () -> {
                    try {
                        T value = work.call();
                        post(() -> success.accept(value));
                    } catch (Exception e) {
                        String msg =
                                e instanceof IllegalArgumentException
                                        ? e.getMessage()
                                        : "No se pudo completar la operación. Inténtalo de nuevo.";
                        post(() -> u.alert("No se pudo abrir", msg));
                    }
                });
    }
}
