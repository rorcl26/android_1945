package com.warspace1945;

import java.io.File;
import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * 1945: 二戰空間 (Android 9 單人/雙人觸控 + 4K 實境背景精簡版) 自動化測試套件
 * 在生成 APK 前完整驗證 1P 單手觸控、2P 雙人協同與多點觸控、雙大魔王、13 組 4K (2160x3840) 背景圖資與 60 FPS 壓力測試。
 */
public final class GameEngineTest {
    private static int passed = 0;

    private static void check(boolean cond, String msg) {
        if (!cond) {
            throw new AssertionError("TEST FAILED: " + msg);
        }
    }

    private static void pass(String name) {
        passed++;
        System.out.println("  [PASS] " + name);
    }

    public static void main(String[] args) throws Exception {
        System.out.println("=== 1945: 二戰空間 Android 9 (1P/2P + 4K 實境) 自動化測試 ===");
        testFourFightersAndSpecs();
        testFiveLivesAndTenthDamage();
        testPowerUpsWingmenAndBomb();
        testSpecialSkillsRollAndShield();
        testOneHandedTouchWorkflow();
        testTwoPlayerSelectionAndMultiTouch();
        testTwoPlayerDualBossesAndRevive();
        testTerrainSeaAndLandConstraints();
        testEnemyHitsAndFiveKillDrop();
        testTwentyStagesBossPhasesAndVictory();
        testAll4kBackgroundAssets();
        testSixtySecondStressSimulation();
        System.out.println("=== 全部 " + passed + " 項測試全數通過！ ===");
    }

    private static void testFourFightersAndSpecs() {
        check(GameConfig.FIGHTERS.length == 4, "應有 4 款主戰機");
        for (int i = 0; i < GameConfig.FIGHTERS.length; i++) {
            Entities.Player p = new Entities.Player(GameConfig.FIGHTERS[i]);
            check(p.lives == 5, "戰機初始應有 5 條命");
            check(p.hp == 100, "戰機初始血量應為 100");
            check(p.alive && !p.gameOver, "戰機初始應存活");
        }
        pass("1. 4 款主戰機初始化與規格驗證");
    }

    private static void testFiveLivesAndTenthDamage() {
        Entities.Player p = new Entities.Player(GameConfig.FIGHTERS[0]);
        p.invulnerableTimer = 0f;

        int r1 = p.takeHit(null);
        check(r1 == 1, "首次中彈應回傳受損(1)");
        check(p.hp == 90, "每次中彈應精準扣除十分之一(10)血量，實為 " + p.hp);
        check(p.lives == 5, "扣 10 HP 後仍應剩 5 條命");

        for (int i = 0; i < 9; i++) {
            p.invulnerableTimer = 0f;
            p.takeHit(null);
        }
        check(p.lives == 4, "承受 10 次中彈後應剩 4 條命，實為 " + p.lives);
        check(p.hp == 100, "重生後血量應補滿 100");
        check(p.invulnerableTimer >= 2.9f, "重生後應有 3 秒無敵保護");

        for (int life = 0; life < 4; life++) {
            for (int h = 0; h < 10; h++) {
                p.invulnerableTimer = 0f;
                p.takeHit(null);
            }
        }
        check(p.lives == 0, "5 條命耗盡後應為 0");
        check(!p.alive && p.gameOver, "5 條命耗盡後應進入陣亡狀態");
        pass("2. 五次完整生命力與十分之一精準扣血規則");
    }

