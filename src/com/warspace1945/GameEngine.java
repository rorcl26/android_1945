package com.warspace1945;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * 1945: 二戰空間 - 精簡核心引擎 (支援 1P 單手觸控 + 2P 雙人同機多點觸控)
 * 完整包含：20 關推進、4 款不重複選機、5 命與 1/10 扣血、雙色子彈、雙大魔王、
 * 海陸分域(戰艦僅於海面/戰車僅於陸地)、4 向敵機與 5 命即時復活機制。
 */
public final class GameEngine {
    public interface BgmController {
        void onBgmStateChanged(boolean playing);
    }

    public final Random rng;
    public Entities.SoundSink soundSink;
    public BgmController bgmController;

    // 遊戲核心狀態與模式
    public int state = GameConfig.STATE_SELECT;
    public int numPlayers = GameConfig.MODE_1P; // 1=單人單手, 2=雙人協同
    public int selectedFighterIdx = 0;          // P1 選擇的機型 (0..3)
    public int p2FighterIdx = 1;                // P2 選擇的機型 (0..3，必與 P1 不同)
    public int selectingSlot = 1;               // 2P 選機焦點 (1=P1, 2=P2)
    public int currentStageIdx = 0;             // 0..19
    public int score = 0;
    public int highScore = 50000;
    public float stageTime = 0f;
    public float stateTimer = 0f;
    public int frameCount = 0;

    // 觸控偏好與雙指標獨立拖曳狀態
    public boolean leftHandMode = false; // 1P 單手模式：false=右手(特技右下), true=左手(特技左下)
    public boolean autoFire = true;
    public boolean soundMuted = false;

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

    // 4K 實境背景捲動與環境特效
    public float bgScrollY = 0f;
    public float bgSpeedMult = 1.0f;
    public float lightningTimer = 4.0f;
    public float lightningAlpha = 0f;
    public final float[] cloudX = new float[3];
    public final float[] cloudY = new float[3];
    public final float[] cloudW = new float[3];
    public final float[] cloudSpeed = new float[3];

    // 實體集合 (支援雙玩家與雙大魔王)
    public Entities.Player player;
    public Entities.Player player2;
    public final List<Entities.Enemy> enemies = new ArrayList<>();
    public final List<Entities.Tank> tanks = new ArrayList<>();
    public final List<Entities.FleetShip> fleetShips = new ArrayList<>();
    public Entities.MidBoss midBoss;
    public final List<Entities.Boss> bosses = new ArrayList<>();
    public Entities.Boss boss; // 指向首位 Boss 供相容存取
    public final List<Entities.Bullet> playerBullets = new ArrayList<>();
    public final List<Entities.Bullet> enemyBullets = new ArrayList<>();
    public final List<Entities.PowerUp> powerUps = new ArrayList<>();
    public final List<Entities.Particle> particles = new ArrayList<>();

    // 生成計時器與擊墜計數
    public float enemySpawnTimer = 0f;
    public float tankSpawnTimer = 3.0f;
    public float shipSpawnTimer = 9.0f;
    public boolean armadaSpawned = false;
    public float fleetWarningTimer = 0f;
    public boolean midBossSpawned = false;
    public float midBossWarningTimer = 0f;
    public int aerialKillCount = 0;

    private static final int MAX_PARTICLES = 160;
    private static final char[] DROP_POOL = new char[]{'P', 'P', 'P', 'S', 'S', 'L', 'L', 'B', 'W'};

    public GameEngine() {
        this(new Random());
    }

    public GameEngine(long seed) {
        this(new Random(seed));
    }

    public GameEngine(Random rng) {
        this.rng = rng;
        initClouds();
        this.player = new Entities.Player(GameConfig.FIGHTERS[selectedFighterIdx], 1, false);
    }

    private void initClouds() {
        for (int i = 0; i < 3; i++) {
            cloudX[i] = 20f + rng.nextFloat() * (GameConfig.WORLD_WIDTH - 140f);
            cloudY[i] = i * 340f - 80f;
            cloudW[i] = 110f + rng.nextFloat() * 75f;
            cloudSpeed[i] = 1.15f + rng.nextFloat() * 0.55f;
        }
    }

    public GameConfig.StageSpec currentStage() {
        return GameConfig.STAGES[currentStageIdx];
    }

    public GameConfig.ThemePalette currentTheme() {
        return GameConfig.getTheme(currentStage().themeId);
    }

    public float getSkillBtnX() {
        return leftHandMode ? GameConfig.SKILL_BTN_X_LEFT : GameConfig.SKILL_BTN_X_RIGHT;
    }

    public float getAutoFireBtnX() {
        return leftHandMode ? (GameConfig.WORLD_WIDTH - 66f) : 66f;
    }

    public void setNumPlayers(int mode) {
        this.numPlayers = (mode == GameConfig.MODE_2P) ? GameConfig.MODE_2P : GameConfig.MODE_1P;
        this.selectingSlot = 1;
        if (this.p2FighterIdx == this.selectedFighterIdx) {
            this.p2FighterIdx = (this.selectedFighterIdx + 1) % GameConfig.FIGHTERS.length;
        }
    }

    private void playSfx(int id) {
        if (!soundMuted && soundSink != null) {
            soundSink.play(id);
        }
    }

    private void setBgmPlaying(boolean playing) {
        if (bgmController != null) {
            bgmController.onBgmStateChanged(playing && !soundMuted);
        }
    }

    // ==================== 地形判定 (海陸分域) ====================
    public static float clampToSeaLane(float x) {
        if (x < 105f) return 155f;
        if (x > 205f && x <= 270f) return 170f;
        if (x > 270f && x < 335f) return 370f;
        if (x > 435f) return 385f;
        return x;
    }

    public boolean isLandPosition(float x, float y) {
        if ((x >= 92f && x <= 214f) || (x >= 326f && x <= 448f)) {
            return false;
        }
        float wy = y - bgScrollY;
        if (x < 92f) {
            double edge = 58.0 + 26.0 * Math.sin(wy * 0.0065) + 12.0 * Math.cos(wy * 0.014);
            return x < edge;
        }
        if (x > 448f) {
            double edge = 482.0 - 26.0 * Math.sin(wy * 0.0065 + 1.4) - 12.0 * Math.cos(wy * 0.013);
            return x > edge;
        }
        float period = 420f;
        float localY = ((wy % period) + period) % period;
        float dy = (localY - 210f) / 118f;
        float dx = (x - 270f) / 48f;
        return (dx * dx + dy * dy) <= 1.0f;
    }

    // ==================== 遊戲流程控制 ====================
    public void startGame(int fighterIdx, int stageIdx) {
        startGame(GameConfig.MODE_1P, fighterIdx, (fighterIdx + 1) % GameConfig.FIGHTERS.length, stageIdx);
    }

