package com.warspace1945;

/**
 * 敵軍波次與魔王生成器 (純 Java 無 Android 相依)。
 * 負責管理主力艦隊、巡邏艦、陸地裝甲戰車、四向空戰敵機、保底數量與關底單/雙大魔王登場時機。
 */
public final class WaveSpawner {
    private final GameEngine engine;

    public WaveSpawner(GameEngine engine) {
        this.engine = engine;
    }

    public void reset() {
        engine.enemySpawnTimer = 0.3f;
        engine.tankSpawnTimer = 2.8f;
        engine.shipSpawnTimer = 8.5f;
        engine.armadaSpawned = false;
        engine.fleetWarningTimer = 0f;
        engine.midBossSpawned = false;
        engine.midBossWarningTimer = 0f;
    }

    public void onEnemyKilled() {
        engine.enemySpawnTimer = Math.max(0.08f, engine.enemySpawnTimer - 0.35f);
    }

    public void spawnBossesIfReady(GameConfig.StageSpec st) {
        // BOSS 登場觸發 (1P 單大魔王 / 2P 雙大魔王)
        if (engine.stageTime >= st.spawnDuration && engine.bosses.isEmpty()) {
            engine.state = GameConfig.STATE_BOSS_WARNING;
            engine.stateTimer = 2.4f;
            if (engine.numPlayers == GameConfig.MODE_2P) {
                Entities.Boss b1 = new Entities.Boss(st, 1, true);
                Entities.Boss b2 = new Entities.Boss(st, 2, true);
                engine.bosses.add(b1);
                engine.bosses.add(b2);
                engine.boss = b1;
            } else {
                Entities.Boss b1 = new Entities.Boss(st, 1, false);
                engine.bosses.add(b1);
                engine.boss = b1;
            }
            engine.playSfx(GameConfig.SFX_BOSS_ALERT);
        }
    }

    public void spawnWaves(float dt, GameConfig.StageSpec st) {
        boolean is2P = (engine.numPlayers == GameConfig.MODE_2P);

        // 1. 主力艦隊與巡邏艦
        if (!engine.armadaSpawned && engine.stageTime >= st.spawnDuration * 0.38f) {
            engine.armadaSpawned = true;
            engine.fleetWarningTimer = 2.6f;
            engine.playSfx(GameConfig.SFX_BOSS_ALERT);
            engine.fleetShips.add(new Entities.FleetShip(155f, -90f, Entities.FleetShip.SHIP_BATTLESHIP, 0.9f, st.bulletSpeedMult, engine.rng));
            engine.fleetShips.add(new Entities.FleetShip(385f, -140f, Entities.FleetShip.SHIP_CARRIER, 0.85f, st.bulletSpeedMult, engine.rng));
        }
        engine.shipSpawnTimer -= dt;
        if (engine.shipSpawnTimer <= 0f) {
            engine.shipSpawnTimer = (9.0f + engine.rng.nextFloat() * 5.0f) * (is2P ? 0.7f : 1.0f);
            float sx = engine.rng.nextBoolean() ? (125f + engine.rng.nextFloat() * 65f) : (350f + engine.rng.nextFloat() * 65f);
            int[] pool = {Entities.FleetShip.SHIP_GUNBOAT, Entities.FleetShip.SHIP_CRUISER, Entities.FleetShip.SHIP_BATTLESHIP};
            engine.fleetShips.add(new Entities.FleetShip(sx, -80f, pool[engine.rng.nextInt(pool.length)], 1.0f, st.bulletSpeedMult, engine.rng));
        }

        // 2. 中型大魔王
        if (!engine.midBossSpawned && engine.stageTime >= st.midBossTime && engine.midBoss == null) {
            engine.midBossSpawned = true;
            engine.midBoss = new Entities.MidBoss(st);
            engine.midBossWarningTimer = 2.5f;
            engine.playSfx(GameConfig.SFX_BOSS_ALERT);
        }

        // 3. 陸地裝甲戰車 (2P 數量加倍)
        engine.tankSpawnTimer -= dt;
        if (engine.tankSpawnTimer <= 0f) {
            engine.tankSpawnTimer = (3.2f + engine.rng.nextFloat() * 2.2f) * (is2P ? 0.65f : 1.0f);
            int tCount = is2P ? 2 : 1;
            for (int k = 0; k < tCount; k++) {
                float[] candidateX = {245f + engine.rng.nextFloat() * 50f, 20f + engine.rng.nextFloat() * 35f, 485f + engine.rng.nextFloat() * 35f};
                float tx = candidateX[engine.rng.nextInt(candidateX.length)];
                if (engine.isLandPosition(tx, -25f - k * 25f)) {
                    engine.tanks.add(new Entities.Tank(tx, -25f - k * 25f, 0.95f + engine.rng.nextFloat() * 0.35f, st.bulletSpeedMult, engine.rng));
                }
            }
        }

        // 4. 畫面保底敵機數 (1P 保底 4 架 / 2P 保底加倍至 8 架)
        int minAir = is2P ? 8 : 4;
        int airCount = 0;
        for (int i = 0; i < engine.enemies.size(); i++) {
            if (engine.enemies.get(i).alive && engine.enemies.get(i).kind != Entities.Enemy.KIND_DESTROYER) airCount++;
        }
        if (airCount < minAir) {
            spawnAirEnemy(st, 1);
        }

        // 5. 常規波次 (2P 編隊數量與頻率加倍)
        engine.enemySpawnTimer -= dt;
        if (engine.enemySpawnTimer <= 0f) {
            float rateFactor = is2P ? 0.55f : 1.0f;
            engine.enemySpawnTimer = ((1.15f + engine.rng.nextFloat() * 0.95f) / Math.max(0.5f, st.enemyDensity)) * rateFactor;
            spawnAirEnemy(st, (1 + engine.rng.nextInt(2)) * (is2P ? 2 : 1));
        }
    }

