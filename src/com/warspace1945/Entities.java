package com.warspace1945;

import java.util.List;
import java.util.Random;

/**
 * 遊戲核心實體集合 (支援 1P / 2P 雙戰機、P1/P2 雙色子彈與雙大魔王)。
 */
public final class Entities {
    private Entities() {}

    public interface Targetable {
        float getX();
        float getY();
        boolean isAliveTarget();
    }

    public interface SoundSink {
        void play(int sfxId);
    }

    // ==================== 玩家戰機 (支援 P1 / P2) ====================
    public static final class Player {
        public final GameConfig.FighterSpec spec;
        public final int playerId; // 1 或 2
        public final boolean is2P;
        public float x, y;
        public final float radius = 16f;
        public int lives = GameConfig.MAX_LIVES;
        public int hp = GameConfig.MAX_HP;
        public boolean alive = true;
        public boolean gameOver = false;

        public int powerLevel = 1;
        public int formationUnits = 1;
        public boolean hasLaser = false;

        public float fireTimer = 0f;
        public float invulnerableTimer = GameConfig.RESPAWN_INVULNERABLE_TIME;
        public float specialTimer = 0f;
        public boolean performingSpecial = false;
        public float specialActiveTimer = 0f;
        public float rollAngle = 0f;
        public boolean shieldActive = false;
        public float shieldPulse = 0f;

        public int bankState = 0; // -1 左傾, 0 水平, 1 右傾
        public int frame = 0;

        public Player(GameConfig.FighterSpec spec) {
            this(spec, 1, false);
        }

        public Player(GameConfig.FighterSpec spec, int playerId, boolean is2P) {
            this.spec = spec;
            this.playerId = playerId;
            this.is2P = is2P;
            resetPosition();
        }

        public void resetPosition() {
            if (is2P) {
                this.x = (playerId == 1) ? (GameConfig.WORLD_WIDTH * 0.30f) : (GameConfig.WORLD_WIDTH * 0.70f);
            } else {
                this.x = GameConfig.WORLD_WIDTH * 0.5f;
            }
            this.y = GameConfig.WORLD_HEIGHT - 170f;
        }

        public void clampPosition() {
            float marginX = formationUnits >= 2 ? 42f : 26f;
            if (x < marginX) x = marginX;
            if (x > GameConfig.WORLD_WIDTH - marginX) x = GameConfig.WORLD_WIDTH - marginX;
            float minY = GameConfig.HUD_TOP_HEIGHT + 28f;
            float maxY = GameConfig.WORLD_HEIGHT - GameConfig.HUD_BOTTOM_MARGIN - 24f;
            if (y < minY) y = minY;
            if (y > maxY) y = maxY;
        }

        public boolean triggerSpecial(SoundSink sfx) {
            if (specialTimer <= 0f && !performingSpecial && alive) {
                performingSpecial = true;
                specialActiveTimer = spec.specialDuration;
                specialTimer = spec.specialCooldown;
                invulnerableTimer = Math.max(invulnerableTimer, spec.specialDuration);
                if (spec.specialType == GameConfig.SPECIAL_ROLL) {
                    rollAngle = 0f;
                    if (sfx != null) sfx.play(GameConfig.SFX_ROLL);
                } else {
                    shieldActive = true;
                    if (sfx != null) sfx.play(GameConfig.SFX_SHIELD);
                }
                return true;
            }
            return false;
        }

        /**
         * 受擊判定：每次中彈精準扣除 1/10 (10 HP)，5 條完整生命。
         * @return 0=無敵免疫, 1=扣血受損, 2=喪失一命或陣亡爆炸
         */
        public int takeHit(SoundSink sfx) {
            if (invulnerableTimer > 0f || !alive) return 0;
            hp -= GameConfig.DAMAGE_PER_HIT;
            if (sfx != null) sfx.play(GameConfig.SFX_PLAYER_HIT);
            invulnerableTimer = 0.35f;

            if (hp <= 0) {
                lives -= 1;
                if (lives > 0) {
                    hp = GameConfig.MAX_HP;
                    resetPosition();
                    invulnerableTimer = GameConfig.RESPAWN_INVULNERABLE_TIME;
                    powerLevel = Math.max(1, powerLevel - 1);
                    formationUnits = 1;
                } else {
                    hp = 0;
                    alive = false;
                    gameOver = true;
                }
                return 2;
            }
            return 1;
        }

        public void revive(SoundSink sfx) {
            lives = GameConfig.MAX_LIVES;
            hp = GameConfig.MAX_HP;
            alive = true;
            gameOver = false;
            resetPosition();
            invulnerableTimer = GameConfig.RESPAWN_INVULNERABLE_TIME * 1.5f;
            formationUnits = 1;
            if (sfx != null) sfx.play(GameConfig.SFX_POWERUP);
        }

