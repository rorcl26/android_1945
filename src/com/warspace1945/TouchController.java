package com.warspace1945;

/**
 * 單人 / 雙人多點觸控控制器 (邏輯座標 540x960，純 Java 無 Android 相依)。
 * 負責追蹤 P1 / P2 拖曳指標、雙擊特技判定、傾斜速度衰減，以及各 UI 狀態點擊分派。
 */
public final class TouchController {
    private final GameEngine engine;

    private int p1DragPointerId = -1;
    private float p1LastTouchX = 0f, p1LastTouchY = 0f;
    private long p1LastTapMs = 0L;
    private float p1LastTapX = -999f, p1LastTapY = -999f;
    private float p1DragVelX = 0f;

    private int p2DragPointerId = -1;
    private float p2LastTouchX = 0f, p2LastTouchY = 0f;
    private long p2LastTapMs = 0L;
    private float p2LastTapX = -999f, p2LastTapY = -999f;
    private float p2DragVelX = 0f;

    public TouchController(GameEngine engine) {
        this.engine = engine;
    }

    public void clearPointers() {
        p1DragPointerId = -1;
        p2DragPointerId = -1;
        p1DragVelX = 0f;
        p2DragVelX = 0f;
        engine.bgSpeedMult = 1.0f;
    }

    public boolean isP1Dragging() {
        return p1DragPointerId != -1;
    }

    public boolean isP2Dragging() {
        return p2DragPointerId != -1;
    }

    public boolean isAnyPointerActive() {
        return p1DragPointerId != -1 || p2DragPointerId != -1;
    }

    public void decayBankVelocity(Entities.Player p, boolean isP1) {
        if (isP1) {
            p1DragVelX *= 0.8f;
            if (Math.abs(p1DragVelX) < 0.4f) p.bankState = 0;
        } else {
            p2DragVelX *= 0.8f;
            if (Math.abs(p2DragVelX) < 0.4f) p.bankState = 0;
        }
    }

    public void onTouchDown(int pointerId, float wx, float wy, long nowMs) {
        if (engine.state == GameConfig.STATE_SELECT) {
            handleSelectTouch(wx, wy);
            return;
        }
        if (engine.state == GameConfig.STATE_PAUSED) {
            handlePauseTouch(wx, wy);
            return;
        }
        if (engine.state == GameConfig.STATE_GAME_OVER) {
            handleGameOverTouch(wx, wy);
            return;
        }
        if (engine.state == GameConfig.STATE_VICTORY) {
            handleVictoryTouch(wx, wy);
            return;
        }
        if (engine.state == GameConfig.STATE_STAGE_CLEAR) {
            return;
        }

        // 頂部 HUD 快捷鈕：靜音 (x=444) / 暫停 (x=504)
        if (wy <= GameConfig.HUD_TOP_HEIGHT) {
            if (wx >= 474f) {
                engine.togglePause();
                return;
            } else if (wx >= 418f) {
                engine.soundMuted = !engine.soundMuted;
                engine.setBgmPlaying(!engine.soundMuted);
                return;
            }
        }

        if (engine.numPlayers == GameConfig.MODE_2P) {
            handleCombatTouchDown2P(pointerId, wx, wy, nowMs);
        } else {
            handleCombatTouchDown1P(pointerId, wx, wy, nowMs);
        }
    }

    public void onTouchMove(int pointerId, float wx, float wy) {
        if (engine.state != GameConfig.STATE_PLAYING && engine.state != GameConfig.STATE_BOSS_WARNING) return;

        if (pointerId == p1DragPointerId && engine.player != null && engine.player.alive) {
            float dx = (wx - p1LastTouchX) * GameConfig.TOUCH_DRAG_GAIN;
            float dy = (wy - p1LastTouchY) * GameConfig.TOUCH_DRAG_GAIN;
            p1LastTouchX = wx;
            p1LastTouchY = wy;
            engine.player.x += dx;
            engine.player.y += dy;
            engine.player.clampPosition();
            p1DragVelX = dx;
            engine.player.bankState = (dx < -1.2f) ? -1 : (dx > 1.2f ? 1 : 0);
            if (dy < -1.8f) engine.bgSpeedMult = 2.1f;
            else if (p2DragPointerId == -1) engine.bgSpeedMult = 1.0f;
        } else if (pointerId == p2DragPointerId && engine.player2 != null && engine.player2.alive) {
            float dx = (wx - p2LastTouchX) * GameConfig.TOUCH_DRAG_GAIN;
            float dy = (wy - p2LastTouchY) * GameConfig.TOUCH_DRAG_GAIN;
            p2LastTouchX = wx;
            p2LastTouchY = wy;
            engine.player2.x += dx;
            engine.player2.y += dy;
            engine.player2.clampPosition();
            p2DragVelX = dx;
            engine.player2.bankState = (dx < -1.2f) ? -1 : (dx > 1.2f ? 1 : 0);
            if (dy < -1.8f) engine.bgSpeedMult = 2.1f;
        }
    }

