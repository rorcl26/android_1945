package com.warspace1945;

import android.app.ActivityManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;

import java.io.InputStream;
import java.util.List;

/**
 * 1945: 二戰空間 - 4K (2160x3840) 空拍實境捲動渲染器 + 1P/2P 雙模式觸控 UI
 * 每次僅常駐當前關卡 1 張 4K RGB_565 貼圖，切關立即回收，兼顧極致 4K 實境畫質與 Android 9 記憶體穩定性。
 */
public final class GameRenderer {
    private final Context appContext;
    private final boolean lowRamDevice;

    private final Paint bgPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Rect srcRect = new Rect();
    private final RectF dstRect = new RectF();
    private final RectF rect = new RectF();

    private String loadedThemeId = null;
    private Bitmap currentBg4k = null;

    public GameRenderer(Context context) {
        this.appContext = context.getApplicationContext();
        boolean lowRam = false;
        try {
            ActivityManager am = (ActivityManager) appContext.getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) lowRam = am.isLowRamDevice();
        } catch (Throwable ignored) {}
        this.lowRamDevice = lowRam;

        fillPaint.setStyle(Paint.Style.FILL);
        strokePaint.setStyle(Paint.Style.STROKE);
        textPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
    }

    public void release() {
        if (currentBg4k != null && !currentBg4k.isRecycled()) {
            currentBg4k.recycle();
        }
        currentBg4k = null;
        loadedThemeId = null;
    }

    private void ensureThemeBackground(GameConfig.ThemePalette theme) {
        if (theme.id.equals(loadedThemeId) && currentBg4k != null && !currentBg4k.isRecycled()) {
            return;
        }
        release();
        loadedThemeId = theme.id;
        String assetPath = theme.getAsset4kPath();
        // 標準 Android 9 裝置載入原生 2160x3840 (4K UHD) RGB_565；低記憶體機種自動退回 1/2 採樣避免 OOM
        int sample = lowRamDevice ? 2 : 1;
        currentBg4k = decodeAssetSafe(assetPath, sample);
        if (currentBg4k == null && sample == 1) {
            currentBg4k = decodeAssetSafe(assetPath, 2);
        }
    }

    private Bitmap decodeAssetSafe(String assetPath, int sampleSize) {
        InputStream is = null;
        try {
            is = appContext.getAssets().open(assetPath);
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inPreferredConfig = Bitmap.Config.RGB_565;
            opts.inScaled = false;
            opts.inSampleSize = sampleSize;
            return BitmapFactory.decodeStream(is, null, opts);
        } catch (OutOfMemoryError oom) {
            System.gc();
            return null;
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (is != null) {
                try { is.close(); } catch (Throwable ignored) {}
            }
        }
    }

    public void render(Canvas canvas, GameEngine g, int viewW, int viewH,
                       float scale, float offsetX, float offsetY) {
        GameConfig.ThemePalette theme = g.currentTheme();
        ensureThemeBackground(theme);

        // 延伸填充長螢幕上下邊緣底色
        canvas.drawColor(theme.seaDeep);

        canvas.save();
        canvas.translate(offsetX, offsetY);
        canvas.scale(scale, scale);
        canvas.clipRect(0f, 0f, GameConfig.WORLD_WIDTH, GameConfig.WORLD_HEIGHT);

        draw4kScenicBackground(canvas, g, theme);

        if (g.state == GameConfig.STATE_SELECT) {
            drawSelectScreen(canvas, g);
        } else {
            drawPlayfield(canvas, g);
            drawTopHud(canvas, g);
            drawTouchControls(canvas, g);

            if (g.fleetWarningTimer > 0f) {
                drawBannerWarning(canvas, "⚠ 敵主力艦隊突入海面！", 0xFFFFB428, g.frameCount);
            } else if (g.midBossWarningTimer > 0f) {
                drawBannerWarning(canvas, "⚠ 中型強敵「" + g.currentStage().midBossName + "」逼近！", 0xFFFF7832, g.frameCount);
            } else if (g.state == GameConfig.STATE_BOSS_WARNING) {
                String msg = (g.numPlayers == GameConfig.MODE_2P)
                        ? "⚠ 警告！終極雙大魔王夾擊登場！"
                        : "⚠ 警告！關底大魔王現身！";
                drawBannerWarning(canvas, msg, 0xFFFF3246, g.frameCount);
            }

            if (g.state == GameConfig.STATE_STAGE_CLEAR) {
                drawStageClearOverlay(canvas, g);
            } else if (g.state == GameConfig.STATE_PAUSED) {
                drawPauseOverlay(canvas, g);
            } else if (g.state == GameConfig.STATE_GAME_OVER) {
                drawGameOverOverlay(canvas, g);
            } else if (g.state == GameConfig.STATE_VICTORY) {
                drawVictoryOverlay(canvas, g);
            }
        }

        canvas.restore();
    }

    // ==================== 1. 4K (2160x3840) 空拍實境無縫捲動背景 ====================
    private void draw4kScenicBackground(Canvas c, GameEngine g, GameConfig.ThemePalette theme) {
        if (currentBg4k != null && !currentBg4k.isRecycled()) {
            int bw = currentBg4k.getWidth();
            int bh = currentBg4k.getHeight();
            // 邏輯捲動偏移對應至 4K 長卷高度，無縫循環繪製上下兩段
            float cycleH = GameConfig.WORLD_HEIGHT;
            float offsetWorld = ((g.bgScrollY % cycleH) + cycleH) % cycleH;
            int splitSrcY = Math.round(((cycleH - offsetWorld) / cycleH) * bh);
            if (splitSrcY < 0) splitSrcY = 0;
            if (splitSrcY > bh) splitSrcY = bh;

            // 上半視窗：由貼圖底部 [splitSrcY .. bh] 繪製到畫面 [0 .. offsetWorld]
            if (offsetWorld > 0.5f && splitSrcY < bh) {
                srcRect.set(0, splitSrcY, bw, bh);
                dstRect.set(0f, 0f, GameConfig.WORLD_WIDTH, offsetWorld + 0.8f);
                c.drawBitmap(currentBg4k, srcRect, dstRect, bgPaint);
            }
            // 下半視窗：由貼圖頂部 [0 .. splitSrcY] 繪製到畫面 [offsetWorld .. WORLD_HEIGHT]
            if (offsetWorld < cycleH - 0.5f && splitSrcY > 0) {
                srcRect.set(0, 0, bw, splitSrcY);
                dstRect.set(0f, offsetWorld, GameConfig.WORLD_WIDTH, GameConfig.WORLD_HEIGHT);
                c.drawBitmap(currentBg4k, srcRect, dstRect, bgPaint);
            }
        } else {
            fillPaint.setColor(theme.seaDeep);
            c.drawRect(0f, 0f, GameConfig.WORLD_WIDTH, GameConfig.WORLD_HEIGHT, fillPaint);
        }

        // 柔和主題大氣色調濾鏡
        if ((theme.tintColor >>> 24) > 0) {
            fillPaint.setColor(theme.tintColor);
            c.drawRect(0f, 0f, GameConfig.WORLD_WIDTH, GameConfig.WORLD_HEIGHT, fillPaint);
        }

        // 自然水面星芒波光微粒 (零橫條紋)
        fillPaint.setColor(0x30FFFFFF);
        for (int i = 0; i < 20; i++) {
            float gx = (i * 97 + 31) % (int) GameConfig.WORLD_WIDTH;
            float gy = ((i * 173 + g.bgScrollY * (0.75f + (i % 3) * 0.15f)) % (GameConfig.WORLD_HEIGHT + 40f)) - 20f;
            float r = 1.5f + (float) Math.sin(g.frameCount * 0.08 + i) * 1.0f;
            if (r > 0.6f) c.drawCircle(gx, gy, r, fillPaint);
        }

        // 極光光帶
        if (theme.hasAurora) {
            fillPaint.setColor(0x2832F5A8);
            for (int i = 0; i < 3; i++) {
                float ay = 160f + i * 240f + 40f * (float) Math.sin(g.frameCount * 0.02 + i);
                rect.set(-40f, ay, GameConfig.WORLD_WIDTH + 40f, ay + 65f);
                c.drawOval(rect, fillPaint);
            }
        }

        // 精簡 3 朵主題融合高空浮雲
        int cRgb = theme.cloudColor & 0x00FFFFFF;
        for (int i = 0; i < 3; i++) {
            float cx = g.cloudX[i];
            float cy = g.cloudY[i];
            float cw = g.cloudW[i];
            float ch = cw * 0.42f;
            fillPaint.setColor((theme.cloudAlpha << 24) | cRgb);
            rect.set(cx, cy, cx + cw, cy + ch);
            c.drawOval(rect, fillPaint);
            rect.set(cx + cw * 0.18f, cy - ch * 0.28f, cx + cw * 0.82f, cy + ch * 0.72f);
            c.drawOval(rect, fillPaint);
        }

        // 雷暴閃電
        if (g.lightningAlpha > 1f) {
            fillPaint.setColor(((int) Math.min(180f, g.lightningAlpha) << 24) | 0x00E8F2FF);
            c.drawRect(0f, 0f, GameConfig.WORLD_WIDTH, GameConfig.WORLD_HEIGHT, fillPaint);
        }
    }

    // ==================== 2. 戰場實體繪製 ====================
    private void drawPlayfield(Canvas c, GameEngine g) {
        for (int i = 0; i < g.fleetShips.size(); i++) {
            drawFleetShip(c, g.fleetShips.get(i), g.frameCount);
        }
        for (int i = 0; i < g.tanks.size(); i++) {
            drawTank(c, g.tanks.get(i));
        }
        for (int i = 0; i < g.powerUps.size(); i++) {
            drawPowerUp(c, g.powerUps.get(i));
        }
        for (int i = 0; i < g.enemies.size(); i++) {
            drawEnemy(c, g.enemies.get(i));
        }
        if (g.midBoss != null && g.midBoss.alive) {
            drawMidBoss(c, g.midBoss, g.frameCount);
        }
        for (int i = 0; i < g.bosses.size(); i++) {
            Entities.Boss bObj = g.bosses.get(i);
            if (bObj.alive) drawBoss(c, bObj, g.frameCount);
        }
        if (g.player != null && g.player.alive) {
            drawPlayer(c, g.player, g.numPlayers == GameConfig.MODE_2P);
        }
        if (g.player2 != null && g.player2.alive) {
            drawPlayer(c, g.player2, true);
        }
        if (g.state != GameConfig.STATE_STAGE_CLEAR && g.state != GameConfig.STATE_VICTORY) {
            drawBullets(c, g.playerBullets);
            drawBullets(c, g.enemyBullets);
        }
        drawParticles(c, g.particles);
    }

    private void drawPlayer(Canvas c, Entities.Player p, boolean showBadge) {
        if (p.invulnerableTimer > 0f && ((int) (p.invulnerableTimer * 15f) % 2 == 1)) {
            return;
        }
        float scaleY = (p.performingSpecial && p.spec.specialType == GameConfig.SPECIAL_ROLL)
                ? Math.max(0.18f, (float) Math.abs(Math.cos(Math.toRadians(p.rollAngle))))
                : 1.0f;

        float sway = (float) Math.sin(p.frame * 0.12) * 2.5f;
        if (p.formationUnits >= 2) {
            c.save();
            c.translate(p.x + 32f, p.y + 10f + sway);
            c.scale(0.62f, 0.62f * scaleY);
            drawFighterSilhouette(c, p.spec, p.bankState, p.frame);
            c.restore();
        }
        if (p.formationUnits >= 3) {
            c.save();
            c.translate(p.x - 32f, p.y + 10f - sway);
            c.scale(0.62f, 0.62f * scaleY);
            drawFighterSilhouette(c, p.spec, p.bankState, p.frame);
            c.restore();
        }

        c.save();
        c.translate(p.x, p.y);
        c.scale(1.0f, scaleY);
        drawFighterSilhouette(c, p.spec, p.bankState, p.frame);
        c.restore();

        // 2P 模式底部清楚標示 P1 (金) / P2 (翠綠) 識別徽章
        if (showBadge) {
            int tagColor = (p.playerId == 1) ? 0xFFFFDC40 : 0xFF32FF82;
            strokePaint.setColor(tagColor);
            strokePaint.setStrokeWidth(1.6f);
            c.drawCircle(p.x, p.y, 24f, strokePaint);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTextSize(11f);
            textPaint.setColor(tagColor);
            c.drawText(p.playerId == 1 ? "P1" : "P2", p.x, p.y + 34f, textPaint);
        }

        if (p.shieldActive || (p.invulnerableTimer > 0f && !p.performingSpecial)) {
            float sr = (p.formationUnits >= 2 ? 42f : 29f) + (float) Math.sin(p.shieldPulse) * 2f;
            fillPaint.setColor(p.playerId == 2 ? 0x3832FF82 : 0x3850C8FF);
            c.drawCircle(p.x, p.y, sr, fillPaint);
            strokePaint.setColor(p.playerId == 2 ? 0xB896FFBE : 0xB896F0FF);
            strokePaint.setStrokeWidth(2.4f);
            c.drawCircle(p.x, p.y, sr, strokePaint);
        }
    }

    private void drawFighterSilhouette(Canvas c, GameConfig.FighterSpec spec, int bank, int frame) {
        float wingScale = (bank == 0) ? 1.0f : 0.86f;
        c.save();
        c.scale(wingScale, 1.0f);

        fillPaint.setColor(0x50000000);
        c.drawOval(-20f + 5f, -12f + 8f, 20f + 5f, 16f + 8f, fillPaint);

        fillPaint.setColor(spec.primaryColor);
        path.reset();
        if (spec.weaponType == GameConfig.WEAPON_LASER) {
            path.moveTo(0f, -24f);
            path.lineTo(25f, 10f);
            path.lineTo(14f, 16f);
            path.lineTo(0f, 8f);
            path.lineTo(-14f, 16f);
            path.lineTo(-25f, 10f);
            path.close();
        } else {
            path.moveTo(-26f, 2f);
            path.lineTo(-4f, -8f);
            path.lineTo(4f, -8f);
            path.lineTo(26f, 2f);
            path.lineTo(22f, 8f);
            path.lineTo(-22f, 8f);
            path.close();
        }
        c.drawPath(path, fillPaint);

        if (spec.weaponType == GameConfig.WEAPON_VULCAN) {
            fillPaint.setColor(0xFF5C9BD1);
            c.drawRect(-12f, -14f, -8f, 18f, fillPaint);
            c.drawRect(8f, -14f, 12f, 18f, fillPaint);
            c.drawRect(-12f, 14f, 12f, 18f, fillPaint);
        }
        fillPaint.setColor(spec.primaryColor);
        rect.set(-5.5f, -23f, 5.5f, 20f);
        c.drawRoundRect(rect, 5f, 5f, fillPaint);

        fillPaint.setColor(spec.accentColor);
        c.drawRect(-11f, 13f, 11f, 17f, fillPaint);
        c.drawRect(-21f, 2f, -15f, 6f, fillPaint);
        c.drawRect(15f, 2f, 21f, 6f, fillPaint);

        fillPaint.setColor(0xFF90F0FF);
        rect.set(-3f, -11f, 3f, 2f);
        c.drawOval(rect, fillPaint);

        fillPaint.setColor((frame % 2 == 0) ? 0xA0FFFFFF : 0x55CCCCCC);
        c.drawRect(-7f, -25f, 7f, -22.5f, fillPaint);
        c.restore();
    }

    private void drawEnemy(Canvas c, Entities.Enemy e) {
        c.save();
        c.translate(e.x, e.y);
        if (e.dir == Entities.Enemy.DIR_BOTTOM) c.rotate(180f);
        else if (e.dir == Entities.Enemy.DIR_LEFT) c.rotate(-90f);
        else if (e.dir == Entities.Enemy.DIR_RIGHT) c.rotate(90f);

        int bodyColor, wingColor;
        float sc;
        switch (e.kind) {
            case Entities.Enemy.KIND_INTERCEPTOR: bodyColor = 0xFFD9A026; wingColor = 0xFF3A3A40; sc = 1.05f; break;
            case Entities.Enemy.KIND_BOMBER:      bodyColor = 0xFF6B7D5C; wingColor = 0xFF4C5942; sc = 1.35f; break;
            case Entities.Enemy.KIND_GUNSHIP:     bodyColor = 0xFF8C3232; wingColor = 0xFF522020; sc = 1.55f; break;
            default:                              bodyColor = 0xFFA84238; wingColor = 0xFF7A2824; sc = 0.92f; break;
        }
        if (e.flashTimer > 0f) {
            bodyColor = 0xFFFFFFFF;
            wingColor = 0xFFFFDCDC;
        }
        c.scale(sc, sc);

        fillPaint.setColor(wingColor);
        path.reset();
        path.moveTo(-20f, -2f);
        path.lineTo(20f, -2f);
        path.lineTo(15f, 6f);
        path.lineTo(-15f, 6f);
        path.close();
        c.drawPath(path, fillPaint);

        fillPaint.setColor(bodyColor);
        rect.set(-4.5f, -16f, 4.5f, 17f);
        c.drawRoundRect(rect, 4f, 4f, fillPaint);

        c.drawRect(-8f, -15f, 8f, -11f, fillPaint);
        fillPaint.setColor(0xFFFF2828);
        c.drawCircle(-11f, 2f, 2.8f, fillPaint);
        c.drawCircle(11f, 2f, 2.8f, fillPaint);
        fillPaint.setColor(0xFFFFD84A);
        c.drawCircle(0f, 3f, 2.8f, fillPaint);
        c.restore();
    }

    private void drawTank(Canvas c, Entities.Tank t) {
        c.save();
        c.translate(t.x, t.y);
        fillPaint.setColor(0xFF282A2E);
        c.drawRect(-16f, -18f, -9f, 18f, fillPaint);
        c.drawRect(9f, -18f, 16f, 18f, fillPaint);
        fillPaint.setColor(t.flashTimer > 0f ? 0xFFFFFFFF : 0xFF556B45);
        rect.set(-11f, -15f, 11f, 15f);
        c.drawRoundRect(rect, 3f, 3f, fillPaint);
        c.rotate(t.turretAngle - 90f);
        fillPaint.setColor(t.flashTimer > 0f ? 0xFFFFFFFF : 0xFF3E4F32);
        c.drawCircle(0f, 0f, 8f, fillPaint);
        c.drawRect(-2.2f, 4f, 2.2f, 20f, fillPaint);
        fillPaint.setColor(0xFFE03030);
        c.drawCircle(0f, 0f, 2.8f, fillPaint);
        c.restore();
    }

    private void drawFleetShip(Canvas c, Entities.FleetShip s, int frame) {
        c.save();
        c.translate(s.x, s.y);
        float hw = s.width * 0.5f;
        float hl = s.length * 0.5f;

        fillPaint.setColor(0x66E6F8FF);
        float wakePulse = (float) Math.sin(frame * 0.15) * 3f;
        c.drawOval(-hw * 0.7f, -hl - 16f - wakePulse, hw * 0.7f, -hl + 8f, fillPaint);

        int hullCol = s.flashTimer > 0f ? 0xFFFFFFFF : (s.sinking ? 0xFF443636 : 0xFF5E6873);
        fillPaint.setColor(0xFF8C2A2A);
        rect.set(-hw - 2f, -hl - 2f, hw + 2f, hl + 2f);
        c.drawRoundRect(rect, hw * 0.6f, hw * 0.6f, fillPaint);

        fillPaint.setColor(hullCol);
        rect.set(-hw, -hl, hw, hl);
        c.drawRoundRect(rect, hw * 0.55f, hw * 0.55f, fillPaint);

        if (s.shipType == Entities.FleetShip.SHIP_CARRIER) {
            fillPaint.setColor(0xFF3C424A);
            c.drawRect(-hw * 0.72f, -hl * 0.85f, hw * 0.72f, hl * 0.85f, fillPaint);
            fillPaint.setColor(0xFFE6DC78);
            for (float ry = -hl * 0.7f; ry < hl * 0.7f; ry += 16f) {
                c.drawRect(-1.5f, ry, 1.5f, ry + 8f, fillPaint);
            }
        } else {
            fillPaint.setColor(0xFF8A949E);
            c.drawRect(-hw * 0.45f, -hl * 0.35f, hw * 0.45f, hl * 0.25f, fillPaint);
            fillPaint.setColor(0xFFD0D8E0);
            c.drawCircle(0f, hl * 0.52f, hw * 0.28f, fillPaint);
            c.drawCircle(0f, -hl * 0.52f, hw * 0.24f, fillPaint);
        }

        if (!s.sinking && s.hp < s.maxHp) {
            float ratio = (float) s.hp / Math.max(1, s.maxHp);
            fillPaint.setColor(0xAA000000);
            c.drawRect(-hw, -hl - 10f, hw, -hl - 5f, fillPaint);
            fillPaint.setColor(0xFFFF5040);
            c.drawRect(-hw, -hl - 10f, -hw + s.width * ratio, -hl - 5f, fillPaint);
        }
        c.restore();
    }

    private void drawMidBoss(Canvas c, Entities.MidBoss mb, int frame) {
        c.save();
        c.translate(mb.x, mb.y);
        int base = mb.flashTimer > 0f ? 0xFFFFFFFF : 0xFF7B3242;
        fillPaint.setColor((frame % 2 == 0) ? 0xFF40D8FF : 0xFFFFAA30);
        c.drawOval(-24f, -34f, -14f, -16f, fillPaint);
        c.drawOval(14f, -34f, 24f, -16f, fillPaint);

        fillPaint.setColor(base);
        path.reset();
        path.moveTo(0f, 34f);
        path.lineTo(48f, -6f);
        path.lineTo(36f, -22f);
        path.lineTo(-36f, -22f);
        path.lineTo(-48f, -6f);
        path.close();
        c.drawPath(path, fillPaint);

        fillPaint.setColor(0xFFFFB428);
        c.drawRect(-26f, -6f, 26f, 4f, fillPaint);
        fillPaint.setColor(0xFF282E38);
        c.drawCircle(0f, 4f, 12f, fillPaint);
        fillPaint.setColor(0xFFFF3A4A);
        c.drawCircle(0f, 4f, 6f, fillPaint);
        c.restore();
    }

    private void drawBoss(Canvas c, Entities.Boss b, int frame) {
        c.save();
        c.translate(b.x, b.y);
        int phase = b.getPhase();
        float sc = b.radius / 52f;
        c.scale(sc, sc);

        if (phase == 3) {
            float pulse = 58f + (float) Math.sin(frame * 0.25) * 6f;
            fillPaint.setColor(0x48FF283C);
            c.drawCircle(0f, 0f, pulse, fillPaint);
        }

        int hull = b.flashTimer > 0f ? 0xFFFFFFFF
                : (phase == 3 ? 0xFF9E1E2B : (phase == 2 ? 0xFF5A3B6E : 0xFF3B4D6B));
        int accent = (phase == 3) ? 0xFFFF4650 : (phase == 2 ? 0xFFFFA514 : 0xFFFFF028);

        fillPaint.setColor(hull);
        path.reset();
        path.moveTo(0f, 46f);
        path.lineTo(64f, 4f);
        path.lineTo(54f, -26f);
        path.lineTo(22f, -38f);
        path.lineTo(-22f, -38f);
        path.lineTo(-54f, -26f);
        path.lineTo(-64f, 4f);
        path.close();
        c.drawPath(path, fillPaint);

        strokePaint.setColor(accent);
        strokePaint.setStrokeWidth(2.8f);
        c.drawPath(path, strokePaint);

        fillPaint.setColor(0xFF1E2430);
        c.drawRect(-38f, -12f, -24f, 18f, fillPaint);
        c.drawRect(24f, -12f, 38f, 18f, fillPaint);
        c.drawCircle(0f, 2f, 18f, fillPaint);
        fillPaint.setColor(accent);
        c.drawCircle(0f, 2f, 10f + (float) Math.sin(frame * 0.2) * 2f, fillPaint);
        c.restore();
    }

    private void drawPowerUp(Canvas c, Entities.PowerUp p) {
        int col;
        switch (p.type) {
            case 'P': col = 0xFFFF5A36; break;
            case 'S': col = 0xFF32D2FF; break;
            case 'B': col = 0xFFFFD028; break;
            case 'L': col = 0xFF28FFE0; break;
            default:  col = 0xFFC060FF; break;
        }
        float pulse = 1f + (float) Math.sin(p.frame * 0.2) * 0.12f;
        fillPaint.setColor((0x55 << 24) | (col & 0x00FFFFFF));
        c.drawCircle(p.x, p.y, 19f * pulse, fillPaint);
        fillPaint.setColor(col);
        c.drawCircle(p.x, p.y, 13.5f, fillPaint);
        strokePaint.setColor(0xFFFFFFFF);
        strokePaint.setStrokeWidth(2f);
        c.drawCircle(p.x, p.y, 13.5f, strokePaint);

        textPaint.setColor(0xFF10141C);
        textPaint.setTextSize(16f);
        textPaint.setTextAlign(Paint.Align.CENTER);
        c.drawText(String.valueOf(p.type), p.x, p.y + 6f, textPaint);
    }

    /** 繪製子彈：P1 金黃/天藍光譜 vs P2 翠綠/洋紅紫電光譜 (精細 1/2 尺寸) */
    private void drawBullets(Canvas c, List<Entities.Bullet> list) {
        for (int i = 0; i < list.size(); i++) {
            Entities.Bullet b = list.get(i);
            if (!b.alive) continue;
            if (b.isPlayer) {
                boolean isP2 = (b.playerId == 2);
                if (b.type == Entities.Bullet.TYPE_LASER) {
                    strokePaint.setColor(isP2 ? 0xFFFF46D2 : 0xFF00FFE6);
                    strokePaint.setStrokeWidth(4.2f);
                    c.drawLine(b.prevX, b.prevY, b.x, b.y, strokePaint);
                    strokePaint.setColor(0xFFFFFFFF);
                    strokePaint.setStrokeWidth(1.8f);
                    c.drawLine(b.prevX, b.prevY, b.x, b.y, strokePaint);
                } else if (b.type == Entities.Bullet.TYPE_MISSILE) {
                    fillPaint.setColor(isP2 ? 0xFFFF5050 : 0xFFFFC828);
                    c.drawCircle(b.x, b.y, 3.8f, fillPaint);
                    fillPaint.setColor(isP2 ? 0xFFFF88E0 : 0xFFFF5020);
                    c.drawCircle(b.prevX, b.prevY, 2.4f, fillPaint);
                } else if (b.type == Entities.Bullet.TYPE_SPREAD) {
                    fillPaint.setColor(isP2 ? 0xFFD25AFF : 0xFF5AD2FF);
                    c.drawCircle(b.x, b.y, 3.6f, fillPaint);
                    fillPaint.setColor(0xFFFFFFFF);
                    c.drawCircle(b.x, b.y, 1.6f, fillPaint);
                } else {
                    fillPaint.setColor(isP2 ? 0xFF32FF82 : 0xFFFFDC3C);
                    rect.set(b.x - 2.0f, b.y - 6.2f, b.x + 2.0f, b.y + 6.2f);
                    c.drawRoundRect(rect, 1.8f, 1.8f, fillPaint);
                    fillPaint.setColor(0xFFFFFFFF);
                    c.drawRect(b.x - 0.8f, b.y - 4.2f, b.x + 0.8f, b.y + 3.4f, fillPaint);
                }
            } else {
                if (b.type == Entities.Bullet.TYPE_BOSS_LASER) {
                    fillPaint.setColor(0xFFFF2850);
                    rect.set(b.x - 3.5f, b.y - 12f, b.x + 3.5f, b.y + 12f);
                    c.drawRoundRect(rect, 3f, 3f, fillPaint);
                    fillPaint.setColor(0xFFFFF0A0);
                    c.drawRect(b.x - 1.5f, b.y - 9f, b.x + 1.5f, b.y + 9f, fillPaint);
                } else if (b.type == Entities.Bullet.TYPE_BOSS_HEAVY || b.type == Entities.Bullet.TYPE_TANK_SHELL) {
                    fillPaint.setColor(0xFFFF5018);
                    c.drawCircle(b.x, b.y, b.radius, fillPaint);
                    fillPaint.setColor(0xFFFFF080);
                    c.drawCircle(b.x, b.y, b.radius * 0.45f, fillPaint);
                } else {
                    fillPaint.setColor(0xFFFF3828);
                    c.drawCircle(b.x, b.y, b.radius, fillPaint);
                    fillPaint.setColor(0xFFFFFFFF);
                    c.drawCircle(b.x, b.y, b.radius * 0.42f, fillPaint);
                }
            }
        }
    }

    private void drawParticles(Canvas c, List<Entities.Particle> list) {
        for (int i = 0; i < list.size(); i++) {
            Entities.Particle p = list.get(i);
            int alpha = Math.max(0, Math.min(255, (int) (255f * (p.life / Math.max(0.001f, p.maxLife)))));
            int col = (alpha << 24) | (p.color & 0x00FFFFFF);
            if (p.ring) {
                strokePaint.setColor(col);
                strokePaint.setStrokeWidth(3f);
                c.drawCircle(p.x, p.y, p.radius, strokePaint);
            } else {
                fillPaint.setColor(col);
                c.drawCircle(p.x, p.y, p.radius, fillPaint);
            }
        }
    }

    // ==================== 3. 頂部 HUD (支援 1P / 2P 與雙大魔王血條) ====================
    private void drawTopHud(Canvas c, GameEngine g) {
        fillPaint.setColor(0xD40D1626);
        c.drawRect(0f, 0f, GameConfig.WORLD_WIDTH, GameConfig.HUD_TOP_HEIGHT, fillPaint);
        fillPaint.setColor(0xFF284870);
        c.drawRect(0f, GameConfig.HUD_TOP_HEIGHT - 2f, GameConfig.WORLD_WIDTH, GameConfig.HUD_TOP_HEIGHT, fillPaint);

        if (g.numPlayers == GameConfig.MODE_2P) {
            drawCompactPlayerHud(c, g.player, "P1", 10f, 0xFFFFDC40);
            drawCompactPlayerHud(c, g.player2, "P2", 168f, 0xFF32FF82);
            textPaint.setTextAlign(Paint.Align.RIGHT);
            textPaint.setTextSize(14f);
            textPaint.setColor(0xFF90E8FF);
            c.drawText("2P S" + String.format("%02d", g.currentStage().stage), 410f, 26f, textPaint);
            textPaint.setTextSize(16f);
            textPaint.setColor(0xFFFFFFFF);
            c.drawText(String.format("%07d", g.score), 410f, 54f, textPaint);
        } else {
            if (g.player != null) {
                textPaint.setTextAlign(Paint.Align.LEFT);
                textPaint.setTextSize(17f);
                textPaint.setColor(0xFFFF6070);
                c.drawText("♥×" + g.player.lives, 12f, 28f, textPaint);

                float bx = 76f, by = 14f, segW = 13f, segGap = 2f;
                int filled = (g.player.hp + 9) / 10;
                for (int i = 0; i < 10; i++) {
                    fillPaint.setColor(i < filled ? (filled <= 3 ? 0xFFFF3C46 : 0xFF3CE678) : 0xFF253244);
                    c.drawRect(bx + i * (segW + segGap), by, bx + i * (segW + segGap) + segW, by + 15f, fillPaint);
                }

                textPaint.setTextSize(14f);
                textPaint.setColor(0xFFFFD84A);
                String wInfo = "LV." + g.player.powerLevel + "  編隊×" + g.player.formationUnits
                        + (g.player.hasLaser ? "  [L雷射]" : "");
                c.drawText(wInfo, 12f, 56f, textPaint);
            }
            textPaint.setTextAlign(Paint.Align.RIGHT);
            textPaint.setTextSize(16f);
            textPaint.setColor(0xFF90E8FF);
            c.drawText("S" + String.format("%02d", g.currentStage().stage), 406f, 28f, textPaint);
            textPaint.setTextSize(18f);
            textPaint.setColor(0xFFFFFFFF);
            c.drawText(String.format("%07d", g.score), 406f, 56f, textPaint);
        }

        drawHudIconBtn(c, 444f, 38f, g.soundMuted ? "靜音" : "音效", g.soundMuted ? 0xFF5A3238 : 0xFF1F3854);
        drawHudIconBtn(c, 504f, 38f, "暫停", 0xFF1F3854);

        // BOSS / 雙大魔王 / 中型魔王戰術血條
        if (!g.bosses.isEmpty()) {
            int aliveCount = 0;
            for (int i = 0; i < g.bosses.size(); i++) if (g.bosses.get(i).alive) aliveCount++;
            if (aliveCount > 0) {
                if (g.bosses.size() == 2) {
                    drawDualBossBars(c, g.bosses.get(0), g.bosses.get(1));
                } else {
                    Entities.Boss b = g.bosses.get(0);
                    int phase = b.getPhase();
                    int phaseColor = (phase == 1) ? 0xFFFFF028 : (phase == 2 ? 0xFFFFA514 : 0xFFFF3246);
                    String pLabel = (phase == 3) ? "暴走 P3" : ("階段 P" + phase);
                    int mins = (int) b.battleTime / 60;
                    int secs = (int) b.battleTime % 60;
                    drawBossBar(c, "BOSS " + b.name, pLabel + "  " + String.format("%02d:%02d", mins, secs),
                            (float) b.hp / Math.max(1, b.maxHp), phaseColor);
                }
            }
        } else if (g.midBoss != null && g.midBoss.alive) {
            drawBossBar(c, "中魔王 " + g.midBoss.name, "強敵來襲",
                    (float) g.midBoss.hp / Math.max(1, g.midBoss.maxHp), 0xFFFFA032);
        }
    }

    private void drawCompactPlayerHud(Canvas c, Entities.Player p, String tag, float x0, int tagColor) {
        if (p == null) return;
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setTextSize(14f);
        textPaint.setColor(tagColor);
        c.drawText(tag + (p.alive ? (" ♥×" + p.lives) : " 陣亡"), x0, 24f, textPaint);

        // 10 格十分之一迷你血條
        int filled = p.alive ? (p.hp + 9) / 10 : 0;
        for (int i = 0; i < 10; i++) {
            fillPaint.setColor(i < filled ? (filled <= 3 ? 0xFFFF3C46 : tagColor) : 0xFF253244);
            c.drawRect(x0 + i * 14f, 32f, x0 + i * 14f + 11.5f, 44f, fillPaint);
        }

        textPaint.setTextSize(12.5f);
        textPaint.setColor(0xFFD8E8FF);
        c.drawText("LV." + p.powerLevel + " ×" + p.formationUnits + (p.hasLaser ? " [L]" : ""), x0, 62f, textPaint);
    }

    private void drawDualBossBars(Canvas c, Entities.Boss b1, Entities.Boss b2) {
        float y0 = GameConfig.HUD_TOP_HEIGHT + 6f;
        drawHalfBossBar(c, b1, 12f, y0, 252f);
        drawHalfBossBar(c, b2, 276f, y0, 252f);
    }

    private void drawHalfBossBar(Canvas c, Entities.Boss b, float x0, float y0, float w) {
        int phase = b.getPhase();
        int col = b.defeated ? 0xFF607080 : (phase == 1 ? 0xFFFFF028 : (phase == 2 ? 0xFFFFA514 : 0xFFFF3246));
        fillPaint.setColor(0xBA0A101C);
        rect.set(x0, y0, x0 + w, y0 + 40f);
        c.drawRoundRect(rect, 8f, 8f, fillPaint);

        textPaint.setTextSize(12.5f);
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setColor(0xFFFFFFFF);
        c.drawText(b.bossId == 1 ? "一號魔王" : "二號魔王", x0 + 8f, y0 + 16f, textPaint);
        textPaint.setTextAlign(Paint.Align.RIGHT);
        textPaint.setColor(col);
        c.drawText(b.defeated ? "已擊墜" : ("P" + phase), x0 + w - 8f, y0 + 16f, textPaint);

        float ratio = b.defeated ? 0f : (float) b.hp / Math.max(1, b.maxHp);
        fillPaint.setColor(0xFF282E3A);
        rect.set(x0 + 8f, y0 + 23f, x0 + w - 8f, y0 + 33f);
        c.drawRoundRect(rect, 3f, 3f, fillPaint);
        fillPaint.setColor(col);
        rect.set(x0 + 8f, y0 + 23f, x0 + 8f + (w - 16f) * Math.max(0f, Math.min(1f, ratio)), y0 + 33f);
        c.drawRoundRect(rect, 3f, 3f, fillPaint);
    }

    private void drawHudIconBtn(Canvas c, float cx, float cy, String label, int bg) {
        fillPaint.setColor(bg);
        rect.set(cx - 24f, cy - 22f, cx + 24f, cy + 22f);
        c.drawRoundRect(rect, 8f, 8f, fillPaint);
        strokePaint.setColor(0xFF4B7BB0);
        strokePaint.setStrokeWidth(1.6f);
        c.drawRoundRect(rect, 8f, 8f, strokePaint);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(13f);
        textPaint.setColor(0xFFFFFFFF);
        c.drawText(label, cx, cy + 5f, textPaint);
    }

    private void drawBossBar(Canvas c, String left, String right, float ratio, int barColor) {
        float y0 = GameConfig.HUD_TOP_HEIGHT + 6f;
        fillPaint.setColor(0xBA0A101C);
        rect.set(14f, y0, GameConfig.WORLD_WIDTH - 14f, y0 + 44f);
        c.drawRoundRect(rect, 8f, 8f, fillPaint);

        textPaint.setTextSize(14f);
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setColor(0xFFFFFFFF);
        c.drawText(left, 24f, y0 + 18f, textPaint);

        textPaint.setTextAlign(Paint.Align.RIGHT);
        textPaint.setColor(barColor);
        c.drawText(right, GameConfig.WORLD_WIDTH - 24f, y0 + 18f, textPaint);

        float barL = 24f, barR = GameConfig.WORLD_WIDTH - 24f;
        fillPaint.setColor(0xFF282E3A);
        rect.set(barL, y0 + 25f, barR, y0 + 36f);
        c.drawRoundRect(rect, 4f, 4f, fillPaint);

        fillPaint.setColor(barColor);
        rect.set(barL, y0 + 25f, barL + (barR - barL) * Math.max(0f, Math.min(1f, ratio)), y0 + 36f);
        c.drawRoundRect(rect, 4f, 4f, fillPaint);
    }

    // ==================== 4. 單人 / 雙人底部觸控操作區 ====================
    private void drawTouchControls(Canvas c, GameEngine g) {
        if (g.state != GameConfig.STATE_PLAYING && g.state != GameConfig.STATE_BOSS_WARNING) return;

        if (g.numPlayers == GameConfig.MODE_2P) {
            draw2PSkillOrReviveBtn(c, g.player, "P1", GameConfig.SKILL_BTN_X_P1, GameConfig.SKILL_BTN_Y_2P, 0xFFFFDC40);
            draw2PSkillOrReviveBtn(c, g.player2, "P2", GameConfig.SKILL_BTN_X_P2, GameConfig.SKILL_BTN_Y_2P, 0xFF32FF82);

            if (g.stageTime < 4.5f) {
                fillPaint.setColor(0xA40A1220);
                rect.set(44f, GameConfig.WORLD_HEIGHT - 154f, GameConfig.WORLD_WIDTH - 44f, GameConfig.WORLD_HEIGHT - 122f);
                c.drawRoundRect(rect, 14f, 14f, fillPaint);
                textPaint.setTextAlign(Paint.Align.CENTER);
                textPaint.setTextSize(13f);
                textPaint.setColor(0xFFD8F0FF);
                c.drawText("左半拖曳控 P1 · 右半拖曳控 P2 · 雙擊或按角鈕施放特技",
                        GameConfig.WORLD_WIDTH * 0.5f, GameConfig.WORLD_HEIGHT - 133f, textPaint);
            }
            return;
        }

        if (g.player == null) return;
        float sx = g.getSkillBtnX();
        float sy = GameConfig.SKILL_BTN_Y;
        float r = GameConfig.SKILL_BTN_RADIUS;
        boolean ready = (g.player.specialTimer <= 0f && !g.player.performingSpecial);
        float cdRatio = 1f - Math.min(1f, g.player.specialTimer / Math.max(0.1f, g.player.spec.specialCooldown));

        fillPaint.setColor(ready ? 0xCC16466E : 0x991C222E);
        c.drawCircle(sx, sy, r, fillPaint);
        strokePaint.setStrokeWidth(4.5f);
        strokePaint.setColor(0x66405570);
        c.drawCircle(sx, sy, r - 3f, strokePaint);
        strokePaint.setColor(ready ? 0xFFFFDC40 : 0xFF40C8FF);
        rect.set(sx - (r - 3f), sy - (r - 3f), sx + (r - 3f), sy + (r - 3f));
        c.drawArc(rect, -90f, 360f * cdRatio, false, strokePaint);

        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(17f);
        textPaint.setColor(ready ? 0xFFFFF080 : 0xFF9BB0C8);
        c.drawText("特技", sx, sy - 2f, textPaint);
        textPaint.setTextSize(13f);
        String sub = ready ? (g.player.spec.specialType == GameConfig.SPECIAL_ROLL ? "翻轉閃避" : "能量護盾")
                : String.format("%.1fs", g.player.specialTimer);
        c.drawText(sub, sx, sy + 18f, textPaint);

        float afx = g.getAutoFireBtnX();
        float afy = GameConfig.AUTOFIRE_BTN_Y;
        float hw = GameConfig.AUTOFIRE_BTN_W * 0.5f;
        float hh = GameConfig.AUTOFIRE_BTN_H * 0.5f;
        fillPaint.setColor(g.autoFire ? 0xB81E5238 : 0xA8242C3A);
        rect.set(afx - hw, afy - hh, afx + hw, afy + hh);
        c.drawRoundRect(rect, 18f, 18f, fillPaint);
        strokePaint.setColor(g.autoFire ? 0xFF50FF98 : 0xFF7088A0);
        strokePaint.setStrokeWidth(1.8f);
        c.drawRoundRect(rect, 18f, 18f, strokePaint);
        textPaint.setTextSize(14f);
        textPaint.setColor(0xFFFFFFFF);
        c.drawText(g.autoFire ? "連射:自動" : "連射:觸控", afx, afy + 5f, textPaint);

        if (g.stageTime < 4.5f) {
            fillPaint.setColor(0x990A1220);
            rect.set(86f, GameConfig.WORLD_HEIGHT - 165f, GameConfig.WORLD_WIDTH - 86f, GameConfig.WORLD_HEIGHT - 133f);
            c.drawRoundRect(rect, 14f, 14f, fillPaint);
            textPaint.setTextSize(13.5f);
            textPaint.setColor(0xFFD8F0FF);
            c.drawText("單指拖曳飛行 · 雙擊畫面或按「特技」閃避",
                    GameConfig.WORLD_WIDTH * 0.5f, GameConfig.WORLD_HEIGHT - 144f, textPaint);
        }
    }

    private void draw2PSkillOrReviveBtn(Canvas c, Entities.Player p, String tag, float sx, float sy, int accent) {
        if (p == null) return;
        float r = GameConfig.SKILL_BTN_RADIUS_2P;
        if (!p.alive) {
            // 陣亡時直接化為「5 命滿血復活」大按鈕
            fillPaint.setColor(0xDD1A7A42);
            c.drawCircle(sx, sy, r, fillPaint);
            strokePaint.setColor(0xFF70FFAA);
            strokePaint.setStrokeWidth(3.5f);
            c.drawCircle(sx, sy, r - 2f, strokePaint);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTextSize(14f);
            textPaint.setColor(0xFFFFFFFF);
            c.drawText(tag + " 復活", sx, sy - 2f, textPaint);
            textPaint.setTextSize(12f);
            textPaint.setColor(0xFFFFF080);
            c.drawText("補滿5命", sx, sy + 16f, textPaint);
            return;
        }
        boolean ready = (p.specialTimer <= 0f && !p.performingSpecial);
        float cdRatio = 1f - Math.min(1f, p.specialTimer / Math.max(0.1f, p.spec.specialCooldown));
        fillPaint.setColor(ready ? 0xCC163C60 : 0x991C222E);
        c.drawCircle(sx, sy, r, fillPaint);
        strokePaint.setStrokeWidth(3.8f);
        strokePaint.setColor(0x66405570);
        c.drawCircle(sx, sy, r - 3f, strokePaint);
        strokePaint.setColor(ready ? accent : 0xFF40A8E0);
        rect.set(sx - (r - 3f), sy - (r - 3f), sx + (r - 3f), sy + (r - 3f));
        c.drawArc(rect, -90f, 360f * cdRatio, false, strokePaint);

        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(14.5f);
        textPaint.setColor(ready ? accent : 0xFF9BB0C8);
        c.drawText(tag + "特技", sx, sy - 1f, textPaint);
        textPaint.setTextSize(11.5f);
        c.drawText(ready ? (p.spec.specialType == GameConfig.SPECIAL_ROLL ? "閃避" : "護盾")
                : String.format("%.1fs", p.specialTimer), sx, sy + 16f, textPaint);
    }

    // ==================== 5. 機庫選單 (支援 1P / 2P 模式切換 + 4K 實境即時預覽) ====================
    private void drawSelectScreen(Canvas c, GameEngine g) {
        // 保留半透明景深，讓背後 4K 實境空拍山海一覽無遺
        fillPaint.setColor(0x9A07101E);
        c.drawRect(0f, 0f, GameConfig.WORLD_WIDTH, GameConfig.WORLD_HEIGHT, fillPaint);

        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(32f);
        textPaint.setColor(0xFFFFD84A);
        c.drawText("1945: 二戰空間", GameConfig.WORLD_WIDTH * 0.5f, 58f, textPaint);

        textPaint.setTextSize(13.5f);
        textPaint.setColor(0xFF96E8FF);
        c.drawText("4K 實境高畫質背景 · 單手 / 雙人協同作戰", GameConfig.WORLD_WIDTH * 0.5f, 84f, textPaint);

        // 1P / 2P 模式切換列 (y = 100..146)
        boolean is2P = (g.numPlayers == GameConfig.MODE_2P);
        drawRectBtn(c, 28f, 100f, 264f, 146f, "單人單手 (1P)",
                !is2P ? 0xE61A5E8A : 0xB8142034, !is2P ? 0xFFFFDC40 : 0xFF3A5476, 17f);
        drawRectBtn(c, 276f, 100f, GameConfig.WORLD_WIDTH - 28f, 146f, "雙人協同 (2P)",
                is2P ? 0xE61A6E4E : 0xB8142034, is2P ? 0xFF32FF82 : 0xFF3A5476, 17f);

        // 雙人選機提示列 (y = 152..184)
        if (is2P) {
            drawRectBtn(c, 28f, 152f, 264f, 184f,
                    g.selectingSlot == 1 ? "▶ P1 選機中 (金青彈)" : "P1 已選：" + GameConfig.FIGHTERS[g.selectedFighterIdx].name,
                    g.selectingSlot == 1 ? 0xDD6E5410 : 0xAA162234, 0xFFFFDC40, 12.5f);
            drawRectBtn(c, 276f, 152f, GameConfig.WORLD_WIDTH - 28f, 184f,
                    g.selectingSlot == 2 ? "▶ P2 選機中 (翠綠彈)" : "P2 已選：" + GameConfig.FIGHTERS[g.p2FighterIdx].name,
                    g.selectingSlot == 2 ? 0xDD145836 : 0xAA162234, 0xFF32FF82, 12.5f);
        } else {
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTextSize(13f);
            textPaint.setColor(0xFFC8DCFF);
            c.drawText("5 次完整生命 · 中彈扣 1/10 血 · 點選戰機即可出擊", GameConfig.WORLD_WIDTH * 0.5f, 173f, textPaint);
        }

        // 4 張戰機卡片 (y = 190 + i * 106, h = 96)
        for (int i = 0; i < GameConfig.FIGHTERS.length; i++) {
            GameConfig.FighterSpec sp = GameConfig.FIGHTERS[i];
            float top = 190f + i * 106f;
            boolean isP1Sel = (i == g.selectedFighterIdx);
            boolean isP2Sel = is2P && (i == g.p2FighterIdx);
            boolean lockedForP2 = is2P && g.selectingSlot == 2 && isP1Sel;

            int bgCol = isP1Sel ? 0xE6183A60 : (isP2Sel ? 0xE6164A38 : 0xCC111C2E);
            int bdCol = isP1Sel ? 0xFFFFDC40 : (isP2Sel ? 0xFF32FF82 : 0xFF324B6B);
            fillPaint.setColor(bgCol);
            rect.set(28f, top, GameConfig.WORLD_WIDTH - 28f, top + 96f);
            c.drawRoundRect(rect, 13f, 13f, fillPaint);
            strokePaint.setColor(bdCol);
            strokePaint.setStrokeWidth((isP1Sel || isP2Sel) ? 3.0f : 1.5f);
            c.drawRoundRect(rect, 13f, 13f, strokePaint);

            c.save();
            c.translate(78f, top + 48f);
            c.scale(1.10f, 1.10f);
            drawFighterSilhouette(c, sp, 0, g.frameCount);
            c.restore();

            textPaint.setTextAlign(Paint.Align.LEFT);
            textPaint.setTextSize(19.5f);
            textPaint.setColor(isP1Sel ? 0xFFFFF080 : (isP2Sel ? 0xFF70FFA8 : 0xFFFFFFFF));
            c.drawText(sp.name, 128f, top + 33f, textPaint);

            textPaint.setTextSize(13.5f);
            textPaint.setColor(0xFF9AD8FF);
            c.drawText("武裝：" + sp.subtitle, 128f, top + 57f, textPaint);

            textPaint.setTextSize(13f);
            textPaint.setColor(0xFFFFB86C);
            c.drawText("特技：" + sp.specialName, 128f, top + 79f, textPaint);

            // 2P 選機標籤 (明確顯示 P1 已選鎖定 / P2 已選)
            if (is2P && (isP1Sel || isP2Sel)) {
                String badge = isP1Sel ? (lockedForP2 ? "P1 鎖定" : "P1 戰機") : "P2 戰機";
                int bCol = isP1Sel ? 0xFFFFDC40 : 0xFF32FF82;
                fillPaint.setColor(isP1Sel ? 0xDD483808 : 0xDD0E4226);
                rect.set(GameConfig.WORLD_WIDTH - 108f, top + 12f, GameConfig.WORLD_WIDTH - 38f, top + 38f);
                c.drawRoundRect(rect, 8f, 8f, fillPaint);
                strokePaint.setColor(bCol);
                strokePaint.setStrokeWidth(1.5f);
                c.drawRoundRect(rect, 8f, 8f, strokePaint);
                textPaint.setTextAlign(Paint.Align.CENTER);
                textPaint.setTextSize(12.5f);
                textPaint.setColor(bCol);
                c.drawText(badge, GameConfig.WORLD_WIDTH - 73f, top + 30f, textPaint);
            }
        }

        // 關卡選擇列 (y = 626..684)
        fillPaint.setColor(0xD4122036);
        rect.set(28f, 626f, GameConfig.WORLD_WIDTH - 28f, 684f);
        c.drawRoundRect(rect, 12f, 12f, fillPaint);
        strokePaint.setColor(0xFF3C6494);
        strokePaint.setStrokeWidth(1.8f);
        c.drawRoundRect(rect, 12f, 12f, strokePaint);

        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(23f);
        textPaint.setColor(0xFFFFD84A);
        c.drawText("◀", 70f, 663f, textPaint);
        c.drawText("▶", GameConfig.WORLD_WIDTH - 70f, 663f, textPaint);
        textPaint.setTextSize(17.5f);
        textPaint.setColor(0xFFFFFFFF);
        c.drawText(g.currentStage().title, GameConfig.WORLD_WIDTH * 0.5f, 661f, textPaint);

        // 設定列 (y = 702..758)
        String leftSetting = !is2P
                ? (g.leftHandMode ? "慣用手：左手模式" : "慣用手：右手模式")
                : (g.autoFire ? "雙人連射：自動" : "雙人連射：觸控");
        drawRectBtn(c, 28f, 702f, 262f, 758f, leftSetting, 0xCC1A3452, 0xFF5690CC, 15.5f);
        drawRectBtn(c, 278f, 702f, GameConfig.WORLD_WIDTH - 28f, 758f,
                g.soundMuted ? "遊戲音效：關閉" : "遊戲音效：開啟", 0xCC1A3452, 0xFF5690CC, 15.5f);

        // 底部出擊按鈕 (y = 778..870)
        drawRectBtn(c, 40f, 778f, GameConfig.WORLD_WIDTH - 40f, 870f,
                is2P ? "雙人協同出擊  START" : "單人出擊作戰  START",
                is2P ? 0xFF1A7A4C : 0xFFD93E2A,
                is2P ? 0xFF70FFAA : 0xFFFFDC60, 25f);

        // 4K 實境資訊與最高分
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(12.5f);
        textPaint.setColor(0xFFC0D4EC);
        String resTag = (currentBg4k != null)
                ? ("4K 實境圖載入：" + currentBg4k.getWidth() + "×" + currentBg4k.getHeight() + "  ·  ")
                : "";
        c.drawText(resTag + "最高戰績：" + g.highScore, GameConfig.WORLD_WIDTH * 0.5f, 912f, textPaint);
    }

    private void drawBannerWarning(Canvas c, String msg, int color, int frame) {
        if ((frame / 10) % 2 == 1) return;
        fillPaint.setColor(0xCC14080C);
        rect.set(24f, 160f, GameConfig.WORLD_WIDTH - 24f, 212f);
        c.drawRoundRect(rect, 10f, 10f, fillPaint);
        strokePaint.setColor(color);
        strokePaint.setStrokeWidth(2.6f);
        c.drawRoundRect(rect, 10f, 10f, strokePaint);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(19f);
        textPaint.setColor(color);
        c.drawText(msg, GameConfig.WORLD_WIDTH * 0.5f, 193f, textPaint);
    }

    private void drawStageClearOverlay(Canvas c, GameEngine g) {
        fillPaint.setColor(0xAA081424);
        c.drawRect(0f, 0f, GameConfig.WORLD_WIDTH, GameConfig.WORLD_HEIGHT, fillPaint);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(34f);
        textPaint.setColor(0xFFFFE048);
        c.drawText("第 " + g.currentStage().stage + " 關 任務達成！", GameConfig.WORLD_WIDTH * 0.5f, 410f, textPaint);
        textPaint.setTextSize(22f);
        textPaint.setColor(0xFFFFFFFF);
        c.drawText("累積戰績：" + g.score, GameConfig.WORLD_WIDTH * 0.5f, 460f, textPaint);
        textPaint.setTextSize(16f);
        textPaint.setColor(0xFF90E8FF);
        c.drawText("即將飛往下一 4K 戰區...", GameConfig.WORLD_WIDTH * 0.5f, 505f, textPaint);
    }

    private void drawPauseOverlay(Canvas c, GameEngine g) {
        fillPaint.setColor(0xC8080E18);
        c.drawRect(0f, 0f, GameConfig.WORLD_WIDTH, GameConfig.WORLD_HEIGHT, fillPaint);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(34f);
        textPaint.setColor(0xFFFFDC50);
        c.drawText("作戰暫停", GameConfig.WORLD_WIDTH * 0.5f, 380f, textPaint);

        drawRectBtn(c, 80f, 470f, GameConfig.WORLD_WIDTH - 80f, 536f, "繼續作戰", 0xFF1E6E46, 0xFF64FFAA, 22f);
        String midLabel = (g.numPlayers == GameConfig.MODE_1P)
                ? (g.leftHandMode ? "切換為右手操作" : "切換為左手操作")
                : (g.autoFire ? "切換為觸控開火" : "切換為自動連射");
        drawRectBtn(c, 80f, 554f, GameConfig.WORLD_WIDTH - 80f, 616f, midLabel, 0xFF1F3C62, 0xFF6AB0FF, 19f);
        drawRectBtn(c, 80f, 634f, GameConfig.WORLD_WIDTH - 80f, 696f, "返回機庫", 0xFF522830, 0xFFFF7080, 19f);
    }

    private void drawGameOverOverlay(Canvas c, GameEngine g) {
        fillPaint.setColor(0xD414080C);
        c.drawRect(0f, 0f, GameConfig.WORLD_WIDTH, GameConfig.WORLD_HEIGHT, fillPaint);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(38f);
        textPaint.setColor(0xFFFF4652);
        c.drawText(g.numPlayers == GameConfig.MODE_2P ? "雙機擊墜" : "戰機擊墜", GameConfig.WORLD_WIDTH * 0.5f, 350f, textPaint);

        textPaint.setTextSize(20f);
        textPaint.setColor(0xFFFFFFFF);
        c.drawText("進度：第 " + g.currentStage().stage + " 關 · 得分：" + g.score, GameConfig.WORLD_WIDTH * 0.5f, 405f, textPaint);
        textPaint.setTextSize(15.5f);
        textPaint.setColor(0xFFFFDC78);
        c.drawText(g.numPlayers == GameConfig.MODE_2P
                        ? "點擊下方雙人各補滿 5 條命滿血重返戰場！"
                        : "點擊下方立即補滿 5 條命滿血重返戰場！",
                GameConfig.WORLD_WIDTH * 0.5f, 452f, textPaint);

        drawRectBtn(c, 64f, 530f, GameConfig.WORLD_WIDTH - 64f, 606f,
                g.numPlayers == GameConfig.MODE_2P ? "雙人滿血復活 (各補5命)" : "滿血復活 (補滿 5 命)",
                0xFF1F7A48, 0xFF70FFAA, 22f);
        drawRectBtn(c, 64f, 626f, GameConfig.WORLD_WIDTH - 64f, 694f, "返回機庫重選戰機", 0xFF2B3A52, 0xFF8AA8CC, 19f);
    }

    private void drawVictoryOverlay(Canvas c, GameEngine g) {
        fillPaint.setColor(0xD40A1828);
        c.drawRect(0f, 0f, GameConfig.WORLD_WIDTH, GameConfig.WORLD_HEIGHT, fillPaint);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(34f);
        textPaint.setColor(0xFFFFE048);
        c.drawText("全 20 關 制霸勝利！", GameConfig.WORLD_WIDTH * 0.5f, 370f, textPaint);
        textPaint.setTextSize(22f);
        textPaint.setColor(0xFFFFFFFF);
        c.drawText("最終總戰績：" + g.score, GameConfig.WORLD_WIDTH * 0.5f, 430f, textPaint);

        drawRectBtn(c, 64f, 550f, GameConfig.WORLD_WIDTH - 64f, 622f, "再次挑戰第 1 關", 0xFFD93E2A, 0xFFFFDC60, 22f);
        drawRectBtn(c, 64f, 642f, GameConfig.WORLD_WIDTH - 64f, 708f, "返回機庫", 0xFF223C5E, 0xFF78B4F0, 19f);
    }

    private void drawRectBtn(Canvas c, float l, float t, float r, float b,
                             String label, int bg, int border, float textSize) {
        fillPaint.setColor(bg);
        rect.set(l, t, r, b);
        c.drawRoundRect(rect, 13f, 13f, fillPaint);
        strokePaint.setColor(border);
        strokePaint.setStrokeWidth(2.2f);
        c.drawRoundRect(rect, 13f, 13f, strokePaint);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(textSize);
        textPaint.setColor(0xFFFFFFFF);
        c.drawText(label, (l + r) * 0.5f, (t + b) * 0.5f + textSize * 0.35f, textPaint);
    }
}