        public void applyPowerUp(char type, SoundSink sfx) {
            if (sfx != null) sfx.play(GameConfig.SFX_POWERUP);
            switch (type) {
                case 'P':
                case 'W':
                    powerLevel = Math.min(5, powerLevel + 1);
                    formationUnits = Math.min(3, Math.max(2, formationUnits + 1));
                    break;
                case 'S':
                    hp = Math.min(GameConfig.MAX_HP, hp + 20);
                    invulnerableTimer = Math.max(invulnerableTimer, 2.0f);
                    break;
                case 'B':
                    invulnerableTimer = Math.max(invulnerableTimer, 1.5f);
                    break;
                case 'L':
                    hasLaser = true;
                    powerLevel = Math.min(5, powerLevel + 1);
                    formationUnits = Math.min(3, Math.max(2, formationUnits + 1));
                    break;
                default:
                    break;
            }
        }

        public void update(float dt) {
            frame++;
            fireTimer = Math.max(0f, fireTimer - dt);
            invulnerableTimer = Math.max(0f, invulnerableTimer - dt);
            specialTimer = Math.max(0f, specialTimer - dt);
            shieldPulse += dt * 5f;

            if (performingSpecial) {
                specialActiveTimer -= dt;
                if (spec.specialType == GameConfig.SPECIAL_ROLL) {
                    float prog = 1f - (specialActiveTimer / Math.max(0.001f, spec.specialDuration));
                    rollAngle = prog * 360f;
                }
                if (specialActiveTimer <= 0f) {
                    performingSpecial = false;
                    shieldActive = false;
                    rollAngle = 0f;
                }
            }
            clampPosition();
        }

        public int shoot(Targetable target, List<Bullet> out, SoundSink sfx) {
            if (!alive || fireTimer > 0f) return 0;
            float rate = Math.max(0.065f, spec.fireRate - (powerLevel - 1) * 0.013f);
            fireTimer = rate;

            int before = out.size();
            int lvl = powerLevel;
            int dmg = 22 + lvl * 5;
            int pid = playerId;

            if (hasLaser) {
                if (sfx != null) sfx.play(GameConfig.SFX_LASER);
                out.add(Bullet.homingLaser(x - 10f, y - 18f, -2.2f, -15f, dmg + 12, target, pid));
                out.add(Bullet.homingLaser(x + 10f, y - 18f,  2.2f, -15f, dmg + 12, target, pid));
                if (lvl >= 2) out.add(Bullet.homingLaser(x, y - 24f, 0f, -17f, dmg + 15, target, pid));
                if (lvl >= 4) {
                    out.add(Bullet.homingLaser(x - 20f, y - 10f, -4.0f, -14f, dmg + 10, target, pid));
                    out.add(Bullet.homingLaser(x + 20f, y - 10f,  4.0f, -14f, dmg + 10, target, pid));
                }
            } else if (spec.weaponType == GameConfig.WEAPON_VULCAN) {
                if (sfx != null) sfx.play(GameConfig.SFX_SHOOT);
                if (lvl == 1) {
                    out.add(Bullet.player(x - 7f, y - 18f, 0f, -14f, Bullet.TYPE_VULCAN, dmg, pid));
                    out.add(Bullet.player(x + 7f, y - 18f, 0f, -14f, Bullet.TYPE_VULCAN, dmg, pid));
                } else if (lvl == 2) {
                    out.add(Bullet.player(x - 11f, y - 16f, 0f, -15f, Bullet.TYPE_VULCAN, dmg, pid));
                    out.add(Bullet.player(x, y - 22f, 0f, -16f, Bullet.TYPE_VULCAN, dmg + 5, pid));
                    out.add(Bullet.player(x + 11f, y - 16f, 0f, -15f, Bullet.TYPE_VULCAN, dmg, pid));
                } else {
                    out.add(Bullet.player(x - 14f, y - 14f, -1.3f, -15f, Bullet.TYPE_VULCAN, dmg, pid));
                    out.add(Bullet.player(x - 5f, y - 20f, 0f, -16f, Bullet.TYPE_VULCAN, dmg, pid));
                    out.add(Bullet.player(x + 5f, y - 20f, 0f, -16f, Bullet.TYPE_VULCAN, dmg, pid));
                    out.add(Bullet.player(x + 14f, y - 14f,  1.3f, -15f, Bullet.TYPE_VULCAN, dmg, pid));
                }
                if (lvl >= 4) {
                    out.add(Bullet.player(x - 21f, y - 8f, -3.2f, -13f, Bullet.TYPE_VULCAN, dmg - 4, pid));
                    out.add(Bullet.player(x + 21f, y - 8f,  3.2f, -13f, Bullet.TYPE_VULCAN, dmg - 4, pid));
                }
                if (lvl >= 5) {
                    out.add(Bullet.homingMissile(x - 18f, y, -2.8f, -6f, dmg + 10, target, pid));
                    out.add(Bullet.homingMissile(x + 18f, y,  2.8f, -6f, dmg + 10, target, pid));
                }
            } else if (spec.weaponType == GameConfig.WEAPON_SPREAD) {
                if (sfx != null) sfx.play(GameConfig.SFX_SHOOT);
                int count = (lvl == 1) ? 3 : (lvl <= 3 ? 5 : 7);
                float spread = (lvl <= 2) ? 11f : 14f;
                for (int i = 0; i < count; i++) {
                    double rad = Math.toRadians(-90.0 + (i - (count - 1) * 0.5) * spread);
                    out.add(Bullet.player(x, y - 16f, (float) Math.cos(rad) * 13f,
                            (float) Math.sin(rad) * 13f, Bullet.TYPE_SPREAD, dmg, pid));
                }
            } else if (spec.weaponType == GameConfig.WEAPON_MISSILE) {
                if (sfx != null) sfx.play(GameConfig.SFX_SHOOT);
                out.add(Bullet.player(x - 9f, y - 18f, 0f, -14f, Bullet.TYPE_VULCAN, dmg, pid));
                out.add(Bullet.player(x + 9f, y - 18f, 0f, -14f, Bullet.TYPE_VULCAN, dmg, pid));
                if (lvl >= 2) {
                    out.add(Bullet.homingMissile(x - 16f, y, -3.6f, -4.5f, dmg + 6, target, pid));
                    out.add(Bullet.homingMissile(x + 16f, y,  3.6f, -4.5f, dmg + 6, target, pid));
                }
                if (lvl >= 4) {
                    out.add(Bullet.player(x - 4f, y - 22f, 0f, -16f, Bullet.TYPE_VULCAN, dmg + 8, pid));
                    out.add(Bullet.player(x + 4f, y - 22f, 0f, -16f, Bullet.TYPE_VULCAN, dmg + 8, pid));
                }
            } else {
                if (sfx != null) sfx.play(GameConfig.SFX_LASER);
                out.add(Bullet.homingLaser(x - 9f, y - 20f, -1.8f, -16f, dmg + 12, target, pid));
                out.add(Bullet.homingLaser(x + 9f, y - 20f,  1.8f, -16f, dmg + 12, target, pid));
                if (lvl >= 2) out.add(Bullet.homingLaser(x, y - 26f, 0f, -18f, dmg + 16, target, pid));
                if (lvl >= 3) {
                    out.add(Bullet.player(x - 19f, y - 12f, -2.2f, -15f, Bullet.TYPE_VULCAN, dmg, pid));
                    out.add(Bullet.player(x + 19f, y - 12f,  2.2f, -15f, Bullet.TYPE_VULCAN, dmg, pid));
                }
                if (lvl >= 5) {
                    out.add(Bullet.homingLaser(x - 26f, y - 8f, -4.4f, -14f, dmg + 10, target, pid));
                    out.add(Bullet.homingLaser(x + 26f, y - 8f,  4.4f, -14f, dmg + 10, target, pid));
                }
            }

            // 組合體僚機 (2~3 機) 同步齊射
            int wingDmg = 15 + lvl * 3;
            if (formationUnits >= 2) {
                float rx = x + 32f, ry = y + 10f;
                if (hasLaser) {
                    out.add(Bullet.homingLaser(rx, ry - 12f, 1.4f, -15f, wingDmg + 5, target, pid));
                } else {
                    out.add(Bullet.player(rx, ry - 10f, 0f, -14.5f, Bullet.TYPE_WINGMAN, wingDmg, pid));
                }
            }
            if (formationUnits >= 3) {
                float lx = x - 32f, ly = y + 10f;
                if (hasLaser) {
                    out.add(Bullet.homingLaser(lx, ly - 12f, -1.4f, -15f, wingDmg + 5, target, pid));
                } else {
                    out.add(Bullet.player(lx, ly - 10f, 0f, -14.5f, Bullet.TYPE_WINGMAN, wingDmg, pid));
                }
            }
            return out.size() - before;
        }
    }