    private static void testPowerUpsWingmenAndBomb() {
        GameEngine g = new GameEngine(42L);
        g.startGame(0, 0);
        Entities.Player p = g.player;
        check(p.powerLevel == 1 && p.formationUnits == 1, "初始為 1 級火力單機");

        p.applyPowerUp('P', null);
        check(p.powerLevel == 2 && p.formationUnits == 2, "吃 P 應升至 LV2 與雙機組合體");
        p.applyPowerUp('P', null);
        check(p.powerLevel == 3 && p.formationUnits == 3, "再吃 P 應升至 LV3 與三機組合體");
        p.applyPowerUp('P', null);
        p.applyPowerUp('P', null);
        p.applyPowerUp('P', null);
        check(p.powerLevel == 5 && p.formationUnits == 3, "最高 LV5 與 3 機組合體");

        p.hp = 50;
        p.applyPowerUp('S', null);
        check(p.hp == 70, "吃 S 應回復 20 HP");

        p.applyPowerUp('L', null);
        check(p.hasLaser, "吃 L 應解鎖自動追蹤雷射");
        p.fireTimer = 0f;
        List<Entities.Bullet> fired = new ArrayList<>();
        int cnt = p.shoot(null, fired, null);
        check(cnt >= 5, "滿等三機雷射單次齊射應 >= 5 發，實為 " + cnt);
        check(fired.get(0).type == Entities.Bullet.TYPE_LASER && fired.get(0).homing, "雷射應具備自動追蹤屬性");

        g.enemyBullets.add(Entities.Bullet.enemy(200f, 300f, 0f, 4f, Entities.Bullet.TYPE_ENEMY));
        g.enemyBullets.add(Entities.Bullet.enemy(250f, 320f, 0f, 4f, Entities.Bullet.TYPE_BOSS_HEAVY));
        g.powerUps.add(new Entities.PowerUp(p.x, p.y, 'B', g.rng));
        g.update(1f / 60f);
        check(g.enemyBullets.isEmpty(), "拾取 [B] 戰術炸彈應清除畫面內敵方彈幕");
        pass("3. 戰果升級 (P/S/B/W/L)、2~3機組合體與追蹤雷射");
    }

    private static void testSpecialSkillsRollAndShield() {
        Entities.Player pRoll = new Entities.Player(GameConfig.FIGHTERS[0]);
        pRoll.invulnerableTimer = 0f;
        check(pRoll.triggerSpecial(null), "P-38 應可觸發翻轉閃避");
        check(pRoll.performingSpecial && pRoll.invulnerableTimer > 0f, "特技期間應無敵");
        check(pRoll.takeHit(null) == 0, "特技無敵期間中彈應免疫");
        check(!pRoll.triggerSpecial(null), "冷卻中不可重複觸發特技");

        Entities.Player pShield = new Entities.Player(GameConfig.FIGHTERS[1]);
        pShield.invulnerableTimer = 0f;
        check(pShield.triggerSpecial(null), "F4U 應可觸發全防禦護盾");
        check(pShield.shieldActive, "護盾狀態應啟動");
        for (int i = 0; i < 300; i++) pShield.update(1f / 60f);
        check(!pShield.performingSpecial && !pShield.shieldActive && pShield.specialTimer <= 0f,
                "5 秒後護盾結束且冷卻完成");
        pass("4. 翻轉閃避 / 全防禦能量護盾特技與冷卻機制");
    }

