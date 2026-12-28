package com.warspace1945;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;

import java.util.List;

/**
 * 1945: 二戰空間 - 4K (2160x3840) 空拍實境捲動渲染器 + 1P/2P 雙模式觸控 UI
 * 每次僅常駐當前關卡 1 張 4K RGB_565 貼圖，切關立即回收，兼顧極致 4K 實境畫質與 Android 9 記憶體穩定性。
 */
public final class GameRenderer {
    private final BackgroundLoader bgLoader;
    private final HudAndOverlayRenderer hudRenderer = new HudAndOverlayRenderer();

    private final Paint bgPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Rect srcRect = new Rect();
    private final RectF dstRect = new RectF();
    private final RectF rect = new RectF();

    public GameRenderer(Context context) {
        this.bgLoader = new BackgroundLoader(context);
        fillPaint.setStyle(Paint.Style.FILL);
        strokePaint.setStyle(Paint.Style.STROKE);
        textPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
    }

    public void release() {
        bgLoader.release();
    }

    public void render(Canvas canvas, GameEngine g, int viewW, int viewH,
                       float scale, float offsetX, float offsetY) {
        GameConfig.ThemePalette theme = g.currentTheme();
        Bitmap bg4k = bgLoader.ensureTheme(theme);

        // 延伸填充長螢幕上下邊緣底色
        canvas.drawColor(theme.seaDeep);

        canvas.save();
        canvas.translate(offsetX, offsetY);
        canvas.scale(scale, scale);
        canvas.clipRect(0f, 0f, GameConfig.WORLD_WIDTH, GameConfig.WORLD_HEIGHT);

        draw4kScenicBackground(canvas, g, theme, bg4k);

        if (g.state == GameConfig.STATE_SELECT) {
            hudRenderer.drawSelectScreen(canvas, g, this, bg4k);
        } else {
            drawPlayfield(canvas, g);
            hudRenderer.drawTopHud(canvas, g);
            hudRenderer.drawTouchControls(canvas, g);

            if (g.fleetWarningTimer > 0f) {
                hudRenderer.drawBannerWarning(canvas, "⚠ 敵主力艦隊突入海面！", 0xFFFFB428, g.frameCount);
            } else if (g.midBossWarningTimer > 0f) {
                hudRenderer.drawBannerWarning(canvas, "⚠ 中型強敵「" + g.currentStage().midBossName + "」逼近！", 0xFFFF7832, g.frameCount);
            } else if (g.state == GameConfig.STATE_BOSS_WARNING) {
                String msg = (g.numPlayers == GameConfig.MODE_2P)
                        ? "⚠ 警告！終極雙大魔王夾擊登場！"
                        : "⚠ 警告！關底大魔王現身！";
                hudRenderer.drawBannerWarning(canvas, msg, 0xFFFF3246, g.frameCount);
            }

            if (g.state == GameConfig.STATE_STAGE_CLEAR) {
                hudRenderer.drawStageClearOverlay(canvas, g);
            } else if (g.state == GameConfig.STATE_PAUSED) {
                hudRenderer.drawPauseOverlay(canvas, g);
            } else if (g.state == GameConfig.STATE_GAME_OVER) {
                hudRenderer.drawGameOverOverlay(canvas, g);
            } else if (g.state == GameConfig.STATE_VICTORY) {
                hudRenderer.drawVictoryOverlay(canvas, g);
            }
        }

        canvas.restore();
    }

    // ==================== 1. 4K (2160x3840) 空拍實境無縫捲動背景 ====================
    private void draw4kScenicBackground(Canvas c, GameEngine g, GameConfig.ThemePalette theme, Bitmap currentBg4k) {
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

    void drawFighterSilhouette(Canvas c, GameConfig.FighterSpec spec, int bank, int frame) {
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
}