    // ==================== 子彈 (P1 金青光譜 vs P2 翠綠紫電光譜，精細半尺寸) ====================
    public static final class Bullet {
        public static final int TYPE_VULCAN = 0;
        public static final int TYPE_SPREAD = 1;
        public static final int TYPE_MISSILE = 2;
        public static final int TYPE_LASER = 3;
        public static final int TYPE_WINGMAN = 4;
        public static final int TYPE_ENEMY = 10;
        public static final int TYPE_TANK_SHELL = 11;
        public static final int TYPE_BOSS_HEAVY = 12;
        public static final int TYPE_BOSS_LASER = 13;

        public float x, y, vx, vy;
        public float prevX, prevY;
        public final int type;
        public final int damage;
        public final boolean isPlayer;
        public final int playerId; // 1=P1, 2=P2, 0=敵彈
        public final float radius;
        public boolean alive = true;
        public boolean homing = false;
        public float homingSpeed = 0f;
        public float turnRate = 0f;
        public float angle = 0f;
        public Targetable target;

        private Bullet(float x, float y, float vx, float vy, int type, int damage,
                       boolean isPlayer, int playerId, float radius) {
            this.x = x;
            this.y = y;
            this.prevX = x;
            this.prevY = y;
            this.vx = vx;
            this.vy = vy;
            this.type = type;
            this.damage = damage;
            this.isPlayer = isPlayer;
            this.playerId = playerId;
            this.radius = radius;
            this.angle = (float) Math.atan2(vy, vx);
        }