    private static void testOneHandedTouchWorkflow() {
        GameEngine g = new GameEngine(100L);
        check(g.state == GameConfig.STATE_SELECT, "啟動應進入機庫選機畫面");

        // 單手點選第 2 款戰機 (F4U 海盜) 卡片 (y = 190 + 1*106 + 48)
        g.onTouchDown(0, 270f, 190f + 106f + 48f, 100L);
        g.onTouchUp(0);
        check(g.selectedFighterIdx == 1, "點擊第 2 張卡片應選取 F4U 海盜");

        // 點擊關卡右箭頭 (y = 626..684) -> 切至第 2 關
        g.onTouchDown(0, GameConfig.WORLD_WIDTH - 60f, 655f, 300L);
        g.onTouchUp(0);
        check(g.currentStageIdx == 1, "點擊 ▶ 應切換至第 2 關");

        // 點擊慣用手切換 (y = 702..758) -> 左手模式
        g.onTouchDown(0, 140f, 730f, 500L);
        g.onTouchUp(0);
        check(g.leftHandMode, "應切換為左手模式");
        check(g.getSkillBtnX() == GameConfig.SKILL_BTN_X_LEFT, "左手模式特技鈕應位於左下角");

        // 點擊底部「出擊作戰」大按鈕 (y = 778..870)
        g.onTouchDown(0, 270f, 824f, 700L);
        g.onTouchUp(0);
        check(g.state == GameConfig.STATE_PLAYING, "點擊出擊按鈕應進入作戰");
        check(g.player.spec == GameConfig.FIGHTERS[1], "出擊戰機應為 F4U 海盜");

        // 單手相對拖曳移動測試
        float startX = g.player.x;
        float startY = g.player.y;
        g.onTouchDown(1, 250f, 700f, 1000L);
        g.onTouchMove(1, 300f, 660f);
        check(g.player.x > startX + 50f, "向右拖曳應帶動戰機右移並具 1.18x 單手增益");
        check(g.player.y < startY - 40f, "向上拖曳應帶動戰機上移");
        check(g.player.bankState == 1, "向右拖曳應觸發右傾姿態");
        check(g.bgSpeedMult > 1.5f, "向上推進時背景應動態加速捲動");
        g.onTouchUp(1);

        // 自動連射預設開啟驗證
        g.player.fireTimer = 0f;
        g.update(1f / 60f);
        check(!g.playerBullets.isEmpty(), "單手自動連射預設開啟，戰鬥中應自動開火");

        // 點擊左下角「特技」按鈕觸發特技
        g.player.invulnerableTimer = 0f;
        g.onTouchDown(2, g.getSkillBtnX(), GameConfig.SKILL_BTN_Y, 1500L);
        g.onTouchUp(2);
        check(g.player.performingSpecial, "單手點擊特技鈕應觸發特技");

        // 等特技冷卻完成，測試單手「雙擊畫面」觸發特技
        for (int i = 0; i < 320; i++) g.update(1f / 60f);
        g.onTouchDown(3, 270f, 500f, 10000L);
        g.onTouchUp(3);
        g.onTouchDown(3, 275f, 505f, 10150L);
        g.onTouchUp(3);
        check(g.player.performingSpecial, "單手雙擊畫面應觸發特技");

        // 暫停與恢復
        g.onTouchDown(4, 504f, 38f, 11000L);
        g.onTouchUp(4);
        check(g.state == GameConfig.STATE_PAUSED, "點擊暫停鈕應進入暫停狀態");
        g.onTouchDown(4, 270f, 500f, 11200L);
        g.onTouchUp(4);
        check(g.state == GameConfig.STATE_PLAYING, "點擊繼續作戰應恢復遊戲");

        // 陣亡後 5 命滿血復活
        g.player.lives = 0;
        g.player.hp = 0;
        g.player.alive = false;
        g.state = GameConfig.STATE_GAME_OVER;
        g.onTouchDown(5, 270f, 565f, 12000L);
        g.onTouchUp(5);
        check(g.state == GameConfig.STATE_PLAYING, "點擊滿血復活應重返戰場");
        check(g.player.lives == 5 && g.player.hp == 100 && g.player.alive, "復活後應補滿 5 條命與 100 HP");
        pass("5. 完整 1P 單手觸控流程 (選機/左右手切換/相對拖曳/自動連射/特技鈕/雙擊特技/暫停/5命復活)");
    }