    public void onTouchUp(int pointerId) {
        if (pointerId == p1DragPointerId) {
            p1DragPointerId = -1;
            p1DragVelX = 0f;
            if (engine.player != null) engine.player.bankState = 0;
        } else if (pointerId == p2DragPointerId) {
            p2DragPointerId = -1;
            p2DragVelX = 0f;
            if (engine.player2 != null) engine.player2.bankState = 0;
        }
        if (p1DragPointerId == -1 && p2DragPointerId == -1) {
            engine.bgSpeedMult = 1.0f;
        }
    }

    private void tryHandleDoubleTap(boolean isP1, Entities.Player target, float wx, float wy, long nowMs) {
        long lastTapMs = isP1 ? p1LastTapMs : p2LastTapMs;
        float lastTapX = isP1 ? p1LastTapX : p2LastTapX;
        float lastTapY = isP1 ? p1LastTapY : p2LastTapY;

        if (nowMs - lastTapMs <= GameConfig.DOUBLE_TAP_WINDOW_MS
                && Math.hypot(wx - lastTapX, wy - lastTapY) <= GameConfig.DOUBLE_TAP_MAX_DIST) {
            if (target != null) target.triggerSpecial(engine.sfxProxy);
            if (isP1) p1LastTapMs = 0L;
            else p2LastTapMs = 0L;
        } else {
            if (isP1) {
                p1LastTapMs = nowMs;
                p1LastTapX = wx;
                p1LastTapY = wy;
            } else {
                p2LastTapMs = nowMs;
                p2LastTapX = wx;
                p2LastTapY = wy;
            }
        }
    }

    private void handleCombatTouchDown1P(int pointerId, float wx, float wy, long nowMs) {
        // 單手特技按鈕
        float sbx = engine.getSkillBtnX();
        float sby = GameConfig.SKILL_BTN_Y;
        if (Math.hypot(wx - sbx, wy - sby) <= GameConfig.SKILL_BTN_RADIUS + 14f) {
            if (engine.player != null) engine.player.triggerSpecial(engine.sfxProxy);
            return;
        }

        // 連射切換按鈕
        float afx = engine.getAutoFireBtnX();
        float afy = GameConfig.AUTOFIRE_BTN_Y;
        if (Math.abs(wx - afx) <= GameConfig.AUTOFIRE_BTN_W * 0.5f + 8f
                && Math.abs(wy - afy) <= GameConfig.AUTOFIRE_BTN_H * 0.5f + 8f) {
            engine.autoFire = !engine.autoFire;
            return;
        }

        // 雙擊畫面任一處觸發特技
        tryHandleDoubleTap(true, engine.player, wx, wy, nowMs);

        if (p1DragPointerId == -1) {
            p1DragPointerId = pointerId;
            p1LastTouchX = wx;
            p1LastTouchY = wy;
            p1DragVelX = 0f;
        }
    }

    private void handleCombatTouchDown2P(int pointerId, float wx, float wy, long nowMs) {
        // 左下 P1 特技 / 陣亡時為 P1 5命復活鈕
        if (Math.hypot(wx - GameConfig.SKILL_BTN_X_P1, wy - GameConfig.SKILL_BTN_Y_2P)
                <= GameConfig.SKILL_BTN_RADIUS_2P + 14f) {
            if (engine.player != null) {
                if (engine.player.alive) engine.player.triggerSpecial(engine.sfxProxy);
                else engine.revivePlayer(1);
            }
            return;
        }
        // 右下 P2 特技 / 陣亡時為 P2 5命復活鈕
        if (Math.hypot(wx - GameConfig.SKILL_BTN_X_P2, wy - GameConfig.SKILL_BTN_Y_2P)
                <= GameConfig.SKILL_BTN_RADIUS_2P + 14f) {
            if (engine.player2 != null) {
                if (engine.player2.alive) engine.player2.triggerSpecial(engine.sfxProxy);
                else engine.revivePlayer(2);
            }
            return;
        }

        // 左右半區多點觸控分配 (左半優先 P1，右半優先 P2)
        boolean p1Can = (engine.player != null && engine.player.alive && p1DragPointerId == -1);
        boolean p2Can = (engine.player2 != null && engine.player2.alive && p2DragPointerId == -1);
        boolean leftSide = (wx < GameConfig.WORLD_WIDTH * 0.5f);

        int assign = 0;
        if (leftSide) {
            if (p1Can) assign = 1;
            else if (p2Can) assign = 2;
        } else {
            if (p2Can) assign = 2;
            else if (p1Can) assign = 1;
        }

        if (assign == 1) {
            tryHandleDoubleTap(true, engine.player, wx, wy, nowMs);
            p1DragPointerId = pointerId;
            p1LastTouchX = wx;
            p1LastTouchY = wy;
            p1DragVelX = 0f;
        } else if (assign == 2) {
            tryHandleDoubleTap(false, engine.player2, wx, wy, nowMs);
            p2DragPointerId = pointerId;
            p2LastTouchX = wx;
            p2LastTouchY = wy;
            p2DragVelX = 0f;
        }
    }