        public static Bullet player(float x, float y, float vx, float vy, int type, int damage) {
            return player(x, y, vx, vy, type, damage, 1);
        }

        public static Bullet player(float x, float y, float vx, float vy, int type, int damage, int playerId) {
            return new Bullet(x, y, vx, vy, type, damage, true, playerId, 3.5f);
        }

        public static Bullet homingMissile(float x, float y, float vx, float vy, int damage, Targetable target, int playerId) {
            Bullet b = new Bullet(x, y, vx, vy, TYPE_MISSILE, damage, true, playerId, 3.8f);
            b.homing = true;
            b.homingSpeed = 9.2f;
            b.turnRate = 0.09f;
            b.target = target;
            return b;
        }

        public static Bullet homingLaser(float x, float y, float vx, float vy, int damage, Targetable target, int playerId) {
            Bullet b = new Bullet(x, y, vx, vy, TYPE_LASER, damage, true, playerId, 4.2f);
            b.homing = true;
            b.homingSpeed = 15.5f;
            b.turnRate = 0.17f;
            b.target = target;
            return b;
        }

        public static Bullet enemy(float x, float y, float vx, float vy, int type) {
            float r = (type == TYPE_BOSS_HEAVY) ? 7.5f : (type == TYPE_TANK_SHELL ? 6f : 4.8f);
            return new Bullet(x, y, vx, vy, type, 10, false, 0, r);
        }

        public void update(float dt) {
            prevX = x;
            prevY = y;
            if (homing) {
                if (target != null && target.isAliveTarget()) {
                    float desired = (float) Math.atan2(target.getY() - y, target.getX() - x);
                    float diff = wrapAngle(desired - angle);
                    angle += Math.max(-turnRate, Math.min(turnRate, diff));
                    vx = (float) Math.cos(angle) * homingSpeed;
                    vy = (float) Math.sin(angle) * homingSpeed;
                } else {
                    vx *= 0.90f;
                    vy = -(float) Math.sqrt(Math.max(1f, homingSpeed * homingSpeed - vx * vx));
                    angle = (float) Math.atan2(vy, vx);
                }
            }
            x += vx * dt * 60f;
            y += vy * dt * 60f;
            if (x < -36f || x > GameConfig.WORLD_WIDTH + 36f || y < -46f || y > GameConfig.WORLD_HEIGHT + 46f) {
                alive = false;
            }
        }

        private static float wrapAngle(float a) {
            while (a > Math.PI) a -= (float) (2.0 * Math.PI);
            while (a < -Math.PI) a += (float) (2.0 * Math.PI);
            return a;
        }
    }

    // ==================== 戰果寶物 (P/S/B/W/L) ====================
    public static final class PowerUp {
        public float x, y, vx, vy;
        public final char type;
        public final float radius = 16f;
        public boolean alive = true;
        public int frame = 0;

        public PowerUp(float x, float y, char type, Random rng) {
            this.x = x;
            this.y = y;
            this.type = type;
            this.vx = (rng.nextFloat() * 1.4f) - 0.7f;
            this.vy = 1.2f + rng.nextFloat() * 0.9f;
        }

        public void update(float dt, float px, float py, boolean hasPlayer) {
            frame++;
            if (hasPlayer) {
                float dx = px - x;
                float dy = py - y;
                float dist = (float) Math.hypot(dx, dy);
                if (dist > 0.001f && dist < 145f) {
                    vx += (dx / dist) * 0.42f;
                    vy += (dy / dist) * 0.42f;
                }
            }
            x += vx * dt * 60f;
            y += vy * dt * 60f;
            if (x < 20f) { x = 20f; vx = Math.abs(vx); }
            else if (x > GameConfig.WORLD_WIDTH - 20f) { x = GameConfig.WORLD_WIDTH - 20f; vx = -Math.abs(vx); }
            if (y > GameConfig.WORLD_HEIGHT + 36f) alive = false;
        }
    }

    // ==================== 敵機 (支援上下左右四向突入，1~2 擊潰敗) ====================
    public static final class Enemy implements Targetable {
        public static final int KIND_SCOUT = 0;
        public static final int KIND_INTERCEPTOR = 1;
        public static final int KIND_BOMBER = 2;
        public static final int KIND_GUNSHIP = 3;
        public static final int KIND_DESTROYER = 4;

        public static final int DIR_TOP = 0;
        public static final int DIR_BOTTOM = 1;
        public static final int DIR_LEFT = 2;
        public static final int DIR_RIGHT = 3;

        public static final int PAT_STRAIGHT = 0;
        public static final int PAT_SINE = 1;
        public static final int PAT_SWOOP_LEFT = 2;
        public static final int PAT_SWOOP_RIGHT = 3;
        public static final int PAT_HOVER = 4;

        public float x, y, initX, initY;
        public final int kind;
        public final int dir;
        public final int pattern;
        public final float speed;
        public final float bulletMult;
        public final float radius;
        public final int score;
        public int hp, maxHp;
        public boolean alive = true;
        public boolean isSmoking = false;
        public float flashTimer = 0f;
        public float time = 0f;
        public float fireTimer;