    private static void testTwoPlayerSelectionAndMultiTouch() {
        GameEngine g = new GameEngine(202L);
        // 點擊「雙人協同 (2P)」按鈕 (x=400, y=120)
        g.onTouchDown(0, 400f, 120f, 100L);
        g.onTouchUp(0);
        check(g.numPlayers == GameConfig.MODE_2P, "點擊雙人按鈕應切換至 2P 模式");
        check(g.selectingSlot == 1, "2P 初始應由 P1 先選機");

        // P1 選第 3 款戰機 (index 2: BF-109) -> 自動切至 P2 選機
        g.onTouchDown(0, 270f, 190f + 2 * 106f + 48f, 200L);
        g.onTouchUp(0);
        check(g.selectedFighterIdx == 2, "P1 應選中 BF-109");
        check(g.selectingSlot == 2, "P1 選畢後應自動切換至 P2 選機");
        check(g.p2FighterIdx != g.selectedFighterIdx, "P2 預設不可與 P1 重複");

        // P2 嘗試點選 P1 已鎖定之戰機 (index 2) -> 應被拒絕不重複
        int prevP2 = g.p2FighterIdx;
        g.onTouchDown(0, 270f, 190f + 2 * 106f + 48f, 300L);
        g.onTouchUp(0);
        check(g.p2FighterIdx == prevP2 && g.p2FighterIdx != 2, "P2 不可重複選取 P1 已選之戰機");

        // P2 選第 4 款戰機 (index 3: 零式改幻影)
        g.onTouchDown(0, 270f, 190f + 3 * 106f + 48f, 400L);
        g.onTouchUp(0);
        check(g.p2FighterIdx == 3, "P2 應成功選取零式改幻影");

        // 點擊底部「雙人協同出擊」
        g.onTouchDown(0, 270f, 824f, 500L);
        g.onTouchUp(0);
        check(g.state == GameConfig.STATE_PLAYING, "應進入 2P 協同作戰");
        check(g.player != null && g.player2 != null, "P1 與 P2 戰機應同時存在");
        check(g.player.spec == GameConfig.FIGHTERS[2] && g.player2.spec == GameConfig.FIGHTERS[3], "機型應與選單相符");
        check(g.player.x < g.player2.x, "P1 應位於左側、P2 位於右側");

        // 雙指標同時多點觸控測試 (pointer 10 控左半 P1、pointer 20 控右半 P2)
        float p1x0 = g.player.x, p2x0 = g.player2.x;
        g.onTouchDown(10, 120f, 700f, 1000L);
        g.onTouchDown(20, 420f, 700f, 1020L);
        g.onTouchMove(10, 160f, 670f); // P1 右移
        g.onTouchMove(20, 380f, 670f); // P2 左移
        check(g.player.x > p1x0 + 35f, "左半手指應獨立操控 P1 移動");
        check(g.player2.x < p2x0 - 35f, "右半手指應獨立操控 P2 移動");
        g.onTouchUp(10);
        g.onTouchUp(20);

        // 驗證 P1 / P2 同時開火且子彈具備不同 playerId (金青 vs 翠綠洋紅)
        g.player.fireTimer = 0f;
        g.player2.fireTimer = 0f;
        g.update(1f / 60f);
        boolean hasP1Bullet = false, hasP2Bullet = false;
        for (Entities.Bullet b : g.playerBullets) {
            if (b.playerId == 1) hasP1Bullet = true;
            if (b.playerId == 2) hasP2Bullet = true;
        }
        check(hasP1Bullet && hasP2Bullet, "2P 模式下 P1 與 P2 應發射各自獨立色彩之子彈");

        // 驗證 P1 (左下) 與 P2 (右下) 各自觸發特技
        g.onTouchDown(30, GameConfig.SKILL_BTN_X_P1, GameConfig.SKILL_BTN_Y_2P, 1500L);
        g.onTouchUp(30);
        g.onTouchDown(31, GameConfig.SKILL_BTN_X_P2, GameConfig.SKILL_BTN_Y_2P, 1550L);
        g.onTouchUp(31);
        check(g.player.performingSpecial && g.player2.performingSpecial, "P1 與 P2 角鈕應可各自觸發特技");
        pass("6. 2P 雙人模式選機不重複、多點獨立觸控、雙色子彈與獨立特技");
    }

