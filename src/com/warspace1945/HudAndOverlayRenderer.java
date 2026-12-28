package com.warspace1945;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;

/**
 * 1945: 二戰空間 - HUD、底部觸控按鈕與各狀態 UI Overlay 渲染器。
 * 包含 Top HUD、雙大魔王血條、1P/2P 觸控按鈕、機庫選單與暫停/結算/勝利畫面。
 */
final class HudAndOverlayRenderer {
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    HudAndOverlayRenderer() {
        fillPaint.setStyle(Paint.Style.FILL);
        strokePaint.setStyle(Paint.Style.STROKE);
        textPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
    }

    // ==================== 3. 頂部 HUD (支援 1P / 2P 與雙大魔王血條) ====================
    void drawTopHud(Canvas c, GameEngine g) {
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
    void drawTouchControls(Canvas c, GameEngine g) {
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
    void drawSelectScreen(Canvas c, GameEngine g, GameRenderer renderer, Bitmap currentBg4k) {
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
            renderer.drawFighterSilhouette(c, sp, 0, g.frameCount);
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

    void drawBannerWarning(Canvas c, String msg, int color, int frame) {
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

    void drawStageClearOverlay(Canvas c, GameEngine g) {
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

    void drawPauseOverlay(Canvas c, GameEngine g) {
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

    void drawGameOverOverlay(Canvas c, GameEngine g) {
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

    void drawVictoryOverlay(Canvas c, GameEngine g) {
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