        public Enemy(float x, float y, int kind, int dir, int pattern, float speed, float bulletMult, Random rng) {
            this.x = x;
            this.y = y;
            this.initX = x;
            this.initY = y;
            this.kind = kind;
            this.dir = dir;
            this.pattern = pattern;
            this.speed = speed;
            this.bulletMult = bulletMult;
            switch (kind) {
                case KIND_INTERCEPTOR: hp = 45; radius = 17f; score = 180; break;
                case KIND_BOMBER:      hp = 48; radius = 23f; score = 350; break;
                case KIND_GUNSHIP:     hp = 85; radius = 28f; score = 600; break;
                case KIND_DESTROYER:   hp = 90; radius = 22f; score = 450; break;
                default:               hp = 25; radius = 15f; score = 100; break;
            }
            this.maxHp = hp;
            this.fireTimer = 0.7f + rng.nextFloat() * 1.6f;
        }

        @Override public float getX() { return x; }
        @Override public float getY() { return y; }
        @Override public boolean isAliveTarget() { return alive; }

        public void update(float dt) {
            time += dt;
            flashTimer = Math.max(0f, flashTimer - dt);
            float step = speed * dt * 60f;
            if (dir == DIR_BOTTOM) {
                y -= step;
                if (pattern == PAT_SINE) x = initX + 58f * (float) Math.sin(time * 2.5f);
                else if (pattern == PAT_SWOOP_LEFT) x -= 1.6f * dt * 60f;
                else if (pattern == PAT_SWOOP_RIGHT) x += 1.6f * dt * 60f;
                if (y < -65f || x < -65f || x > GameConfig.WORLD_WIDTH + 65f) alive = false;
            } else if (dir == DIR_LEFT) {
                x += step;
                if (pattern == PAT_SINE) y = initY + 55f * (float) Math.sin(time * 2.5f);
                else if (pattern == PAT_SWOOP_LEFT) y -= 1.4f * dt * 60f;
                else if (pattern == PAT_SWOOP_RIGHT) y += 1.4f * dt * 60f;
                if (x > GameConfig.WORLD_WIDTH + 65f || y < -65f || y > GameConfig.WORLD_HEIGHT + 65f) alive = false;
            } else if (dir == DIR_RIGHT) {
                x -= step;
                if (pattern == PAT_SINE) y = initY + 55f * (float) Math.sin(time * 2.5f);
                else if (pattern == PAT_SWOOP_LEFT) y -= 1.4f * dt * 60f;
                else if (pattern == PAT_SWOOP_RIGHT) y += 1.4f * dt * 60f;
                if (x < -65f || y < -65f || y > GameConfig.WORLD_HEIGHT + 65f) alive = false;
            } else {
                if (pattern == PAT_HOVER) {
                    y += step * 0.42f;
                    x = initX + 20f * (float) Math.sin(time * 1.2f);
                } else {
                    y += step;
                    if (pattern == PAT_SINE) x = initX + 58f * (float) Math.sin(time * 2.5f);
                    else if (pattern == PAT_SWOOP_LEFT) x -= 1.6f * dt * 60f;
                    else if (pattern == PAT_SWOOP_RIGHT) x += 1.6f * dt * 60f;
                }
                if (y > GameConfig.WORLD_HEIGHT + 65f || x < -65f || x > GameConfig.WORLD_WIDTH + 65f) alive = false;
            }
        }

        public void checkShoot(float dt, float px, float py, List<Bullet> out, Random rng) {
            if (!alive || y < 50f || y > GameConfig.WORLD_HEIGHT - 80f || x < 10f || x > GameConfig.WORLD_WIDTH - 10f) return;
            fireTimer -= dt;
            if (fireTimer > 0f) return;
            float safe = Math.max(0.2f, bulletMult);
            fireTimer = (1.5f + rng.nextFloat() * 1.3f) / safe;
            double ang = Math.atan2(py - y, px - x);
            float spd = 4.6f * safe;

            if (kind == KIND_SCOUT) {
                out.add(Bullet.enemy(x, y + 8f, (float) Math.cos(ang) * spd, (float) Math.sin(ang) * spd, Bullet.TYPE_ENEMY));
            } else if (kind == KIND_INTERCEPTOR) {
                out.add(Bullet.enemy(x - 5f, y + 6f, (float) Math.cos(ang) * (spd + 0.8f), (float) Math.sin(ang) * (spd + 0.8f), Bullet.TYPE_ENEMY));
                out.add(Bullet.enemy(x + 5f, y + 6f, (float) Math.cos(ang) * (spd + 0.8f), (float) Math.sin(ang) * (spd + 0.8f), Bullet.TYPE_ENEMY));
            } else {
                int count = (kind == KIND_GUNSHIP) ? 5 : 3;
                for (int i = 0; i < count; i++) {
                    double cur = ang + Math.toRadians((i - (count - 1) * 0.5) * 16.0);
                    out.add(Bullet.enemy(x, y + 10f, (float) Math.cos(cur) * spd, (float) Math.sin(cur) * spd, Bullet.TYPE_ENEMY));
                }
            }
        }