    private void handleSelectTouch(float wx, float wy) {
        // 1. 單人 / 雙人模式切換列 (y = 100..146)
        if (wy >= 100f && wy <= 146f) {
            if (wx >= 28f && wx <= 264f) {
                engine.setNumPlayers(GameConfig.MODE_1P);
                engine.playSfx(GameConfig.SFX_POWERUP);
                return;
            }
            if (wx >= 276f && wx <= GameConfig.WORLD_WIDTH - 28f) {
                engine.setNumPlayers(GameConfig.MODE_2P);
                engine.playSfx(GameConfig.SFX_POWERUP);
                return;
            }
        }

        // 2. 雙人模式 P1 / P2 選機頁籤 (y = 152..184)
        if (engine.numPlayers == GameConfig.MODE_2P && wy >= 152f && wy <= 184f) {
            if (wx >= 28f && wx <= 264f) {
                engine.selectingSlot = 1;
                return;
            }
            if (wx >= 276f && wx <= GameConfig.WORLD_WIDTH - 28f) {
                engine.selectingSlot = 2;
                return;
            }
        }

        // 3. 4 張戰機卡片 (y = 190 + i * 106, height = 96)
        for (int i = 0; i < GameConfig.FIGHTERS.length; i++) {
            float top = 190f + i * 106f;
            if (wx >= 28f && wx <= GameConfig.WORLD_WIDTH - 28f && wy >= top && wy <= top + 96f) {
                if (engine.numPlayers == GameConfig.MODE_1P) {
                    if (engine.selectedFighterIdx == i) {
                        engine.startGame(GameConfig.MODE_1P, engine.selectedFighterIdx, engine.p2FighterIdx, engine.currentStageIdx);
                    } else {
                        engine.selectedFighterIdx = i;
                        engine.playSfx(GameConfig.SFX_POWERUP);
                    }
                } else {
                    // 2P 嚴格遵守 4 選 1 不重複規則
                    if (engine.selectingSlot == 1) {
                        engine.selectedFighterIdx = i;
                        if (engine.p2FighterIdx == engine.selectedFighterIdx) {
                            engine.p2FighterIdx = (engine.selectedFighterIdx + 1) % GameConfig.FIGHTERS.length;
                        }
                        engine.selectingSlot = 2;
                        engine.playSfx(GameConfig.SFX_POWERUP);
                    } else {
                        if (i != engine.selectedFighterIdx) {
                            engine.p2FighterIdx = i;
                            engine.playSfx(GameConfig.SFX_POWERUP);
                        }
                    }
                }
                return;
            }
        }

        // 4. 關卡選擇列 (y = 626..684)
        if (wy >= 626f && wy <= 684f) {
            if (wx >= 28f && wx <= 116f) {
                engine.currentStageIdx = (engine.currentStageIdx - 1 + GameConfig.STAGES.length) % GameConfig.STAGES.length;
                return;
            }
            if (wx >= GameConfig.WORLD_WIDTH - 116f && wx <= GameConfig.WORLD_WIDTH - 28f) {
                engine.currentStageIdx = (engine.currentStageIdx + 1) % GameConfig.STAGES.length;
                return;
            }
        }

        // 5. 設定列 (y = 702..758)
        if (wy >= 702f && wy <= 758f) {
            if (wx >= 28f && wx <= 262f) {
                if (engine.numPlayers == GameConfig.MODE_1P) engine.leftHandMode = !engine.leftHandMode;
                else engine.autoFire = !engine.autoFire;
                return;
            }
            if (wx >= 278f && wx <= GameConfig.WORLD_WIDTH - 28f) {
                engine.soundMuted = !engine.soundMuted;
                return;
            }
        }

        // 6. 底部出擊按鈕 (y = 778..870)
        if (wx >= 40f && wx <= GameConfig.WORLD_WIDTH - 40f && wy >= 778f && wy <= 870f) {
            engine.startGame(engine.numPlayers, engine.selectedFighterIdx, engine.p2FighterIdx, engine.currentStageIdx);
        }
    }

    private void handlePauseTouch(float wx, float wy) {
        if (wx < 80f || wx > GameConfig.WORLD_WIDTH - 80f) return;
        if (wy >= 470f && wy <= 536f) {
            engine.togglePause();
        } else if (wy >= 554f && wy <= 616f) {
            if (engine.numPlayers == GameConfig.MODE_1P) engine.leftHandMode = !engine.leftHandMode;
            else engine.autoFire = !engine.autoFire;
        } else if (wy >= 634f && wy <= 696f) {
            engine.returnToHangar();
        }
    }

    private void handleGameOverTouch(float wx, float wy) {
        if (wx < 64f || wx > GameConfig.WORLD_WIDTH - 64f) return;
        if (wy >= 530f && wy <= 606f) {
            engine.revivePlayer(0);
        } else if (wy >= 626f && wy <= 694f) {
            engine.returnToHangar();
        }
    }

    private void handleVictoryTouch(float wx, float wy) {
        if (wx < 64f || wx > GameConfig.WORLD_WIDTH - 64f) return;
        if (wy >= 550f && wy <= 622f) {
            engine.startGame(engine.numPlayers, engine.selectedFighterIdx, engine.p2FighterIdx, 0);
        } else if (wy >= 642f && wy <= 708f) {
            engine.returnToHangar();
        }
    }
}