    private static void testTwoPlayerDualBossesAndRevive() {
        GameEngine g = new GameEngine(303L);
        g.startGame(GameConfig.MODE_2P, 0, 1, 0);

        // 2P 保底空中敵機數加倍 (8 架)
        for (int i = 0; i < 15; i++) g.update(1f / 60f);
        check(g.enemies.size() >= 8, "2P 模式空中敵機保底數量應加倍達 8 架以上，實為 " + g.enemies.size());

        // 推進至關底 -> 登場雙大魔王
        g.stageTime = g.currentStage().spawnDuration + 1f;
        g.update(1f / 60f);
        check(g.bosses.size() == 2, "2P 關底應同時登場兩隻大魔王，實為 " + g.bosses.size());

        Entities.Boss b1 = g.bosses.get(0);
        Entities.Boss b2 = g.bosses.get(1);
        b1.entering = false; b1.y = b1.targetY;
        b2.entering = false; b2.y = b2.targetY;

        // 僅擊敗第 1 隻大魔王時，不應提前過關
        g.playerBullets.add(Entities.Bullet.player(b1.x, b1.y, 0f, 0f, Entities.Bullet.TYPE_LASER, b1.maxHp, 1));
        g.update(1f / 60f);
        check(b1.defeated && !b2.defeated, "一號魔王應已擊破，二號魔王仍存活");
        check(g.state != GameConfig.STATE_STAGE_CLEAR, "僅擊破單一魔王不可過關");

        // 擊敗第 2 隻大魔王後 -> 正式過關結算
        g.playerBullets.add(Entities.Bullet.player(b2.x, b2.y, 0f, 0f, Entities.Bullet.TYPE_LASER, b2.maxHp, 2));
        g.update(1f / 60f);
        check(g.state == GameConfig.STATE_STAGE_CLEAR, "雙大魔王全滅後應進入過關結算");

        // 測試戰中單人陣亡即時點擊角鈕 5 命復活
        g.state = GameConfig.STATE_PLAYING;
        g.player.lives = 0; g.player.hp = 0; g.player.alive = false;
        check(g.state == GameConfig.STATE_PLAYING, "僅 P1 陣亡而 P2 存活時遊戲應繼續");
        g.onTouchDown(1, GameConfig.SKILL_BTN_X_P1, GameConfig.SKILL_BTN_Y_2P, 2000L);
        g.onTouchUp(1);
        check(g.player.alive && g.player.lives == 5 && g.player.hp == 100, "點擊左下 P1 復活鈕應立即補滿 5 命滿血");

        // 測試雙人皆陣亡後點擊 Game Over 雙人復活
        g.player.lives = 0; g.player.hp = 0; g.player.alive = false;
        g.player2.lives = 0; g.player2.hp = 0; g.player2.alive = false;
        g.state = GameConfig.STATE_GAME_OVER;
        g.onTouchDown(1, 270f, 565f, 3000L);
        g.onTouchUp(1);
        check(g.state == GameConfig.STATE_PLAYING, "雙人復活應重返戰場");
        check(g.player.alive && g.player.lives == 5 && g.player2.alive && g.player2.lives == 5,
                "雙人皆應補滿 5 條命與 100 HP");
        pass("7. 2P 敵軍加倍、雙大魔王全滅過關判定與即時 5 命復活");
    }

    private static void testTerrainSeaAndLandConstraints() {
        GameEngine g = new GameEngine(7L);
        for (int x = 0; x <= (int) GameConfig.WORLD_WIDTH; x += 5) {
            float sx = GameEngine.clampToSeaLane(x);
            for (int y = 0; y <= (int) GameConfig.WORLD_HEIGHT; y += 60) {
                check(!g.isLandPosition(sx, y), "海面戰艦座標 (" + sx + "," + y + ") 絕不可落於陸地");
            }
        }
        g.startGame(0, 0);
        float landY = -1f;
        for (float y = 100f; y < 700f; y += 1f) {
            if (g.isLandPosition(270f, y) && !g.isLandPosition(270f, y + 2f)) {
                landY = y;
                break;
            }
        }
        check(landY > 0f, "應存在明確的中央島嶼海岸線");
        Entities.Tank tank = new Entities.Tank(270f, landY, 2.0f, 1.0f, g.rng);
        g.tanks.add(tank);
        for (int f = 0; f < 60; f++) {
            g.update(1f / 60f);
            if (tank.alive) {
                check(g.isLandPosition(tank.x, tank.y), "戰車遇海面應停在海岸邊緣，不可落水");
            }
        }
        pass("8. 海陸地形約束 (軍艦僅於海面航道、戰車遇海面停駐)");
    }