        public boolean takeDamage(int dmg) {
            hp -= dmg;
            flashTimer = 0.08f;
            if (hp <= 0) {
                alive = false;
                return true;
            }
            isSmoking = true;
            return false;
        }
    }

    // ==================== 陸地裝甲戰車 ====================
    public static final class Tank implements Targetable {
        public float x, y;
        public final float speed;
        public final float bulletMult;
        public final float radius = 17f;
        public final int score = 450;
        public int hp = 55;
        public float turretAngle = 90f;
        public float fireTimer;
        public float flashTimer = 0f;
        public boolean alive = true;
        public boolean isSmoking = false;

        public Tank(float x, float y, float speed, float bulletMult, Random rng) {
            this.x = x;
            this.y = y;
            this.speed = speed;
            this.bulletMult = bulletMult;
            this.fireTimer = 1.2f + rng.nextFloat() * 1.4f;
        }

        @Override public float getX() { return x; }
        @Override public float getY() { return y; }
        @Override public boolean isAliveTarget() { return alive; }

        public boolean takeDamage(int dmg, SoundSink sfx) {
            hp -= dmg;
            flashTimer = 0.08f;
            if (hp <= 0) {
                alive = false;
                if (sfx != null) sfx.play(GameConfig.SFX_TANK_EXPLOSION);
                return true;
            }
            isSmoking = true;
            return false;
        }
    }

    // ==================== 海面聯合艦隊 ====================
    public static final class FleetShip implements Targetable {
        public static final int SHIP_GUNBOAT = 0;
        public static final int SHIP_CRUISER = 1;
        public static final int SHIP_CARRIER = 2;
        public static final int SHIP_BATTLESHIP = 3;
        public static final int SHIP_DREADNOUGHT = 4;

        public float x, y;
        public final int shipType;
        public final float speed;
        public final float bulletMult;
        public final float width, length, radius;
        public final int score;
        public int hp, maxHp;
        public boolean alive = true;
        public boolean sinking = false;
        public float sinkTimer = 0f;
        public float flashTimer = 0f;
        public float fireTimer;
        public float launchTimer;

        public FleetShip(float x, float y, int shipType, float speed, float bulletMult, Random rng) {
            this.x = GameEngine.clampToSeaLane(x);
            this.y = y;
            this.shipType = shipType;
            this.speed = speed;
            this.bulletMult = bulletMult;
            switch (shipType) {
                case SHIP_DREADNOUGHT: width = 52f; length = 128f; hp = 440; score = 3500; radius = 32f; break;
                case SHIP_BATTLESHIP:  width = 46f; length = 112f; hp = 320; score = 2500; radius = 28f; break;
                case SHIP_CARRIER:     width = 44f; length = 108f; hp = 280; score = 2200; radius = 26f; break;
                case SHIP_CRUISER:     width = 34f; length = 82f;  hp = 180; score = 1500; radius = 22f; break;
                default:               width = 24f; length = 50f;  hp = 75;  score = 650;  radius = 15f; break;
            }
            this.maxHp = hp;
            this.fireTimer = 1.0f + rng.nextFloat() * 1.4f;
            this.launchTimer = 2.8f + rng.nextFloat() * 1.5f;
        }

        @Override public float getX() { return x; }
        @Override public float getY() { return y; }
        @Override public boolean isAliveTarget() { return alive && !sinking; }

        public boolean takeDamage(int dmg, SoundSink sfx) {
            if (sinking || !alive) return false;
            hp -= dmg;
            flashTimer = 0.08f;
            if (hp <= 0) {
                hp = 0;
                sinking = true;
                if (sfx != null) sfx.play(GameConfig.SFX_SHIP_EXPLOSION);
                return true;
            }
            return false;
        }
    }

    // ==================== 中型大魔王 (Mid-Boss) ====================
    public static final class MidBoss implements Targetable {
        public final String name;
        public float x, y, targetY = 175f;
        public final float radius = 42f;
        public int hp, maxHp;
        public final float bulletMult;
        public boolean entering = true;
        public boolean alive = true;
        public boolean defeated = false;
        public float moveDir = 1f;
        public float moveTimer = 0f;
        public float attackTimer = 1.0f;
        public int patternPhase = 0;
        public float flashTimer = 0f;
        public float deathTimer = 0f;

        public MidBoss(GameConfig.StageSpec stage) {
            this.name = stage.midBossName;
            this.hp = stage.midBossHp;
            this.maxHp = Math.max(1, stage.midBossHp);
            this.bulletMult = stage.bulletSpeedMult;
            this.x = GameConfig.WORLD_WIDTH * 0.5f;
            this.y = -85f;
        }

        @Override public float getX() { return x; }
        @Override public float getY() { return y; }
        @Override public boolean isAliveTarget() { return alive && !entering && !defeated; }

