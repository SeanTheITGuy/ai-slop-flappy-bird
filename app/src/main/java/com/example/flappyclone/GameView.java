package com.example.flappyclone;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.os.Handler;
import android.os.Looper;

import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;

import java.util.ArrayList;
import java.util.List;

/**
 * Self-contained Flappy Bird-style game: physics, pipes, scoring,
 * medals, best-score persistence, sound effects, and all game states
 * (READY -> PLAYING -> GAME_OVER) rendered on a SurfaceView.
 */
public class GameView extends SurfaceView implements SurfaceHolder.Callback, Runnable {

    // ---- Tuning (in dp, converted to px on layout) ----
    private static final float BIRD_RADIUS_DP = 22f;
    // Collision circle as a fraction of birdRadius. The drawn body ellipse
    // (r=78 in a 256px bitmap drawn at 2.4*birdRadius) has radius ~0.73x
    // birdRadius, so 0.85x gave ~16% invisible padding. Match the body.
    private static final float HITBOX_RADIUS_FRACTION = 0.72f;
    private static final float GRAVITY_DP_S2 = 1800f;
    // -620 dp/s rose ~107dp (v^2/2g) — nearly the whole gap. -480 rises ~64dp.
    private static final float FLAP_VELOCITY_DP_S = -480f;
    private static final float MAX_FALL_DP_S = 900f;
    private static final float PIPE_WIDTH_DP = 72f;
    private static final float PIPE_GAP_DP = 175f;
    private static final float PIPE_SPEED_DP_S = 260f;
    private static final float PIPE_SPACING_DP = 260f;
    private static final float GROUND_HEIGHT_DP = 96f;
    private static final float BIRD_X_FRACTION = 0.30f;

    private enum State { READY, PLAYING, GAME_OVER }

    private static final class Pipe {
        float x;          // left edge, px
        float gapTop;     // top of the gap, px
        boolean scored;
        Pipe(float x, float gapTop) { this.x = x; this.gapTop = gapTop; }
    }

    private final SurfaceHolder holder;
    private Thread thread;
    private volatile boolean running;
    // 60 fps frame budget: 1_000_000_000 / 60 ns.
    private static final long FRAME_INTERVAL_NS = 16_666_667L;

    // Assets
    private Bitmap bg, ground, pipeTop, pipeBottom, medal, playBtn, panel;
    private final Bitmap[] birdFrames = new Bitmap[3];

    // Sound
    private SoundPool soundPool;
    private int sndFlap, sndPoint, sndHit, sndDie, sndSwoosh;

    // Game state
    private State state = State.READY;
    private float density = 1f;
    private float birdX, birdY, birdVelocity;
    private float groundY, groundOffset;
    private float pipeWidth, pipeGap, pipeSpeed, pipeSpacing, groundHeight, birdRadius;
    private final List<Pipe> pipes = new ArrayList<>();
    private int score, bestScore;
    private float wingTimer;
    private float gameOverTimer;
    private boolean deadOnGround;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint panelTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect srcRect = new Rect();
    private final Rect dstRect = new Rect();

    public GameView(Context context, AttributeSet attrs) {
        super(context, attrs);
        holder = getHolder();
        holder.addCallback(this);
        setFocusable(true);
        density = getResources().getDisplayMetrics().density;
        loadAssets();
        loadBestScore();
        textPaint.setColor(Color.WHITE);
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setTextAlign(Paint.Align.CENTER);
        shadowPaint.setColor(Color.argb(160, 0, 0, 0));
        shadowPaint.setTypeface(Typeface.DEFAULT_BOLD);
        shadowPaint.setTextAlign(Paint.Align.CENTER);
        // Dark text for the light game-over panel (white text was invisible on it).
        panelTextPaint.setColor(Color.rgb(60, 45, 20));
        panelTextPaint.setTypeface(Typeface.DEFAULT_BOLD);
        panelTextPaint.setTextAlign(Paint.Align.CENTER);
    }

    private void loadAssets() {
        bg = decode(R.drawable.bg);
        ground = decode(R.drawable.ground);
        pipeTop = decode(R.drawable.pipe_top);
        pipeBottom = decode(R.drawable.pipe_bottom);
        medal = decode(R.drawable.medal);
        playBtn = decode(R.drawable.btn_play);
        panel = decode(R.drawable.panel);
        birdFrames[0] = decode(R.drawable.bird_0);
        birdFrames[1] = decode(R.drawable.bird_1);
        birdFrames[2] = decode(R.drawable.bird_2);

        AudioAttributes attrs = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
        soundPool = new SoundPool.Builder().setMaxStreams(4).setAudioAttributes(attrs).build();
        sndFlap = soundPool.load(getContext(), R.raw.flap, 1);
        sndPoint = soundPool.load(getContext(), R.raw.point, 1);
        sndHit = soundPool.load(getContext(), R.raw.hit, 1);
        sndDie = soundPool.load(getContext(), R.raw.die, 1);
        sndSwoosh = soundPool.load(getContext(), R.raw.swoosh, 1);
    }