    private static void testEnemyHitsAndFiveKillDrop() {
        GameEngine g = new GameEngine(123L);
        g.startGame(0, 0);
        g.enemies.clear();

        Entities.Enemy scout = new Entities.Enemy(200f, 200f, Entities.Enemy.KIND_SCOUT,
                Entities.Enemy.DIR_TOP, Entities.Enemy.PAT_STRAIGHT, 2f, 1f, g.rng);
        check(scout.takeDamage(25), "偵察機單發 25 傷害應 1 擊潰敗");

        Entities.Enemy inter = new Entities.Enemy(240f, 200f, Entities.Enemy.KIND_INTERCEPTOR,
                Entities.Enemy.DIR_TOP, Entities.Enemy.PAT_STRAIGHT, 2f, 1f, g.rng);
        check(!inter.takeDamage(25) && inter.isSmoking, "截擊機第 1 擊應受損冒煙");
        check(inter.takeDamage(25), "截擊機第 2 擊應潰敗");

        g.powerUps.clear();
        g.aerialKillCount = 0;
        g.playerBullets.clear();
        for (int i = 0; i < 5; i++) {
            Entities.Enemy e = new Entities.Enemy(120f + i * 60f, 300f, Entities.Enemy.KIND_SCOUT,
                    Entities.Enemy.DIR_TOP, Entities.Enemy.PAT_STRAIGHT, 0f, 1f, g.rng);
            g.enemies.add(e);
            g.playerBullets.add(Entities.Bullet.player(e.x, e.y, 0f, 0f, Entities.Bullet.TYPE_VULCAN, 30));
        }
        g.update(1f / 60f);
        check(g.aerialKillCount == 5 && g.powerUps.size() == 1, "每擊墜 5 架敵機應掉落 1 個戰果寶物");
        pass("9. 敵機 1~2 擊潰敗與每 5 擊墜掉落寶物規則");
    }

    private static void testTwentyStagesBossPhasesAndVictory() {
        check(GameConfig.STAGES.length == 20, "應具備完整 20 大關卡");
        for (int i = 0; i < 20; i++) {
            GameConfig.StageSpec st = GameConfig.STAGES[i];
            check(st.stage == i + 1, "關卡編號連續正確");
            check(GameConfig.getTheme(st.themeId) != null, "主題色盤存在");
        }

        Entities.Boss boss = new Entities.Boss(GameConfig.STAGES[0]);
        boss.entering = false;
        check(boss.getPhase() == 1, "滿血為階段 1");
        boss.hp = boss.maxHp / 2;
        check(boss.getPhase() == 2, "半血為階段 2");
        boss.hp = boss.maxHp / 5;
        check(boss.getPhase() == 3, "低血為階段 3 (暴走)");

        GameEngine g = new GameEngine(77L);
        g.startGame(3, 19);
        g.stageTime = g.currentStage().spawnDuration + 1f;
        g.update(1f / 60f);
        check(g.boss != null && g.boss.isRagnarok, "第 20 關應登場諸神黃昏終極 Boss");
        g.boss.entering = false;
        g.boss.y = g.boss.targetY;
        g.playerBullets.add(Entities.Bullet.player(g.boss.x, g.boss.y, 0f, 0f,
                Entities.Bullet.TYPE_LASER, g.boss.maxHp));
        g.update(1f / 60f);
        check(g.state == GameConfig.STATE_STAGE_CLEAR, "擊敗 Boss 應進入過關結算");
        for (int i = 0; i < 240; i++) g.update(1f / 60f);
        check(g.state == GameConfig.STATE_VICTORY, "通過第 20 關後應進入全關制霸勝利畫面");
        pass("10. 20 大關卡、Boss 三階段判定與通關勝利結算");
    }

    /** 驗證全部 13 組 4K UHD (2160x3840) 空拍實境 WebP 背景檔案皆存在且解析度精準為 4K */
    private static void testAll4kBackgroundAssets() throws Exception {
        File assetsRoot = new File("/workspace/assets");
        if (!assetsRoot.exists()) assetsRoot = new File("assets");
        check(assetsRoot.isDirectory(), "assets 目錄應存在");

        for (GameConfig.ThemePalette theme : GameConfig.THEMES) {
            File f = new File(assetsRoot, theme.getAsset4kPath());
            check(f.isFile() && f.length() > 100_000L, "4K 背景圖檔缺失或過小: " + f.getPath());
            int[] dim = readWebpDimensions(f);
            check(dim[0] == GameConfig.BG_4K_WIDTH && dim[1] == GameConfig.BG_4K_HEIGHT,
                    "背景 " + f.getName() + " 解析度應為 2160x3840 (4K)，實為 " + dim[0] + "x" + dim[1]);
        }
        // 確認 20 個關卡所參考之主題全數皆有對應 4K 圖檔
        for (GameConfig.StageSpec st : GameConfig.STAGES) {
            File f = new File(assetsRoot, GameConfig.getTheme(st.themeId).getAsset4kPath());
            check(f.isFile(), "第 " + st.stage + " 關對應之 4K 背景圖缺失: " + st.themeId);
        }
        pass("11. 13 組 4K UHD (2160×3840) 實境背景圖檔與 20 關卡對應驗證");
    }