        public void update(float dt) {
            flashTimer = Math.max(0f, flashTimer - dt);
            if (defeated) {
                deathTimer += dt;
                y += 18f * dt;
                if (deathTimer > 2.0f) alive = false;
                return;
            }
            if (entering) {
                y += 80f * dt;
                if (y >= targetY) { y = targetY; entering = false; }
                return;
            }
            moveTimer += dt;
            x += 1.9f * moveDir * dt * 60f;
            if (x > GameConfig.WORLD_WIDTH - radius - 22f) moveDir = -1f;
            else if (x < radius + 22f) moveDir = 1f;
            y = targetY + 24f * (float) Math.sin(moveTimer * 1.7f);
        }

        public void attack(float dt, float px, float py, List<Bullet> out) {
            if (entering || defeated || !alive) return;
            attackTimer -= dt;
            if (attackTimer > 0f) return;
            float safe = Math.max(0.2f, bulletMult);
            patternPhase = (patternPhase + 1) % 3;
            attackTimer = 1.05f / safe;
            double ang = Math.atan2(py - y, px - x);
            float spd = 5.0f * safe;

            if (patternPhase == 0) {
                for (int deg = -28; deg <= 28; deg += 14) {
                    double rad = ang + Math.toRadians(deg);
                    out.add(Bullet.enemy(x, y + 22f, (float) Math.cos(rad) * spd, (float) Math.sin(rad) * spd, Bullet.TYPE_ENEMY));
                }
            } else if (patternPhase == 1) {
                out.add(Bullet.enemy(x - 22f, y + 16f, (float) Math.cos(ang) * (spd + 1.0f), (float) Math.sin(ang) * (spd + 1.0f), Bullet.TYPE_BOSS_HEAVY));
                out.add(Bullet.enemy(x + 22f, y + 16f, (float) Math.cos(ang) * (spd + 1.0f), (float) Math.sin(ang) * (spd + 1.0f), Bullet.TYPE_BOSS_HEAVY));
            } else {
                for (int i = -1; i <= 1; i++) {
                    out.add(Bullet.enemy(x + i * 24f, y + 20f, 0f, spd + 1.8f, Bullet.TYPE_BOSS_LASER));
                }
            }
        }

        public boolean takeDamage(int dmg, SoundSink sfx) {
            if (entering || defeated) return false;
            if (dmg >= maxHp) {
                hp = 0;
                defeated = true;
                if (sfx != null) sfx.play(GameConfig.SFX_BOSS_EXPLOSION);
                return true;
            }
            hp -= Math.max(1, (int) (dmg * 0.45f));
            flashTimer = 0.08f;
            if (hp <= 0) {
                hp = 0;
                defeated = true;
                if (sfx != null) sfx.play(GameConfig.SFX_BOSS_EXPLOSION);
                return true;
            }
            return false;
        }
    }

    // ==================== 關底三階段多型態大魔王 (支援 2P 雙大魔王) ====================
    public static final class Boss implements Targetable {
        public final int stageNum;
        public final int bossId; // 1 或 2
        public final String name;
        public final boolean isRagnarok;
        public float x, y, targetY;
        public final float radius;
        public int hp, maxHp;
        public final float bulletMult;
        public boolean entering = true;
        public boolean alive = true;
        public boolean defeated = false;
        public float moveDir;
        public float moveTimer = 0f;
        public float battleTime = 0f;
        public float attackTimer = 1.0f;
        public int patternPhase = 0;
        public float spiralAngle = 0f;
        public float flashTimer = 0f;
        public float deathTimer = 0f;

        public Boss(GameConfig.StageSpec stage) {
            this(stage, 1, false);
        }

        public Boss(GameConfig.StageSpec stage, int bossId, boolean isDual) {
            this.stageNum = stage.stage;
            this.bossId = bossId;
            this.name = isDual ? (stage.bossName + (bossId == 1 ? "(一號機)" : "(二號機)")) : stage.bossName;
            this.isRagnarok = stage.isRagnarok;
            this.hp = stage.bossHp;
            this.maxHp = Math.max(1, stage.bossHp);
            this.bulletMult = stage.bulletSpeedMult;
            this.radius = isRagnarok ? (isDual ? 52f : 62f) : (isDual ? 44f : 52f);
            if (isDual) {
                this.x = (bossId == 1) ? (GameConfig.WORLD_WIDTH * 0.28f) : (GameConfig.WORLD_WIDTH * 0.72f);
                this.targetY = (bossId == 1) ? 160f : 196f;
                this.moveDir = (bossId == 1) ? 1f : -1f;
                this.attackTimer = (bossId == 1) ? 0.9f : 1.4f;
            } else {
                this.x = GameConfig.WORLD_WIDTH * 0.5f;
                this.targetY = 165f;
                this.moveDir = 1f;
            }
            this.y = -110f;
        }

        @Override public float getX() { return x; }
        @Override public float getY() { return y; }
        @Override public boolean isAliveTarget() { return alive && !entering && !defeated; }

        public int getPhase() {
            float ratio = (float) hp / Math.max(1, maxHp);
            if (ratio > 0.66f) return 1;
            if (ratio > 0.33f) return 2;
            return 3;
        }