    private Bitmap decode(int resId) {
        return BitmapFactory.decodeResource(getResources(), resId);
    }

    private void loadBestScore() {
        SharedPreferences prefs = getContext().getSharedPreferences("flappy", Context.MODE_PRIVATE);
        bestScore = prefs.getInt("best", 0);
    }

    private void saveBestScore() {
        if (score > bestScore) {
            bestScore = score;
            getContext().getSharedPreferences("flappy", Context.MODE_PRIVATE)
                    .edit().putInt("best", bestScore).apply();
        }
    }

    @Override public void surfaceCreated(SurfaceHolder h) {
        running = true;
        thread = new Thread(this);
        thread.start();
    }

    @Override public void surfaceChanged(SurfaceHolder h, int f, int w, int ht) { /* handled in onSizeChanged */ }

    @Override public void surfaceDestroyed(SurfaceHolder h) {
        running = false;
        try { thread.join(); } catch (InterruptedException ignored) {}
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        birdRadius = BIRD_RADIUS_DP * density;
        pipeWidth = PIPE_WIDTH_DP * density;
        pipeGap = PIPE_GAP_DP * density;
        pipeSpeed = PIPE_SPEED_DP_S * density;
        pipeSpacing = PIPE_SPACING_DP * density;
        groundHeight = GROUND_HEIGHT_DP * density;
        groundY = h - groundHeight;
        birdX = w * BIRD_X_FRACTION;
        if (state == State.READY) birdY = h * 0.42f;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_DOWN) {
            if (state == State.READY) startGame();
            else if (state == State.PLAYING) flap();
            else if (gameOverTimer > 0.6f) restart(); // ignore taps right after death
        }
        return true;
    }

    private void startGame() {
        state = State.PLAYING;
        score = 0;
        pipes.clear();
        birdY = getHeight() * 0.42f;
        birdVelocity = 0;
        spawnPipe(getWidth() + pipeWidth);
        playSound(sndSwoosh);
        flap();
    }

    private void restart() {
        state = State.READY;
        pipes.clear();
        score = 0;
        birdVelocity = 0;
        birdY = getHeight() * 0.42f;
        deadOnGround = false;
        playSound(sndSwoosh);
    }

    private void flap() {
        birdVelocity = FLAP_VELOCITY_DP_S * density;
        playSound(sndFlap);
    }

    private void spawnPipe(float x) {
        float margin = pipeGap / 2f + birdRadius * 2f;
        float gapTop = (float) (margin + Math.random() * Math.max(1f, groundY - margin * 2f - pipeGap));
        pipes.add(new Pipe(x, gapTop));
    }

    private void die() {
        if (state != State.PLAYING) return;
        state = State.GAME_OVER;
        gameOverTimer = 0f;
        saveBestScore();
        playSound(sndHit);
        uiHandler.postDelayed(() -> playSound(sndDie), 150);
    }

    private void playSound(int id) {
        if (id != 0) soundPool.play(id, 1f, 1f, 1, 0, 1f);
    }

    @Override public void run() {
        long lastFrameNs = System.nanoTime();
        while (running) {
            long nowNs = System.nanoTime();
            float dt = Math.min(0.033f, (nowNs - lastFrameNs) / 1_000_000_000f);
            lastFrameNs = nowNs;
            update(dt);
            draw();
            // Sleep for the remainder of the 16.67ms frame budget so the
            // loop idles instead of busy-spinning at CPU speed.
            long elapsedNs = System.nanoTime() - nowNs;
            long sleepNs = FRAME_INTERVAL_NS - elapsedNs;
            if (sleepNs > 0) {
                try {
                    Thread.sleep(sleepNs / 1_000_000, (int) ((sleepNs % 1_000_000) / 1000));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
    }

    private void update(float dt) {
        wingTimer += dt;
        if (state == State.READY) {
            birdY = getHeight() * 0.42f + (float) Math.sin(wingTimer * 4f) * 10f * density;
            groundOffset = (groundOffset + pipeSpeed * 0.6f * dt) % ground.getWidth();
        } else if (state == State.PLAYING) {
            birdVelocity = Math.min(MAX_FALL_DP_S * density, birdVelocity + GRAVITY_DP_S2 * density * dt);
            birdY += birdVelocity * dt;
            groundOffset = (groundOffset + pipeSpeed * dt) % ground.getWidth();

            float dx = pipeSpeed * dt;
            for (Pipe p : pipes) p.x -= dx;
            if (!pipes.isEmpty() && pipes.get(0).x < -pipeWidth) pipes.remove(0);
            if (pipes.isEmpty() || pipes.get(pipes.size() - 1).x < getWidth() - pipeSpacing) {
                spawnPipe(pipes.isEmpty() ? getWidth() + pipeWidth : pipes.get(pipes.size() - 1).x + pipeSpacing);
            }
            // Scoring + collision
            for (Pipe p : pipes) {
                if (!p.scored && p.x + pipeWidth < birdX - birdRadius) {
                    p.scored = true; score++; playSound(sndPoint);
                }
                float hitR = birdRadius * HITBOX_RADIUS_FRACTION;
                boolean overlapX = birdX + hitR > p.x && birdX - hitR < p.x + pipeWidth;
                boolean hitTop = birdY - hitR < p.gapTop;
                boolean hitBottom = birdY + hitR > p.gapTop + pipeGap;
                if (overlapX && (hitTop || hitBottom)) { die(); break; }
            }
            if (birdY + birdRadius * HITBOX_RADIUS_FRACTION >= groundY) { birdY = groundY - birdRadius * HITBOX_RADIUS_FRACTION; die(); }
            if (birdY - birdRadius < 0) { birdY = birdRadius; birdVelocity = 0; }
        } else { // GAME_OVER
            gameOverTimer += dt;
            if (!deadOnGround && birdY + birdRadius < groundY) {
                birdVelocity = Math.min(MAX_FALL_DP_S * density, birdVelocity + GRAVITY_DP_S2 * density * dt);
                birdY += birdVelocity * dt;
                if (birdY + birdRadius >= groundY) { birdY = groundY - birdRadius; deadOnGround = true; }
            }
        }
    }

    private void draw() {
        Canvas c = holder.lockCanvas();
        if (c == null) return;
        try {
            drawBackground(c);
            drawPipes(c);
            drawGround(c);
            drawBird(c);
            switch (state) {
                case READY -> drawReady(c);
                case PLAYING -> drawScore(c);
                case GAME_OVER -> drawGameOver(c);
            }
        } finally {
            holder.unlockCanvasAndPost(c);
        }
    }

    private void drawBackground(Canvas c) {
        if (bg == null) { c.drawColor(Color.rgb(135, 206, 250)); return; }
        srcRect.set(0, 0, bg.getWidth(), bg.getHeight());
        dstRect.set(0, 0, getWidth(), getHeight());
        c.drawBitmap(bg, srcRect, dstRect, null);
    }

    private void drawGround(Canvas c) {
        if (ground == null) return;
        float tileW = ground.getWidth();
        float scale = groundHeight / ground.getHeight();
        float drawW = tileW * scale;
        float offset = (groundOffset * scale) % drawW;
        for (float x = -offset; x < getWidth(); x += drawW) {
            dstRect.set((int) x, (int) groundY, (int) (x + drawW), getHeight());
            srcRect.set(0, 0, ground.getWidth(), ground.getHeight());
            c.drawBitmap(ground, srcRect, dstRect, null);
        }
    }

    private void drawPipes(Canvas c) {
        for (Pipe p : pipes) {
            int w = (int) pipeWidth;
            // Top pipe: bitmap's cap is at its bottom, so draw full bitmap scaled to gapTop height
            dstRect.set((int) p.x, 0, (int) p.x + w, (int) p.gapTop);
            srcRect.set(0, 0, pipeTop.getWidth(), pipeTop.getHeight());
            c.drawBitmap(pipeTop, srcRect, dstRect, null);
            // Bottom pipe: cap at its top
            int bottomY = (int) (p.gapTop + pipeGap);
            dstRect.set((int) p.x, bottomY, (int) p.x + w, (int) groundY);
            srcRect.set(0, 0, pipeBottom.getWidth(), pipeBottom.getHeight());
            c.drawBitmap(pipeBottom, srcRect, dstRect, null);
        }
    }

    private void drawBird(Canvas c) {
        int frame = state == State.PLAYING && birdVelocity > 200 * density ? 1
                : (int) ((wingTimer * 8) % 3);
        Bitmap b = birdFrames[Math.max(0, Math.min(2, frame))];
        if (b == null) return;
        float size = birdRadius * 2.4f;
        float angle = state == State.PLAYING
                ? (float) Math.max(-25, Math.min(70, birdVelocity / (MAX_FALL_DP_S * density) * 70))
                : 0f;
        c.save();
        c.translate(birdX, birdY);
        c.rotate(angle);
        dstRect.set((int) -size / 2, (int) -size / 2, (int) size / 2, (int) size / 2);
        srcRect.set(0, 0, b.getWidth(), b.getHeight());
        c.drawBitmap(b, srcRect, dstRect, null);
        c.restore();
    }

    private void drawText(Canvas c, String text, float x, float y, float sizePx, boolean shadow) {
        drawText(c, text, x, y, sizePx, shadow, false);
    }

    private void drawText(Canvas c, String text, float x, float y, float sizePx, boolean shadow, boolean panel) {
        Paint p = shadow ? shadowPaint : (panel ? panelTextPaint : textPaint);
        p.setTextSize(sizePx);
        if (shadow) c.drawText(text, x, y + sizePx * 0.08f, p);
        else c.drawText(text, x, y, p);
    }

    private void drawScore(Canvas c) {
        float size = 72 * density;
        drawText(c, String.valueOf(score), getWidth() / 2f, 130 * density, size, true);
        drawText(c, String.valueOf(score), getWidth() / 2f, 130 * density, size, false);
    }

    private void drawReady(Canvas c) {
        float size = 64 * density;
        drawText(c, "FLAPPY", getWidth() / 2f, 220 * density, size, true);
        drawText(c, "FLAPPY", getWidth() / 2f, 220 * density, size, false);
        drawText(c, "Tap to flap!", getWidth() / 2f, 300 * density, 40 * density, true);
        drawText(c, "Tap to flap!", getWidth() / 2f, 300 * density, 40 * density, false);
        if (playBtn != null) {
            float w = 220 * density, h = w / 2f;
            dstRect.set((int) (getWidth() / 2f - w / 2), (int) (getHeight() * 0.62f), (int) (getWidth() / 2f + w / 2), (int) (getHeight() * 0.62f + h));
            srcRect.set(0, 0, playBtn.getWidth(), playBtn.getHeight());
            c.drawBitmap(playBtn, srcRect, dstRect, null);
        }
        if (bestScore > 0) {
            drawText(c, "Best: " + bestScore, getWidth() / 2f, getHeight() * 0.62f + 110 * density, 36 * density, true);
            drawText(c, "Best: " + bestScore, getWidth() / 2f, getHeight() * 0.62f + 110 * density, 36 * density, false);
        }
    }

    private void drawGameOver(Canvas c) {
        if (gameOverTimer < 0.4f) return; // brief pause before panel
        float pw = Math.min(getWidth() * 0.85f, 520 * density);
        float ph = pw * 0.7f;
        float px = (getWidth() - pw) / 2f, py = getHeight() * 0.28f;
        if (panel != null) {
            dstRect.set((int) px, (int) py, (int) (px + pw), (int) (py + ph));
            srcRect.set(0, 0, panel.getWidth(), panel.getHeight());
            c.drawBitmap(panel, srcRect, dstRect, null);
        }
        drawText(c, "GAME OVER", getWidth() / 2f, py + 90 * density, 56 * density, true);
        drawText(c, "GAME OVER", getWidth() / 2f, py + 90 * density, 56 * density, false, true);
        if (medal != null && score >= 10) {
            float ms = 90 * density;
            dstRect.set((int) (px + 40 * density), (int) (py + 130 * density), (int) (px + 40 * density + ms), (int) (py + 130 * density + ms));
            srcRect.set(0, 0, medal.getWidth(), medal.getHeight());
            c.drawBitmap(medal, srcRect, dstRect, null);
        }
        drawText(c, "Score", px + pw * 0.62f, py + 150 * density, 32 * density, true);
        drawText(c, "Score", px + pw * 0.62f, py + 150 * density, 32 * density, false, true);
        drawText(c, String.valueOf(score), px + pw * 0.62f, py + 205 * density, 52 * density, true);
        drawText(c, String.valueOf(score), px + pw * 0.62f, py + 205 * density, 52 * density, false, true);
        drawText(c, "Best", px + pw * 0.62f, py + 260 * density, 32 * density, true);
        drawText(c, "Best", px + pw * 0.62f, py + 260 * density, 32 * density, false, true);
        drawText(c, String.valueOf(bestScore), px + pw * 0.62f, py + 315 * density, 52 * density, true);
        drawText(c, String.valueOf(bestScore), px + pw * 0.62f, py + 315 * density, 52 * density, false, true);
        drawText(c, "Tap to play again", getWidth() / 2f, py + ph + 70 * density, 36 * density, true);
        drawText(c, "Tap to play again", getWidth() / 2f, py + ph + 70 * density, 36 * density, false);
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (soundPool != null) soundPool.release();
    }
}