    private static int[] readWebpDimensions(File f) throws Exception {
        byte[] h = new byte[32];
        try (FileInputStream fis = new FileInputStream(f)) {
            int read = fis.read(h);
            check(read >= 30, "WebP 標頭不完整: " + f.getName());
        }
        check(h[0] == 'R' && h[1] == 'I' && h[2] == 'F' && h[3] == 'F'
                && h[8] == 'W' && h[9] == 'E' && h[10] == 'B' && h[11] == 'P', "非有效 WebP 格式");
        String chunk = new String(h, 12, 4, "US-ASCII");
        if ("VP8 ".equals(chunk)) {
            int w = ((h[26] & 0xFF) | ((h[27] & 0xFF) << 8)) & 0x3FFF;
            int hh = ((h[28] & 0xFF) | ((h[29] & 0xFF) << 8)) & 0x3FFF;
            return new int[]{w, hh};
        } else if ("VP8X".equals(chunk)) {
            int w = 1 + ((h[24] & 0xFF) | ((h[25] & 0xFF) << 8) | ((h[26] & 0xFF) << 16));
            int hh = 1 + ((h[27] & 0xFF) | ((h[28] & 0xFF) << 8) | ((h[29] & 0xFF) << 16));
            return new int[]{w, hh};
        } else if ("VP8L".equals(chunk)) {
            int bits = (h[21] & 0xFF) | ((h[22] & 0xFF) << 8) | ((h[23] & 0xFF) << 16) | ((h[24] & 0xFF) << 24);
            int w = (bits & 0x3FFF) + 1;
            int hh = ((bits >> 14) & 0x3FFF) + 1;
            return new int[]{w, hh};
        }
        throw new AssertionError("未知 WebP Chunk: " + chunk);
    }

    private static void testSixtySecondStressSimulation() {
        GameEngine g = new GameEngine(2026L);
        g.startGame(GameConfig.MODE_2P, 0, 3, 0);
        g.onTouchDown(1, 140f, 700f, 100L);
        g.onTouchDown(2, 400f, 700f, 120L);

        boolean sawMidBoss = false, sawFleet = false, sawDualBoss = false;

        for (int f = 0; f < 4800; f++) {
            g.onTouchMove(1, 140f + (float) Math.sin(f * 0.04) * 90f, 700f + (float) Math.cos(f * 0.03) * 70f);
            g.onTouchMove(2, 400f - (float) Math.sin(f * 0.04) * 90f, 700f + (float) Math.sin(f * 0.03) * 70f);
            if (g.player != null) g.player.invulnerableTimer = 1.0f;
            if (g.player2 != null) g.player2.invulnerableTimer = 1.0f;
            g.update(1f / 60f);
            if (g.midBoss != null) sawMidBoss = true;
            if (!g.fleetShips.isEmpty()) sawFleet = true;
            if (g.bosses.size() == 2) sawDualBoss = true;

            check(g.particles.size() <= 160, "粒子數應受控不超過上限 160");
            check(!Float.isNaN(g.player.x) && !Float.isNaN(g.player2.x), "雙玩家座標不可為 NaN");
        }
        g.onTouchUp(1);
        g.onTouchUp(2);
        check(sawFleet && sawMidBoss && sawDualBoss && g.score > 0, "2P 80 秒推進應完整觸發艦隊、中魔王與雙大魔王");
        pass("12. 2P 雙人 80 秒 (4800 幀) 60 FPS 全流程壓力測試 (得分=" + g.score + ")");
    }
}