    public void startGame(int mode, int p1Idx, int p2Idx, int stageIdx) {
        this.numPlayers = (mode == GameConfig.MODE_2P) ? GameConfig.MODE_2P : GameConfig.MODE_1P;
        this.selectedFighterIdx = Math.max(0, Math.min(GameConfig.FIGHTERS.length - 1, p1Idx));
        int safeP2 = Math.max(0, Math.min(GameConfig.FIGHTERS.length - 1, p2Idx));
        if (safeP2 == this.selectedFighterIdx) {
            safeP2 = (this.selectedFighterIdx + 1) % GameConfig.FIGHTERS.length;
        }
        this.p2FighterIdx = safeP2;
        this.currentStageIdx = Math.max(0, Math.min(GameConfig.STAGES.length - 1, stageIdx));
        this.score = 0;
        this.aerialKillCount = 0;
        clearTouchPointers();

        boolean is2P = (this.numPlayers == GameConfig.MODE_2P);
        this.player = new Entities.Player(GameConfig.FIGHTERS[this.selectedFighterIdx], 1, is2P);
        this.player2 = is2P ? new Entities.Player(GameConfig.FIGHTERS[this.p2FighterIdx], 2, true) : null;
        loadStage(this.currentStageIdx);
        this.state = GameConfig.STATE_PLAYING;
        setBgmPlaying(true);
    }

    public void loadStage(int stageIdx) {
        this.currentStageIdx = Math.max(0, Math.min(GameConfig.STAGES.length - 1, stageIdx));
        enemies.clear();
        tanks.clear();
        fleetShips.clear();
        playerBullets.clear();
        enemyBullets.clear();
        powerUps.clear();
        midBoss = null;
        bosses.clear();
        boss = null;
        stageTime = 0f;
        stateTimer = 0f;
        enemySpawnTimer = 0.3f;
        tankSpawnTimer = 2.8f;
        shipSpawnTimer = 8.5f;
        armadaSpawned = false;
        fleetWarningTimer = 0f;
        midBossSpawned = false;
        midBossWarningTimer = 0f;
        if (player != null) player.fireTimer = 0f;
        if (player2 != null) player2.fireTimer = 0f;
    }

    private void clearTouchPointers() {
        p1DragPointerId = -1;
        p2DragPointerId = -1;
        p1DragVelX = 0f;
        p2DragVelX = 0f;
        bgSpeedMult = 1.0f;
    }

    public void togglePause() {
        if (state == GameConfig.STATE_PLAYING || state == GameConfig.STATE_BOSS_WARNING) {
            state = GameConfig.STATE_PAUSED;
            clearTouchPointers();
            setBgmPlaying(false);
        } else if (state == GameConfig.STATE_PAUSED) {
            state = GameConfig.STATE_PLAYING;
            setBgmPlaying(true);
        }
    }

    /** 陣亡玩家補滿 5 命與 100 HP 滿血復活 (支援單獨復活或 GameOver 全員復活) */
    public void revivePlayer(int targetPlayerId) {
        boolean revived = false;
        if ((targetPlayerId == 0 || targetPlayerId == 1) && player != null && !player.alive) {
            player.revive(sfxProxy);
            revived = true;
        }
        if ((targetPlayerId == 0 || targetPlayerId == 2) && player2 != null && !player2.alive) {
            player2.revive(sfxProxy);
            revived = true;
        }
        if (revived) {
            enemyBullets.clear();
            if (state == GameConfig.STATE_GAME_OVER) {
                state = GameConfig.STATE_PLAYING;
                setBgmPlaying(true);
            }
        }
    }

    public void revivePlayer() {
        revivePlayer(0);
    }

    public void returnToHangar() {
        highScore = Math.max(highScore, score);
        clearTouchPointers();
        enemies.clear();
        tanks.clear();
        fleetShips.clear();
        playerBullets.clear();
        enemyBullets.clear();
        powerUps.clear();
        particles.clear();
        midBoss = null;
        bosses.clear();
        boss = null;
        state = GameConfig.STATE_SELECT;
        setBgmPlaying(false);
    }

    private boolean isAnyPlayerAlive() {
        return (player != null && player.alive) || (player2 != null && player2.alive);
    }

    public Entities.Player getClosestPlayer(float x, float y) {
        boolean p1Ok = (player != null && player.alive);
        boolean p2Ok = (player2 != null && player2.alive);
        if (p1Ok && p2Ok) {
            return distSq(x, y, player.x, player.y) <= distSq(x, y, player2.x, player2.y) ? player : player2;
        }
        if (p1Ok) return player;
        if (p2Ok) return player2;
        return player;
    }

    private final Entities.SoundSink sfxProxy = new Entities.SoundSink() {
        @Override
        public void play(int sfxId) {
            playSfx(sfxId);
        }
    };

    // ==================== 單人/雙人多點觸控處理 (邏輯座標 540x960) ====================
    public void onTouchDown(int pointerId, float wx, float wy, long nowMs) {
        if (state == GameConfig.STATE_SELECT) {
            handleSelectTouch(wx, wy);
            return;
        }
        if (state == GameConfig.STATE_PAUSED) {
            handlePauseTouch(wx, wy);
            return;
        }
        if (state == GameConfig.STATE_GAME_OVER) {
            handleGameOverTouch(wx, wy);
            return;
        }
        if (state == GameConfig.STATE_VICTORY) {
            handleVictoryTouch(wx, wy);
            return;
        }
        if (state == GameConfig.STATE_STAGE_CLEAR) {
            return;
        }

        // 頂部 HUD 快捷鈕：靜音 (x=444) / 暫停 (x=504)
        if (wy <= GameConfig.HUD_TOP_HEIGHT) {
            if (wx >= 474f) {
                togglePause();
                return;
            } else if (wx >= 418f) {
                soundMuted = !soundMuted;
                setBgmPlaying(!soundMuted);
                return;
            }
        }

        if (numPlayers == GameConfig.MODE_2P) {
            handleCombatTouchDown2P(pointerId, wx, wy, nowMs);
        } else {
            handleCombatTouchDown1P(pointerId, wx, wy, nowMs);
        }
    }

    private void handleCombatTouchDown1P(int pointerId, float wx, float wy, long nowMs) {
        // 單手特技按鈕
        float sbx = getSkillBtnX();
        float sby = GameConfig.SKILL_BTN_Y;
        if (Math.hypot(wx - sbx, wy - sby) <= GameConfig.SKILL_BTN_RADIUS + 14f) {
            if (player != null) player.triggerSpecial(sfxProxy);
            return;
        }

        // 連射切換按鈕
        float afx = getAutoFireBtnX();
        float afy = GameConfig.AUTOFIRE_BTN_Y;
        if (Math.abs(wx - afx) <= GameConfig.AUTOFIRE_BTN_W * 0.5f + 8f
                && Math.abs(wy - afy) <= GameConfig.AUTOFIRE_BTN_H * 0.5f + 8f) {
            autoFire = !autoFire;
            return;
        }

        // 雙擊畫面任一處觸發特技
        if (nowMs - p1LastTapMs <= GameConfig.DOUBLE_TAP_WINDOW_MS
                && Math.hypot(wx - p1LastTapX, wy - p1LastTapY) <= GameConfig.DOUBLE_TAP_MAX_DIST) {
            if (player != null) player.triggerSpecial(sfxProxy);
            p1LastTapMs = 0L;
        } else {
            p1LastTapMs = nowMs;
            p1LastTapX = wx;
            p1LastTapY = wy;
        }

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
            if (player != null) {
                if (player.alive) player.triggerSpecial(sfxProxy);
                else revivePlayer(1);
            }
            return;
        }
        // 右下 P2 特技 / 陣亡時為 P2 5命復活鈕
        if (Math.hypot(wx - GameConfig.SKILL_BTN_X_P2, wy - GameConfig.SKILL_BTN_Y_2P)
                <= GameConfig.SKILL_BTN_RADIUS_2P + 14f) {
            if (player2 != null) {
                if (player2.alive) player2.triggerSpecial(sfxProxy);
                else revivePlayer(2);
            }
            return;
        }