    private void spawnAirEnemy(GameConfig.StageSpec st, int count) {
        int roll = engine.rng.nextInt(100);
        int kind;
        if (roll < 44) kind = Entities.Enemy.KIND_SCOUT;
        else if (roll < 74) kind = Entities.Enemy.KIND_INTERCEPTOR;
        else if (roll < 90) kind = Entities.Enemy.KIND_BOMBER;
        else kind = Entities.Enemy.KIND_GUNSHIP;

        int dRoll = engine.rng.nextInt(100);
        int dir;
        if (dRoll < 45) dir = Entities.Enemy.DIR_TOP;
        else if (dRoll < 68) dir = Entities.Enemy.DIR_BOTTOM;
        else if (dRoll < 84) dir = Entities.Enemy.DIR_LEFT;
        else dir = Entities.Enemy.DIR_RIGHT;

        int pat = engine.rng.nextInt(4);
        float spd = 2.6f + engine.rng.nextFloat() * 1.2f;

        for (int i = 0; i < count; i++) {
            float sx, sy;
            if (dir == Entities.Enemy.DIR_TOP) {
                sx = 50f + engine.rng.nextFloat() * (GameConfig.WORLD_WIDTH - 100f);
                sy = -36f - i * 32f;
            } else if (dir == Entities.Enemy.DIR_BOTTOM) {
                sx = 50f + engine.rng.nextFloat() * (GameConfig.WORLD_WIDTH - 100f);
                sy = GameConfig.WORLD_HEIGHT + 36f + i * 32f;
            } else if (dir == Entities.Enemy.DIR_LEFT) {
                sx = -36f - i * 32f;
                sy = 120f + engine.rng.nextFloat() * (GameConfig.WORLD_HEIGHT - 340f);
            } else {
                sx = GameConfig.WORLD_WIDTH + 36f + i * 32f;
                sy = 120f + engine.rng.nextFloat() * (GameConfig.WORLD_HEIGHT - 340f);
            }
            engine.enemies.add(new Entities.Enemy(sx, sy, kind, dir, pat, spd, st.bulletSpeedMult, engine.rng));
        }
    }
}