        public void update(float dt) {
            flashTimer = Math.max(0f, flashTimer - dt);
            if (defeated) {
                deathTimer += dt;
                y += 18f * dt;
                if (deathTimer > 2.6f) alive = false;
                return;
            }
            if (entering) {
                y += 65f * dt;
                if (y >= targetY) { y = targetY; entering = false; }
                return;
            }
            battleTime += dt;
            moveTimer += dt;
            int phase = getPhase();
            float spd = (phase == 3 ? 2.1f : 1.5f);
            x += spd * moveDir * dt * 60f;
            if (x > GameConfig.WORLD_WIDTH - radius - 22f) moveDir = -1f;
            else if (x < radius + 22f) moveDir = 1f;
            float amp = (phase == 3) ? 26f : 16f;
            y = targetY + amp * (float) Math.sin(moveTimer * (phase == 3 ? 2.0f : 1.2f));
        }

        public void attack(float dt, float px, float py, List<Bullet> out) {
            if (entering || defeated || !alive) return;
            attackTimer -= dt;
            spiralAngle = (spiralAngle + 12f * dt * 60f) % 360f;
            if (attackTimer > 0f) return;

            int phase = getPhase();
            float safe = Math.max(0.2f, bulletMult);
            float rateMult = (phase == 3) ? 1.28f : (phase == 2 ? 1.12f : 1.0f);
            patternPhase = (patternPhase + 1) % 4;
            attackTimer = (1.25f / safe) / rateMult;

            double ang = Math.atan2(py - y, px - x);
            float spd = 5.0f * safe;

            if (patternPhase == 0) {
                float[] offsets = (phase >= 2) ? new float[]{-36f, -14f, 14f, 36f} : new float[]{-24f, 24f};
                for (float ox : offsets) {
                    out.add(Bullet.enemy(x + ox, y + 26f, (float) Math.cos(ang) * (spd + 0.8f),
                            (float) Math.sin(ang) * (spd + 0.8f), Bullet.TYPE_BOSS_HEAVY));
                }
            } else if (patternPhase == 1) {
                int count = (phase == 3) ? 11 : (phase == 2 ? 8 : 6);
                float spread = (phase >= 2) ? 84f : 66f;
                for (int i = 0; i < count; i++) {
                    double deg = -spread * 0.5 + (i / (double) (count - 1)) * spread;
                    double rad = ang + Math.toRadians(deg);
                    out.add(Bullet.enemy(x, y + 28f, (float) Math.cos(rad) * spd, (float) Math.sin(rad) * spd, Bullet.TYPE_ENEMY));
                }
            } else if (patternPhase == 2) {
                int sc = (phase == 3) ? 9 : (phase == 2 ? 7 : 5);
                for (int i = 0; i < sc; i++) {
                    double rad = Math.toRadians(spiralAngle + i * (360.0 / sc));
                    out.add(Bullet.enemy(x, y + 18f, (float) Math.cos(rad) * (spd - 0.8f),
                            (float) Math.sin(rad) * (spd - 0.8f), Bullet.TYPE_BOSS_HEAVY));
                }
            } else {
                float[] lox = (phase == 3) ? new float[]{-44f, -22f, 0f, 22f, 44f} : new float[]{-30f, -10f, 10f, 30f};
                for (float ox : lox) {
                    out.add(Bullet.enemy(x + ox, y + 32f, 0f, spd + 2.4f, Bullet.TYPE_BOSS_LASER));
                }
            }
        }

        public boolean takeDamage(int dmg, SoundSink sfx) {
            if (entering || defeated) return false;
            if (dmg >= maxHp) {
                hp = 0;
                defeated = true;
                if (sfx != null) sfx.play(GameConfig.SFX_BOSS_EXPLOSION);
                return true;
            }
            hp -= Math.max(1, (int) (dmg * 0.34f));
            flashTimer = 0.08f;
            if (hp <= 0) {
                hp = 0;
                defeated = true;
                if (sfx != null) sfx.play(GameConfig.SFX_BOSS_EXPLOSION);
                return true;
            }
            return false;
        }
    }

    // ==================== 粒子特效 ====================
    public static final class Particle {
        public float x, y, vx, vy;
        public float radius, maxRadius;
        public float life, maxLife;
        public int color;
        public boolean ring;

        public Particle(float x, float y, float vx, float vy, float radius, float life, int color, boolean ring) {
            this.x = x;
            this.y = y;
            this.vx = vx;
            this.vy = vy;
            this.radius = radius;
            this.maxRadius = radius * 3.4f;
            this.life = life;
            this.maxLife = life;
            this.color = color;
            this.ring = ring;
        }

        public boolean update(float dt) {
            life -= dt;
            if (life <= 0f) return false;
            if (ring) {
                float t = 1f - (life / maxLife);
                radius = maxRadius * t;
            } else {
                x += vx * dt * 60f;
                y += vy * dt * 60f;
                vx *= 0.96f;
                vy *= 0.96f;
            }
            return true;
        }
    }
}