        // 左右半區多點觸控分配 (左半優先 P1，右半優先 P2)
        boolean p1Can = (player != null && player.alive && p1DragPointerId == -1);
        boolean p2Can = (player2 != null && player2.alive && p2DragPointerId == -1);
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
            if (nowMs - p1LastTapMs <= GameConfig.DOUBLE_TAP_WINDOW_MS
                    && Math.hypot(wx - p1LastTapX, wy - p1LastTapY) <= GameConfig.DOUBLE_TAP_MAX_DIST) {
                player.triggerSpecial(sfxProxy);
                p1LastTapMs = 0L;
            } else {
                p1LastTapMs = nowMs;
                p1LastTapX = wx;
                p1LastTapY = wy;
            }
            p1DragPointerId = pointerId;
            p1LastTouchX = wx;
            p1LastTouchY = wy;
            p1DragVelX = 0f;
        } else if (assign == 2) {
            if (nowMs - p2LastTapMs <= GameConfig.DOUBLE_TAP_WINDOW_MS
                    && Math.hypot(wx - p2LastTapX, wy - p2LastTapY) <= GameConfig.DOUBLE_TAP_MAX_DIST) {
                player2.triggerSpecial(sfxProxy);
                p2LastTapMs = 0L;
            } else {
                p2LastTapMs = nowMs;
                p2LastTapX = wx;
                p2LastTapY = wy;
            }
            p2DragPointerId = pointerId;
            p2LastTouchX = wx;
            p2LastTouchY = wy;
            p2DragVelX = 0f;
        }
    }

    public void onTouchMove(int pointerId, float wx, float wy) {
        if (state != GameConfig.STATE_PLAYING && state != GameConfig.STATE_BOSS_WARNING) return;

        if (pointerId == p1DragPointerId && player != null && player.alive) {
            float dx = (wx - p1LastTouchX) * GameConfig.TOUCH_DRAG_GAIN;
            float dy = (wy - p1LastTouchY) * GameConfig.TOUCH_DRAG_GAIN;
            p1LastTouchX = wx;
            p1LastTouchY = wy;
            player.x += dx;
            player.y += dy;
            player.clampPosition();
            p1DragVelX = dx;
            player.bankState = (dx < -1.2f) ? -1 : (dx > 1.2f ? 1 : 0);
            if (dy < -1.8f) bgSpeedMult = 2.1f;
            else if (p2DragPointerId == -1) bgSpeedMult = 1.0f;
        } else if (pointerId == p2DragPointerId && player2 != null && player2.alive) {
            float dx = (wx - p2LastTouchX) * GameConfig.TOUCH_DRAG_GAIN;
            float dy = (wy - p2LastTouchY) * GameConfig.TOUCH_DRAG_GAIN;
            p2LastTouchX = wx;
            p2LastTouchY = wy;
            player2.x += dx;
            player2.y += dy;
            player2.clampPosition();
            p2DragVelX = dx;
            player2.bankState = (dx < -1.2f) ? -1 : (dx > 1.2f ? 1 : 0);
            if (dy < -1.8f) bgSpeedMult = 2.1f;
        }
    }

    public void onTouchUp(int pointerId) {
        if (pointerId == p1DragPointerId) {
            p1DragPointerId = -1;
            p1DragVelX = 0f;
            if (player != null) player.bankState = 0;
        } else if (pointerId == p2DragPointerId) {
            p2DragPointerId = -1;
            p2DragVelX = 0f;
            if (player2 != null) player2.bankState = 0;
        }
        if (p1DragPointerId == -1 && p2DragPointerId == -1) {
            bgSpeedMult = 1.0f;
        }
    }

    private void handleSelectTouch(float wx, float wy) {
        // 1. 單人 / 雙人模式切換列 (y = 100..146)
        if (wy >= 100f && wy <= 146f) {
            if (wx >= 28f && wx <= 264f) {
                setNumPlayers(GameConfig.MODE_1P);
                playSfx(GameConfig.SFX_POWERUP);
                return;
            }
            if (wx >= 276f && wx <= GameConfig.WORLD_WIDTH - 28f) {
                setNumPlayers(GameConfig.MODE_2P);
                playSfx(GameConfig.SFX_POWERUP);
                return;
            }
        }

        // 2. 雙人模式 P1 / P2 選機頁籤 (y = 152..184)
        if (numPlayers == GameConfig.MODE_2P && wy >= 152f && wy <= 184f) {
            if (wx >= 28f && wx <= 264f) {
                selectingSlot = 1;
                return;
            }
            if (wx >= 276f && wx <= GameConfig.WORLD_WIDTH - 28f) {
                selectingSlot = 2;
                return;
            }
        }

        // 3. 4 張戰機卡片 (y = 190 + i * 106, height = 96)
        for (int i = 0; i < GameConfig.FIGHTERS.length; i++) {
            float top = 190f + i * 106f;
            if (wx >= 28f && wx <= GameConfig.WORLD_WIDTH - 28f && wy >= top && wy <= top + 96f) {
                if (numPlayers == GameConfig.MODE_1P) {
                    if (selectedFighterIdx == i) {
                        startGame(GameConfig.MODE_1P, selectedFighterIdx, p2FighterIdx, currentStageIdx);
                    } else {
                        selectedFighterIdx = i;
                        playSfx(GameConfig.SFX_POWERUP);
                    }
                } else {
                    // 2P 嚴格遵守 4 選 1 不重複規則
                    if (selectingSlot == 1) {
                        selectedFighterIdx = i;
                        if (p2FighterIdx == selectedFighterIdx) {
                            p2FighterIdx = (selectedFighterIdx + 1) % GameConfig.FIGHTERS.length;
                        }
                        selectingSlot = 2;
                        playSfx(GameConfig.SFX_POWERUP);
                    } else {
                        if (i != selectedFighterIdx) {
                            p2FighterIdx = i;
                            playSfx(GameConfig.SFX_POWERUP);
                        }
                    }
                }
                return;
            }
        }

        // 4. 關卡選擇列 (y = 626..684)
        if (wy >= 626f && wy <= 684f) {
            if (wx >= 28f && wx <= 116f) {
                currentStageIdx = (currentStageIdx - 1 + GameConfig.STAGES.length) % GameConfig.STAGES.length;
                return;
            }
            if (wx >= GameConfig.WORLD_WIDTH - 116f && wx <= GameConfig.WORLD_WIDTH - 28f) {
                currentStageIdx = (currentStageIdx + 1) % GameConfig.STAGES.length;
                return;
            }
        }

        // 5. 設定列 (y = 702..758)
        if (wy >= 702f && wy <= 758f) {
            if (wx >= 28f && wx <= 262f) {
                if (numPlayers == GameConfig.MODE_1P) leftHandMode = !leftHandMode;
                else autoFire = !autoFire;
                return;
            }
            if (wx >= 278f && wx <= GameConfig.WORLD_WIDTH - 28f) {
                soundMuted = !soundMuted;
                return;
            }
        }

        // 6. 底部出擊按鈕 (y = 778..870)
        if (wx >= 40f && wx <= GameConfig.WORLD_WIDTH - 40f && wy >= 778f && wy <= 870f) {
            startGame(numPlayers, selectedFighterIdx, p2FighterIdx, currentStageIdx);
        }
    }

    private void handlePauseTouch(float wx, float wy) {
        if (wx < 80f || wx > GameConfig.WORLD_WIDTH - 80f) return;
        if (wy >= 470f && wy <= 536f) {
            togglePause();
        } else if (wy >= 554f && wy <= 616f) {
            if (numPlayers == GameConfig.MODE_1P) leftHandMode = !leftHandMode;
            else autoFire = !autoFire;
        } else if (wy >= 634f && wy <= 696f) {
            returnToHangar();
        }
    }

    private void handleGameOverTouch(float wx, float wy) {
        if (wx < 64f || wx > GameConfig.WORLD_WIDTH - 64f) return;
        if (wy >= 530f && wy <= 606f) {
            revivePlayer(0);
        } else if (wy >= 626f && wy <= 694f) {
            returnToHangar();
        }
    }

    private void handleVictoryTouch(float wx, float wy) {
        if (wx < 64f || wx > GameConfig.WORLD_WIDTH - 64f) return;
        if (wy >= 550f && wy <= 622f) {
            startGame(numPlayers, selectedFighterIdx, p2FighterIdx, 0);
        } else if (wy >= 642f && wy <= 708f) {
            returnToHangar();
        }
    }

    // ==================== 每幀邏輯更新 ====================
    public void update(float dt) {
        if (dt <= 0f) return;
        if (dt > 0.05f) dt = 0.05f;
        if (state == GameConfig.STATE_PAUSED) return;

        frameCount++;
        updateBackground(dt);
        updateParticles(dt);

        if (state == GameConfig.STATE_SELECT || state == GameConfig.STATE_GAME_OVER || state == GameConfig.STATE_VICTORY) {
            return;
        }

        if (state == GameConfig.STATE_STAGE_CLEAR) {
            playerBullets.clear();
            enemyBullets.clear();
            stateTimer -= dt;
            if (stateTimer <= 0f) {
                if (currentStageIdx + 1 < GameConfig.STAGES.length) {
                    loadStage(currentStageIdx + 1);
                    state = GameConfig.STATE_PLAYING;
                } else {
                    highScore = Math.max(highScore, score);
                    state = GameConfig.STATE_VICTORY;
                    setBgmPlaying(false);
                }
            }
            return;
        }

        stageTime += dt;
        GameConfig.StageSpec st = currentStage();

        updatePlayerUnit(player, p1DragPointerId, dt, true);
        if (player2 != null) {
            updatePlayerUnit(player2, p2DragPointerId, dt, false);
        }
        if (p1DragPointerId == -1 && p2DragPointerId == -1) {
            bgSpeedMult += (1.0f - bgSpeedMult) * Math.min(1f, dt * 6f);
        }

        // BOSS 登場觸發 (1P 單大魔王 / 2P 雙大魔王)
        if (stageTime >= st.spawnDuration && bosses.isEmpty()) {
            state = GameConfig.STATE_BOSS_WARNING;
            stateTimer = 2.4f;
            if (numPlayers == GameConfig.MODE_2P) {
                Entities.Boss b1 = new Entities.Boss(st, 1, true);
                Entities.Boss b2 = new Entities.Boss(st, 2, true);
                bosses.add(b1);
                bosses.add(b2);
                boss = b1;
            } else {
                Entities.Boss b1 = new Entities.Boss(st, 1, false);
                bosses.add(b1);
                boss = b1;
            }
            playSfx(GameConfig.SFX_BOSS_ALERT);
        }
        if (state == GameConfig.STATE_BOSS_WARNING) {
            stateTimer -= dt;
            if (stateTimer <= 0f) state = GameConfig.STATE_PLAYING;
        }

        boolean anyBossEntering = false;
        for (int i = 0; i < bosses.size(); i++) {
            if (bosses.get(i).entering) anyBossEntering = true;
        }
        if (bosses.isEmpty() || anyBossEntering) {
            spawnWaves(dt, st);
        }

        // 更新空戰敵機
        for (int i = 0; i < enemies.size(); i++) {
            Entities.Enemy e = enemies.get(i);
            e.update(dt);
            if (e.alive) {
                Entities.Player tgt = getClosestPlayer(e.x, e.y);
                float px = (tgt != null) ? tgt.x : GameConfig.WORLD_WIDTH * 0.5f;
                float py = (tgt != null) ? tgt.y : GameConfig.WORLD_HEIGHT - 160f;
                e.checkShoot(dt, px, py, enemyBullets, rng);
                if (e.isSmoking && frameCount % 5 == 0) {
                    addParticle(e.x, e.y, (rng.nextFloat() - 0.5f) * 0.4f, -0.8f, 4.5f, 0.35f, 0xFF3A3A40, false);
                }
            }
        }

        // 更新陸地裝甲戰車
        float terrainScrollDelta = 56f * bgSpeedMult * dt;
        for (int i = 0; i < tanks.size(); i++) {
            Entities.Tank t = tanks.get(i);
            t.flashTimer = Math.max(0f, t.flashTimer - dt);
            float anchoredY = t.y + terrainScrollDelta;
            float driveY = anchoredY + t.speed * dt * 60f;
            if (isLandPosition(t.x, driveY)) t.y = driveY;
            else if (isLandPosition(t.x, anchoredY)) t.y = anchoredY;
            if (t.y > GameConfig.WORLD_HEIGHT + 48f) {
                t.alive = false;
                continue;
            }
            Entities.Player tgt = getClosestPlayer(t.x, t.y);
            float px = (tgt != null) ? tgt.x : GameConfig.WORLD_WIDTH * 0.5f;
            float py = (tgt != null) ? tgt.y : GameConfig.WORLD_HEIGHT - 160f;
            float desired = (float) Math.toDegrees(Math.atan2(py - t.y, px - t.x));
            float diff = ((desired - t.turretAngle + 180f) % 360f + 360f) % 360f - 180f;
            t.turretAngle += Math.max(-5f, Math.min(5f, diff));

            if (t.y >= 40f && t.y <= GameConfig.WORLD_HEIGHT - 80f) {
                t.fireTimer -= dt;
                if (t.fireTimer <= 0f) {
                    t.fireTimer = (1.9f + rng.nextFloat() * 1.1f) / Math.max(0.2f, t.bulletMult);
                    double rad = Math.toRadians(t.turretAngle);
                    float spd = 4.6f * Math.max(0.2f, t.bulletMult);
                    enemyBullets.add(Entities.Bullet.enemy(
                            t.x + (float) Math.cos(rad) * 14f,
                            t.y + (float) Math.sin(rad) * 14f,
                            (float) Math.cos(rad) * spd,
                            (float) Math.sin(rad) * spd,
                            Entities.Bullet.TYPE_TANK_SHELL));
                }
            }
        }

        // 更新海面聯合艦隊
        if (fleetWarningTimer > 0f) fleetWarningTimer = Math.max(0f, fleetWarningTimer - dt);
        for (int i = 0; i < fleetShips.size(); i++) {
            Entities.FleetShip s = fleetShips.get(i);
            s.flashTimer = Math.max(0f, s.flashTimer - dt);
            if (s.sinking) {
                s.sinkTimer += dt;
                s.y += s.speed * 0.3f * dt * 60f;
                if (s.sinkTimer > 2.0f) s.alive = false;
                continue;
            }
            s.y += s.speed * dt * 60f;
            if (s.y > GameConfig.WORLD_HEIGHT + s.length) {
                s.alive = false;
                continue;
            }
            if (s.y >= 40f && s.y <= GameConfig.WORLD_HEIGHT - 90f) {
                Entities.Player tgt = getClosestPlayer(s.x, s.y);
                float px = (tgt != null) ? tgt.x : GameConfig.WORLD_WIDTH * 0.5f;
                float py = (tgt != null) ? tgt.y : GameConfig.WORLD_HEIGHT - 160f;
                s.fireTimer -= dt;
                if (s.fireTimer <= 0f) {
                    float safe = Math.max(0.2f, s.bulletMult);
                    s.fireTimer = (1.6f + rng.nextFloat() * 1.0f) / safe;
                    double ang = Math.atan2(py - s.y, px - s.x);
                    float spd = 4.5f * safe;
                    int shots = (s.shipType >= Entities.FleetShip.SHIP_BATTLESHIP) ? 3 : 1;
                    for (int k = 0; k < shots; k++) {
                        double cur = ang + (k - (shots - 1) * 0.5) * 0.22;
                        enemyBullets.add(Entities.Bullet.enemy(
                                s.x, s.y + 10f,
                                (float) Math.cos(cur) * spd,
                                (float) Math.sin(cur) * spd,
                                shots > 1 ? Entities.Bullet.TYPE_BOSS_HEAVY : Entities.Bullet.TYPE_ENEMY));
                    }
                }
                if (s.shipType == Entities.FleetShip.SHIP_CARRIER) {
                    s.launchTimer -= dt;
                    if (s.launchTimer <= 0f) {
                        s.launchTimer = 3.8f;
                        enemies.add(new Entities.Enemy(s.x, s.y, Entities.Enemy.KIND_SCOUT,
                                Entities.Enemy.DIR_TOP, Entities.Enemy.PAT_SINE, 3.3f, st.bulletSpeedMult, rng));
                    }
                }
            }
        }

        // 更新中型大魔王
        if (midBossWarningTimer > 0f) midBossWarningTimer = Math.max(0f, midBossWarningTimer - dt);
        if (midBoss != null) {
            midBoss.update(dt);
            if (midBoss.alive) {
                Entities.Player tgt = getClosestPlayer(midBoss.x, midBoss.y);
                float px = (tgt != null) ? tgt.x : GameConfig.WORLD_WIDTH * 0.5f;
                float py = (tgt != null) ? tgt.y : GameConfig.WORLD_HEIGHT - 160f;
                midBoss.attack(dt, px, py, enemyBullets);
            } else {
                midBoss = null;
            }
        }

        // 更新所有關底大魔王 (1P 一隻 / 2P 兩隻)
        for (int i = 0; i < bosses.size(); i++) {
            Entities.Boss bObj = bosses.get(i);
            bObj.update(dt);
            if (bObj.alive) {
                Entities.Player tgt = getClosestPlayer(bObj.x, bObj.y);
                float px = (tgt != null) ? tgt.x : GameConfig.WORLD_WIDTH * 0.5f;
                float py = (tgt != null) ? tgt.y : GameConfig.WORLD_HEIGHT - 160f;
                bObj.attack(dt, px, py, enemyBullets);
            }
        }

        // 更新我方與敵方子彈
        for (int i = 0; i < playerBullets.size(); i++) {
            Entities.Bullet b = playerBullets.get(i);
            if (b.homing && (b.target == null || !b.target.isAliveTarget())) {
                b.target = findClosestTarget(b.x, b.y);
            }
            b.update(dt);
        }
        for (int i = 0; i < enemyBullets.size(); i++) {
            enemyBullets.get(i).update(dt);
        }

        // 更新寶物 (向最近存活玩家磁吸)
        for (int i = 0; i < powerUps.size(); i++) {
            Entities.PowerUp pu = powerUps.get(i);
            Entities.Player tgt = getClosestPlayer(pu.x, pu.y);
            boolean hasP = (tgt != null && tgt.alive);
            pu.update(dt, hasP ? tgt.x : 0f, hasP ? tgt.y : 0f, hasP);
        }

        handleCollisions();
        pruneDead();
    }

    private void updatePlayerUnit(Entities.Player p, int ptrId, float dt, boolean isP1) {
        if (p == null || !p.alive) return;
        p.update(dt);
        if (ptrId == -1) {
            p.bankState = 0;
        } else {
            if (isP1) {
                p1DragVelX *= 0.8f;
                if (Math.abs(p1DragVelX) < 0.4f) p.bankState = 0;
            } else {
                p2DragVelX *= 0.8f;
                if (Math.abs(p2DragVelX) < 0.4f) p.bankState = 0;
            }
        }
        if (frameCount % 3 == 0) {
            int flameCol = p.performingSpecial
                    ? (isP1 ? 0xFF55E6FF : 0xFFFF70E0)
                    : (isP1 ? 0xFFFFB040 : 0xFF50FF98);
            addParticle(p.x - 7f, p.y + 18f, 0f, 2.2f, 3.0f, 0.16f, flameCol, false);
            addParticle(p.x + 7f, p.y + 18f, 0f, 2.2f, 3.0f, 0.16f, flameCol, false);
        }
        if (autoFire || ptrId != -1) {
            Entities.Targetable closest = findClosestTarget(p.x, p.y);
            p.shoot(closest, playerBullets, sfxProxy);
        }
    }

    private void updateBackground(float dt) {
        bgScrollY += 56f * bgSpeedMult * dt;
        for (int i = 0; i < 3; i++) {
            cloudY[i] += 56f * bgSpeedMult * cloudSpeed[i] * dt;
            if (cloudY[i] > GameConfig.WORLD_HEIGHT + 120f) {
                cloudY[i] = -120f - rng.nextFloat() * 140f;
                cloudX[i] = 10f + rng.nextFloat() * (GameConfig.WORLD_WIDTH - 130f);
            }
        }
        if (currentTheme().hasLightning) {
            lightningTimer -= dt;
            if (lightningTimer <= 0f) {
                lightningTimer = 3.5f + rng.nextFloat() * 4.5f;
                lightningAlpha = 135f;
            }
            if (lightningAlpha > 0f) lightningAlpha = Math.max(0f, lightningAlpha - 360f * dt);
        } else {
            lightningAlpha = 0f;
        }
    }

    private void spawnWaves(float dt, GameConfig.StageSpec st) {
        boolean is2P = (numPlayers == GameConfig.MODE_2P);

        // 1. 主力艦隊與巡邏艦
        if (!armadaSpawned && stageTime >= st.spawnDuration * 0.38f) {
            armadaSpawned = true;
            fleetWarningTimer = 2.6f;
            playSfx(GameConfig.SFX_BOSS_ALERT);
            fleetShips.add(new Entities.FleetShip(155f, -90f, Entities.FleetShip.SHIP_BATTLESHIP, 0.9f, st.bulletSpeedMult, rng));
            fleetShips.add(new Entities.FleetShip(385f, -140f, Entities.FleetShip.SHIP_CARRIER, 0.85f, st.bulletSpeedMult, rng));
        }
        shipSpawnTimer -= dt;
        if (shipSpawnTimer <= 0f) {
            shipSpawnTimer = (9.0f + rng.nextFloat() * 5.0f) * (is2P ? 0.7f : 1.0f);
            float sx = rng.nextBoolean() ? (125f + rng.nextFloat() * 65f) : (350f + rng.nextFloat() * 65f);
            int[] pool = {Entities.FleetShip.SHIP_GUNBOAT, Entities.FleetShip.SHIP_CRUISER, Entities.FleetShip.SHIP_BATTLESHIP};
            fleetShips.add(new Entities.FleetShip(sx, -80f, pool[rng.nextInt(pool.length)], 1.0f, st.bulletSpeedMult, rng));
        }

        // 2. 中型大魔王
        if (!midBossSpawned && stageTime >= st.midBossTime && midBoss == null) {
            midBossSpawned = true;
            midBoss = new Entities.MidBoss(st);
            midBossWarningTimer = 2.5f;
            playSfx(GameConfig.SFX_BOSS_ALERT);
        }

        // 3. 陸地裝甲戰車 (2P 數量加倍)
        tankSpawnTimer -= dt;
        if (tankSpawnTimer <= 0f) {
            tankSpawnTimer = (3.2f + rng.nextFloat() * 2.2f) * (is2P ? 0.65f : 1.0f);
            int tCount = is2P ? 2 : 1;
            for (int k = 0; k < tCount; k++) {
                float[] candidateX = {245f + rng.nextFloat() * 50f, 20f + rng.nextFloat() * 35f, 485f + rng.nextFloat() * 35f};
                float tx = candidateX[rng.nextInt(candidateX.length)];
                if (isLandPosition(tx, -25f - k * 25f)) {
                    tanks.add(new Entities.Tank(tx, -25f - k * 25f, 0.95f + rng.nextFloat() * 0.35f, st.bulletSpeedMult, rng));
                }
            }
        }

        // 4. 畫面保底敵機數 (1P 保底 4 架 / 2P 保底加倍至 8 架)
        int minAir = is2P ? 8 : 4;
        int airCount = 0;
        for (int i = 0; i < enemies.size(); i++) {
            if (enemies.get(i).alive && enemies.get(i).kind != Entities.Enemy.KIND_DESTROYER) airCount++;
        }
        if (airCount < minAir) {
            spawnAirEnemy(st, 1);
        }

        // 5. 常規波次 (2P 編隊數量與頻率加倍)
        enemySpawnTimer -= dt;
        if (enemySpawnTimer <= 0f) {
            float rateFactor = is2P ? 0.55f : 1.0f;
            enemySpawnTimer = ((1.15f + rng.nextFloat() * 0.95f) / Math.max(0.5f, st.enemyDensity)) * rateFactor;
            spawnAirEnemy(st, (1 + rng.nextInt(2)) * (is2P ? 2 : 1));
        }
    }

    private void spawnAirEnemy(GameConfig.StageSpec st, int count) {
        int roll = rng.nextInt(100);
        int kind;
        if (roll < 44) kind = Entities.Enemy.KIND_SCOUT;
        else if (roll < 74) kind = Entities.Enemy.KIND_INTERCEPTOR;
        else if (roll < 90) kind = Entities.Enemy.KIND_BOMBER;
        else kind = Entities.Enemy.KIND_GUNSHIP;

        int dRoll = rng.nextInt(100);
        int dir;
        if (dRoll < 45) dir = Entities.Enemy.DIR_TOP;
        else if (dRoll < 68) dir = Entities.Enemy.DIR_BOTTOM;
        else if (dRoll < 84) dir = Entities.Enemy.DIR_LEFT;
        else dir = Entities.Enemy.DIR_RIGHT;

        int pat = rng.nextInt(4);
        float spd = 2.6f + rng.nextFloat() * 1.2f;

        for (int i = 0; i < count; i++) {
            float sx, sy;
            if (dir == Entities.Enemy.DIR_TOP) {
                sx = 50f + rng.nextFloat() * (GameConfig.WORLD_WIDTH - 100f);
                sy = -36f - i * 32f;
            } else if (dir == Entities.Enemy.DIR_BOTTOM) {
                sx = 50f + rng.nextFloat() * (GameConfig.WORLD_WIDTH - 100f);
                sy = GameConfig.WORLD_HEIGHT + 36f + i * 32f;
            } else if (dir == Entities.Enemy.DIR_LEFT) {
                sx = -36f - i * 32f;
                sy = 120f + rng.nextFloat() * (GameConfig.WORLD_HEIGHT - 340f);
            } else {
                sx = GameConfig.WORLD_WIDTH + 36f + i * 32f;
                sy = 120f + rng.nextFloat() * (GameConfig.WORLD_HEIGHT - 340f);
            }
            enemies.add(new Entities.Enemy(sx, sy, kind, dir, pat, spd, st.bulletSpeedMult, rng));
        }
    }

    private boolean isInPlayfield(float x, float y, float r) {
        return x >= -r && x <= GameConfig.WORLD_WIDTH + r && y >= -r && y <= GameConfig.WORLD_HEIGHT + r;
    }

    public Entities.Targetable findClosestTarget(float x, float y) {
        Entities.Targetable best = null;
        float bestDist = Float.MAX_VALUE;

        if (midBoss != null && midBoss.isAliveTarget()) {
            float d = distSq(x, y, midBoss.x, midBoss.y);
            if (d < bestDist) { bestDist = d; best = midBoss; }
        }
        for (int i = 0; i < bosses.size(); i++) {
            Entities.Boss bObj = bosses.get(i);
            if (bObj.isAliveTarget()) {
                float d = distSq(x, y, bObj.x, bObj.y);
                if (d < bestDist) { bestDist = d; best = bObj; }
            }
        }
        for (int i = 0; i < enemies.size(); i++) {
            Entities.Enemy e = enemies.get(i);
            if (e.alive && isInPlayfield(e.x, e.y, e.radius)) {
                float d = distSq(x, y, e.x, e.y);
                if (d < bestDist) { bestDist = d; best = e; }
            }
        }
        for (int i = 0; i < tanks.size(); i++) {
            Entities.Tank t = tanks.get(i);
            if (t.alive && isInPlayfield(t.x, t.y, t.radius)) {
                float d = distSq(x, y, t.x, t.y);
                if (d < bestDist) { bestDist = d; best = t; }
            }
        }
        for (int i = 0; i < fleetShips.size(); i++) {
            Entities.FleetShip s = fleetShips.get(i);
            if (s.isAliveTarget() && isInPlayfield(s.x, s.y, s.radius)) {
                float d = distSq(x, y, s.x, s.y);
                if (d < bestDist) { bestDist = d; best = s; }
            }
        }
        return best;
    }

    private void onEnemyKilled(float x, float y, boolean countsForDrop) {
        enemySpawnTimer = Math.max(0.08f, enemySpawnTimer - 0.35f);
        if (countsForDrop) {
            aerialKillCount++;
            if (aerialKillCount % 5 == 0) {
                char drop = DROP_POOL[rng.nextInt(DROP_POOL.length)];
                powerUps.add(new Entities.PowerUp(x, y, drop, rng));
            }
        }
    }

    private void triggerTacticalBomb(Entities.Player origin) {
        for (int i = 0; i < enemyBullets.size(); i++) {
            Entities.Bullet eb = enemyBullets.get(i);
            if (eb.alive) {
                eb.alive = false;
                addHitSparks(eb.x, eb.y, 0xFFFFDC78);
            }
        }
        enemyBullets.clear();

        float cx = (origin != null) ? origin.x : GameConfig.WORLD_WIDTH * 0.5f;
        float cy = (origin != null) ? Math.max(200f, origin.y - 160f) : GameConfig.WORLD_HEIGHT * 0.5f;
        addExplosion(cx, cy, 2.4f);
        playSfx(GameConfig.SFX_EXPLOSION);

        for (int i = 0; i < enemies.size(); i++) {
            Entities.Enemy e = enemies.get(i);
            if (e.alive && isInPlayfield(e.x, e.y, 30f) && e.takeDamage(120)) {
                score += e.score;
                addExplosion(e.x, e.y, 1.0f);
                onEnemyKilled(e.x, e.y, e.kind != Entities.Enemy.KIND_DESTROYER);
            }
        }
        for (int i = 0; i < tanks.size(); i++) {
            Entities.Tank t = tanks.get(i);
            if (t.alive && isInPlayfield(t.x, t.y, 30f) && t.takeDamage(120, sfxProxy)) {
                score += t.score;
                addExplosion(t.x, t.y, 1.2f);
            }
        }
        for (int i = 0; i < fleetShips.size(); i++) {
            Entities.FleetShip s = fleetShips.get(i);
            if (s.isAliveTarget() && isInPlayfield(s.x, s.y, 60f) && s.takeDamage(120, sfxProxy)) {
                score += s.score;
                addExplosion(s.x, s.y, 1.8f);
                powerUps.add(new Entities.PowerUp(s.x, s.y, DROP_POOL[rng.nextInt(DROP_POOL.length)], rng));
            }
        }
        if (midBoss != null && midBoss.isAliveTarget() && midBoss.takeDamage(180, sfxProxy)) {
            onMidBossDefeated();
        }
        for (int i = 0; i < bosses.size(); i++) {
            Entities.Boss bObj = bosses.get(i);
            if (bObj.isAliveTarget() && bObj.takeDamage(180, sfxProxy)) {
                onOneBossDefeated(bObj);
            }
        }
    }

    private void onMidBossDefeated() {
        score += 8000 + currentStageIdx * 500;
        addExplosion(midBoss.x, midBoss.y, 2.3f);
        powerUps.add(new Entities.PowerUp(midBoss.x - 24f, midBoss.y, 'L', rng));
        powerUps.add(new Entities.PowerUp(midBoss.x, midBoss.y, 'P', rng));
        powerUps.add(new Entities.PowerUp(midBoss.x + 24f, midBoss.y, 'S', rng));
    }

    private void onOneBossDefeated(Entities.Boss bObj) {
        score += 5000 + currentStageIdx * 1000;
        highScore = Math.max(highScore, score);
        addExplosion(bObj.x, bObj.y, 3.0f);
        boolean allDead = true;
        for (int i = 0; i < bosses.size(); i++) {
            Entities.Boss other = bosses.get(i);
            if (other.alive && !other.defeated) {
                allDead = false;
                break;
            }
        }
        if (allDead) {
            playSfx(GameConfig.SFX_VICTORY);
            state = GameConfig.STATE_STAGE_CLEAR;
            stateTimer = 3.2f;
            playerBullets.clear();
            enemyBullets.clear();
        }
    }

    private void handleCollisions() {
        // 1. 玩家子彈 vs 敵軍
        for (int i = 0; i < playerBullets.size(); i++) {
            Entities.Bullet b = playerBullets.get(i);
            if (!b.alive) continue;

            for (int j = 0; j < enemies.size(); j++) {
                Entities.Enemy e = enemies.get(j);
                if (!e.alive || !isInPlayfield(e.x, e.y, e.radius)) continue;
                float r = b.radius + e.radius;
                if (distSq(b.x, b.y, e.x, e.y) < r * r) {
                    b.alive = false;
                    addHitSparks(b.x, b.y, b.playerId == 2 ? 0xFF50FF98 : 0xFFFFE666);
                    if (e.takeDamage(b.damage)) {
                        score += e.score;
                        addExplosion(e.x, e.y, 1.0f);
                        playSfx(e.kind == Entities.Enemy.KIND_DESTROYER ? GameConfig.SFX_SHIP_EXPLOSION : GameConfig.SFX_EXPLOSION);
                        onEnemyKilled(e.x, e.y, e.kind != Entities.Enemy.KIND_DESTROYER);
                    }
                    break;
                }
            }
            if (!b.alive) continue;

            for (int j = 0; j < tanks.size(); j++) {
                Entities.Tank t = tanks.get(j);
                if (!t.alive || !isInPlayfield(t.x, t.y, t.radius)) continue;
                float r = b.radius + t.radius;
                if (distSq(b.x, b.y, t.x, t.y) < r * r) {
                    b.alive = false;
                    addHitSparks(b.x, b.y, 0xFFFFA040);
                    if (t.takeDamage(b.damage, sfxProxy)) {
                        score += t.score;
                        addExplosion(t.x, t.y, 1.2f);
                        if (rng.nextInt(3) == 0) {
                            powerUps.add(new Entities.PowerUp(t.x, t.y, 'L', rng));
                        }
                    }
                    break;
                }
            }
            if (!b.alive) continue;

            for (int j = 0; j < fleetShips.size(); j++) {
                Entities.FleetShip s = fleetShips.get(j);
                if (!s.isAliveTarget() || !isInPlayfield(s.x, s.y, s.radius)) continue;
                float r = b.radius + s.radius;
                if (distSq(b.x, b.y, s.x, s.y) < r * r) {
                    b.alive = false;
                    addHitSparks(b.x, b.y, 0xFFFFCC66);
                    if (s.takeDamage(b.damage, sfxProxy)) {
                        score += s.score;
                        addExplosion(s.x, s.y, 2.0f);
                        powerUps.add(new Entities.PowerUp(s.x, s.y, DROP_POOL[rng.nextInt(DROP_POOL.length)], rng));
                    }
                    break;
                }
            }
            if (!b.alive) continue;

            if (midBoss != null && midBoss.isAliveTarget()) {
                float r = b.radius + midBoss.radius;
                if (distSq(b.x, b.y, midBoss.x, midBoss.y) < r * r) {
                    b.alive = false;
                    addHitSparks(b.x, b.y, 0xFFFFFFFF);
                    if (midBoss.takeDamage(b.damage, sfxProxy)) {
                        onMidBossDefeated();
                    }
                    continue;
                }
            }

            for (int j = 0; j < bosses.size(); j++) {
                Entities.Boss bObj = bosses.get(j);
                if (bObj.isAliveTarget()) {
                    float r = b.radius + bObj.radius;
                    if (distSq(b.x, b.y, bObj.x, bObj.y) < r * r) {
                        b.alive = false;
                        addHitSparks(b.x, b.y, 0xFFFFFFFF);
                        if (bObj.takeDamage(b.damage, sfxProxy)) {
                            onOneBossDefeated(bObj);
                            if (state == GameConfig.STATE_STAGE_CLEAR) return;
                        }
                        break;
                    }
                }
            }
        }

        if (!isAnyPlayerAlive()) return;
        Entities.Player[] active = (player2 != null)
                ? new Entities.Player[]{player, player2}
                : new Entities.Player[]{player};

        // 2. 敵彈 vs 玩家 (P1 & P2)
        for (int i = 0; i < enemyBullets.size(); i++) {
            Entities.Bullet eb = enemyBullets.get(i);
            if (!eb.alive) continue;
            for (Entities.Player plyr : active) {
                if (plyr == null || !plyr.alive) continue;
                float r = eb.radius + plyr.radius;
                if (distSq(eb.x, eb.y, plyr.x, plyr.y) < r * r) {
                    eb.alive = false;
                    applyPlayerHit(plyr);
                    if (!isAnyPlayerAlive()) return;
                    break;
                }
            }
        }

        // 3. 敵機撞擊 vs 玩家
        for (int i = 0; i < enemies.size(); i++) {
            Entities.Enemy e = enemies.get(i);
            if (!e.alive) continue;
            for (Entities.Player plyr : active) {
                if (plyr == null || !plyr.alive) continue;
                float r = e.radius + plyr.radius;
                if (distSq(e.x, e.y, plyr.x, plyr.y) < r * r) {
                    e.takeDamage(999);
                    addExplosion(e.x, e.y, 1.1f);
                    playSfx(GameConfig.SFX_EXPLOSION);
                    onEnemyKilled(e.x, e.y, e.kind != Entities.Enemy.KIND_DESTROYER);
                    applyPlayerHit(plyr);
                    if (!isAnyPlayerAlive()) return;
                    break;
                }
            }
        }

        // 4. 玩家拾取戰果寶物
        for (int i = 0; i < powerUps.size(); i++) {
            Entities.PowerUp p = powerUps.get(i);
            if (!p.alive) continue;
            for (Entities.Player plyr : active) {
                if (plyr == null || !plyr.alive) continue;
                float r = p.radius + plyr.radius + 6f;
                if (distSq(p.x, p.y, plyr.x, plyr.y) < r * r) {
                    p.alive = false;
                    score += 500;
                    plyr.applyPowerUp(p.type, sfxProxy);
                    if (p.type == 'B') {
                        triggerTacticalBomb(plyr);
                    }
                    addHitSparks(p.x, p.y, 0xFF64FFC8);
                    break;
                }
            }
        }
    }

    private void applyPlayerHit(Entities.Player plyr) {
        int res = plyr.takeHit(sfxProxy);
        if (res == 2) {
            addExplosion(plyr.x, plyr.y, 2.0f);
            playSfx(GameConfig.SFX_EXPLOSION);
            if (!isAnyPlayerAlive()) {
                highScore = Math.max(highScore, score);
                state = GameConfig.STATE_GAME_OVER;
                clearTouchPointers();
                setBgmPlaying(false);
            }
        } else if (res == 1) {
            addHitSparks(plyr.x, plyr.y, 0xFFFF5555);
        }
    }

    private void pruneDead() {
        for (int i = enemies.size() - 1; i >= 0; i--) if (!enemies.get(i).alive) enemies.remove(i);
        for (int i = tanks.size() - 1; i >= 0; i--) if (!tanks.get(i).alive) tanks.remove(i);
        for (int i = fleetShips.size() - 1; i >= 0; i--) if (!fleetShips.get(i).alive) fleetShips.remove(i);
        for (int i = playerBullets.size() - 1; i >= 0; i--) if (!playerBullets.get(i).alive) playerBullets.remove(i);
        for (int i = enemyBullets.size() - 1; i >= 0; i--) if (!enemyBullets.get(i).alive) enemyBullets.remove(i);
        for (int i = powerUps.size() - 1; i >= 0; i--) if (!powerUps.get(i).alive) powerUps.remove(i);
    }

    public void addParticle(float x, float y, float vx, float vy, float radius, float life, int color, boolean ring) {
        if (particles.size() >= MAX_PARTICLES) particles.remove(0);
        particles.add(new Entities.Particle(x, y, vx, vy, radius, life, color, ring));
    }

    public void addHitSparks(float x, float y, int color) {
        for (int i = 0; i < 4; i++) {
            double ang = rng.nextDouble() * Math.PI * 2.0;
            float spd = 1.5f + rng.nextFloat() * 2.5f;
            addParticle(x, y, (float) Math.cos(ang) * spd, (float) Math.sin(ang) * spd, 2.8f, 0.22f, color, false);
        }
    }

    public void addExplosion(float x, float y, float scale) {
        addParticle(x, y, 0f, 0f, 16f * scale, 0.36f, 0xFFFFDC64, true);
        int count = Math.min(20, (int) (10 * scale));
        int[] cols = {0xFFFFF0A0, 0xFFFF9620, 0xFFFF3A20, 0xFF606068};
        for (int i = 0; i < count; i++) {
            double ang = rng.nextDouble() * Math.PI * 2.0;
            float spd = (1.2f + rng.nextFloat() * 3.8f) * Math.min(1.6f, scale);
            addParticle(x, y, (float) Math.cos(ang) * spd, (float) Math.sin(ang) * spd,
                    (3.5f + rng.nextFloat() * 5f) * Math.min(1.5f, scale),
                    0.32f + rng.nextFloat() * 0.28f, cols[rng.nextInt(cols.length)], false);
        }
    }

    private void updateParticles(float dt) {
        Iterator<Entities.Particle> it = particles.iterator();
        while (it.hasNext()) {
            if (!it.next().update(dt)) it.remove();
        }
    }

    private static float distSq(float x1, float y1, float x2, float y2) {
        float dx = x1 - x2;
        float dy = y1 - y2;
        return dx * dx + dy * dy;
    }
}
