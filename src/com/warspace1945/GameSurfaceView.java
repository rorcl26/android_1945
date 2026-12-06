package com.warspace1945;

import android.content.Context;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;

/**
 * 60 FPS Android SurfaceView 遊戲迴圈與單手觸控事件轉發器。
 */
public final class GameSurfaceView extends SurfaceView implements SurfaceHolder.Callback, Runnable {
    private final GameEngine engine;
    private final GameRenderer renderer;
    private final SoundEngine soundEngine;
    private final Object engineLock = new Object();

    private volatile boolean running = false;
    private volatile boolean surfaceReady = false;
    private Thread loopThread;

    private int viewW = 1;
    private int viewH = 1;
    private float scale = 1f;
    private float offsetX = 0f;
    private float offsetY = 0f;

    public GameSurfaceView(Context context) {
        super(context);
        getHolder().addCallback(this);
        setFocusable(true);
        setKeepScreenOn(true);

        this.engine = new GameEngine();
        this.renderer = new GameRenderer(context);
        this.soundEngine = new SoundEngine();
        this.engine.soundSink = this.soundEngine;
        this.engine.bgmController = this.soundEngine;
    }

    private void recomputeViewport(int w, int h) {
        viewW = Math.max(1, w);
        viewH = Math.max(1, h);
        float sx = viewW / GameConfig.WORLD_WIDTH;
        float sy = viewH / GameConfig.WORLD_HEIGHT;
        scale = Math.min(sx, sy);
        offsetX = (viewW - GameConfig.WORLD_WIDTH * scale) * 0.5f;
        offsetY = (viewH - GameConfig.WORLD_HEIGHT * scale) * 0.5f;
    }

    private float toWorldX(float sx) {
        return (sx - offsetX) / Math.max(0.0001f, scale);
    }

    private float toWorldY(float sy) {
        return (sy - offsetY) / Math.max(0.0001f, scale);
    }

    public void onResumeGame() {
        soundEngine.start();
        if (surfaceReady && !running) {
            startLoop();
        }
    }

    public void onPauseGame() {
        synchronized (engineLock) {
            if (engine.state == GameConfig.STATE_PLAYING || engine.state == GameConfig.STATE_BOSS_WARNING) {
                engine.togglePause();
            }
        }
        stopLoop();
        soundEngine.stop();
    }

    public boolean handleBackPress() {
        synchronized (engineLock) {
            if (engine.state == GameConfig.STATE_PLAYING || engine.state == GameConfig.STATE_BOSS_WARNING) {
                engine.togglePause();
                return true;
            }
            if (engine.state == GameConfig.STATE_PAUSED) {
                engine.togglePause();
                return true;
            }
            if (engine.state == GameConfig.STATE_GAME_OVER || engine.state == GameConfig.STATE_VICTORY) {
                engine.returnToHangar();
                return true;
            }
        }
        return false;
    }

    private void startLoop() {
        running = true;
        loopThread = new Thread(this, "WarSpaceLoop");
        loopThread.start();
    }

    private void stopLoop() {
        running = false;
        if (loopThread != null) {
            try {
                loopThread.join(400);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            loopThread = null;
        }
    }

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        surfaceReady = true;
        recomputeViewport(getWidth(), getHeight());
        soundEngine.start();
        if (!running) {
            startLoop();
        }
    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
        recomputeViewport(width, height);
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        surfaceReady = false;
        stopLoop();
        synchronized (engineLock) {
            renderer.release();
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        int idx = event.getActionIndex();
        long now = SystemClock.uptimeMillis();

        synchronized (engineLock) {
            switch (action) {
                case MotionEvent.ACTION_DOWN:
                case MotionEvent.ACTION_POINTER_DOWN: {
                    int pid = event.getPointerId(idx);
                    engine.onTouchDown(pid, toWorldX(event.getX(idx)), toWorldY(event.getY(idx)), now);
                    break;
                }
                case MotionEvent.ACTION_MOVE: {
                    int count = event.getPointerCount();
                    for (int i = 0; i < count; i++) {
                        int pid = event.getPointerId(i);
                        engine.onTouchMove(pid, toWorldX(event.getX(i)), toWorldY(event.getY(i)));
                    }
                    break;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_POINTER_UP:
                case MotionEvent.ACTION_CANCEL: {
                    int pid = event.getPointerId(idx);
                    engine.onTouchUp(pid);
                    break;
                }
                default:
                    break;
            }
        }
        return true;
    }

    @Override
    public void run() {
        final long targetFrameNs = 1_000_000_000L / GameConfig.TARGET_FPS;
        long prevNs = System.nanoTime();

        while (running) {
            long nowNs = System.nanoTime();
            float dt = (nowNs - prevNs) / 1_000_000_000f;
            prevNs = nowNs;
            if (dt > 0.05f) dt = 0.05f;
            if (dt < 0.001f) dt = 0.001f;

            SurfaceHolder holder = getHolder();
            Canvas canvas = null;
            try {
                canvas = holder.lockCanvas();
                if (canvas != null) {
                    synchronized (engineLock) {
                        engine.update(dt);
                        renderer.render(canvas, engine, viewW, viewH, scale, offsetX, offsetY);
                    }
                }
            } catch (Throwable ignored) {
                // Surface 切換時安全略過單幀
            } finally {
                if (canvas != null) {
                    try {
                        holder.unlockCanvasAndPost(canvas);
                    } catch (Throwable ignored) {}
                }
            }

            long elapsedNs = System.nanoTime() - nowNs;
            long sleepMs = (targetFrameNs - elapsedNs) / 1_000_000L;
            if (sleepMs > 1L) {
                try {
                    Thread.sleep(sleepMs);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
            }
        }
    }
}
