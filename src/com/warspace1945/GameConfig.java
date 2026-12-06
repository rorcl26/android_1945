package com.warspace1945;

/**
 * 1945: 二戰空間（II War Space）- Android 9 單人/雙人觸控 + 4K 實境背景精簡版
 * 核心常數、4 款主戰機設定、20 大關卡與 13 組 4K (2160x3840) 空拍實境主題設定。
 */
public final class GameConfig {
    private GameConfig() {}

    // 邏輯畫面尺寸 (9:16 直向比例，精準對應 2160x3840 4K 實境長卷)
    public static final float WORLD_WIDTH = 540f;
    public static final float WORLD_HEIGHT = 960f;
    public static final float HUD_TOP_HEIGHT = 76f;
    public static final float HUD_BOTTOM_MARGIN = 28f;
    public static final int TARGET_FPS = 60;

    // 4K 實境背景標準解析度
    public static final int BG_4K_WIDTH = 2160;
    public static final int BG_4K_HEIGHT = 3840;

    // 玩家人數模式 (1P 單手觸控 / 2P 雙人同機多點觸控)
    public static final int MODE_1P = 1;
    public static final int MODE_2P = 2;

    // 核心生命與十分之一扣血規則 (嚴格保留原版規格)
    public static final int MAX_LIVES = 5;
    public static final int MAX_HP = 100;
    public static final int DAMAGE_PER_HIT = 10; // 每次中彈精準扣除 1/10 (10 HP)
    public static final float RESPAWN_INVULNERABLE_TIME = 3.0f;

    // 觸控操控參數
    public static final float TOUCH_DRAG_GAIN = 1.18f;
    public static final long DOUBLE_TAP_WINDOW_MS = 280L;
    public static final float DOUBLE_TAP_MAX_DIST = 54f;

    // 1P 單手特技按鈕 (右下 / 左下可切換)
    public static final float SKILL_BTN_RADIUS = 46f;
    public static final float SKILL_BTN_Y = WORLD_HEIGHT - 84f;
    public static final float SKILL_BTN_X_RIGHT = WORLD_WIDTH - 68f;
    public static final float SKILL_BTN_X_LEFT = 68f;

    // 2P 雙人特技 / 復活按鈕 (P1 左下、P2 右下)
    public static final float SKILL_BTN_RADIUS_2P = 40f;
    public static final float SKILL_BTN_Y_2P = WORLD_HEIGHT - 74f;
    public static final float SKILL_BTN_X_P1 = 56f;
    public static final float SKILL_BTN_X_P2 = WORLD_WIDTH - 56f;

    // 1P 連射切換鈕 (置於特技按鈕對側底部)
    public static final float AUTOFIRE_BTN_W = 104f;
    public static final float AUTOFIRE_BTN_H = 38f;
    public static final float AUTOFIRE_BTN_Y = WORLD_HEIGHT - 64f;

    // 遊戲狀態常數
    public static final int STATE_SELECT = 0;
    public static final int STATE_PLAYING = 1;
    public static final int STATE_BOSS_WARNING = 2;
    public static final int STATE_STAGE_CLEAR = 3;
    public static final int STATE_GAME_OVER = 4;
    public static final int STATE_VICTORY = 5;
    public static final int STATE_PAUSED = 6;

    // 武器與特技類型
    public static final int WEAPON_VULCAN = 0;
    public static final int WEAPON_SPREAD = 1;
    public static final int WEAPON_MISSILE = 2;
    public static final int WEAPON_LASER = 3;

    public static final int SPECIAL_ROLL = 0;
    public static final int SPECIAL_SHIELD = 1;

    // 音效事件 ID
    public static final int SFX_SHOOT = 0;
    public static final int SFX_LASER = 1;
    public static final int SFX_EXPLOSION = 2;
    public static final int SFX_TANK_EXPLOSION = 3;
    public static final int SFX_SHIP_EXPLOSION = 4;
    public static final int SFX_BOSS_EXPLOSION = 5;
    public static final int SFX_POWERUP = 6;
    public static final int SFX_PLAYER_HIT = 7;
    public static final int SFX_ROLL = 8;
    public static final int SFX_SHIELD = 9;
    public static final int SFX_BOSS_ALERT = 10;
    public static final int SFX_VICTORY = 11;

    public static final class FighterSpec {
        public final String id;
        public final String name;
        public final String subtitle;
        public final String specialName;
        public final int weaponType;
        public final int specialType;
        public final float speed;
        public final float fireRate;
        public final float specialCooldown;
        public final float specialDuration;
        public final int primaryColor;
        public final int accentColor;

        public FighterSpec(String id, String name, String subtitle, String specialName,
                           int weaponType, int specialType, float speed, float fireRate,
                           float specialCooldown, float specialDuration,
                           int primaryColor, int accentColor) {
            this.id = id;
            this.name = name;
            this.subtitle = subtitle;
            this.specialName = specialName;
            this.weaponType = weaponType;
            this.specialType = specialType;
            this.speed = speed;
            this.fireRate = fireRate;
            this.specialCooldown = specialCooldown;
            this.specialDuration = specialDuration;
            this.primaryColor = primaryColor;
            this.accentColor = accentColor;
        }
    }

    public static final FighterSpec[] FIGHTERS = new FighterSpec[] {
        new FighterSpec(
            "p38_lightning", "P-38 閃電", "雙發高速穿甲火神砲", "360° 翻轉閃避",
            WEAPON_VULCAN, SPECIAL_ROLL, 6.5f, 0.12f, 3.0f, 1.2f,
            0xFF4682B4, 0xFFFFD700
        ),
        new FighterSpec(
            "f4u_corsair", "F4U 海盜", "重裝折翼廣角散彈", "全防禦能量護盾",
            WEAPON_SPREAD, SPECIAL_SHIELD, 5.6f, 0.15f, 4.5f, 2.5f,
            0xFF1E3C8C, 0xFFFF6432
        ),
        new FighterSpec(
            "bf109_falcon", "BF-109 獵鷹", "高速機砲與追蹤飛彈", "戰術翻轉閃避",
            WEAPON_MISSILE, SPECIAL_ROLL, 6.2f, 0.13f, 3.2f, 1.2f,
            0xFF506E50, 0xFFFF3232
        ),
        new FighterSpec(
            "zero_phantom", "零式改 幻影", "高能穿透追蹤雷射", "能量防禦力場",
            WEAPON_LASER, SPECIAL_SHIELD, 6.0f, 0.11f, 4.0f, 2.2f,
            0xFF289678, 0xFF32E6F0
        )
    };

    public static final class ThemePalette {
        public final String id;
        public final int seaDeep;
        public final int tintColor;
        public final int cloudColor;
        public final int cloudAlpha;
        public final boolean hasLightning;
        public final boolean hasAurora;

        public ThemePalette(String id, int seaDeep, int tintColor,
                            int cloudColor, int cloudAlpha,
                            boolean hasLightning, boolean hasAurora) {
            this.id = id;
            this.seaDeep = seaDeep;
            this.tintColor = tintColor;
            this.cloudColor = cloudColor;
            this.cloudAlpha = cloudAlpha;
            this.hasLightning = hasLightning;
            this.hasAurora = hasAurora;
        }

        public String getAsset4kPath() {
            return "bg_4k/bg_" + id + "_4k.webp";
        }
    }

    public static final ThemePalette[] THEMES = new ThemePalette[] {
        new ThemePalette("ocean_dawn",   0xFF143A60, 0x0EFFF0D2, 0xFFFFF6E6, 62, false, false),
        new ThemePalette("coral_reef",   0xFF0E4B73, 0x1228C8DC, 0xFFF2FCFF, 66, false, false),
        new ThemePalette("night_ocean",  0xFF081020, 0x260A1024, 0xFF556991, 48, false, false),
        new ThemePalette("volcano",      0xFF1A1626, 0x1EFF320A, 0xFFC3AFA8, 56, false, false),
        new ThemePalette("jungle",       0xFF123E58, 0x141EA03C, 0xFFEEFCF2, 64, false, false),
        new ThemePalette("thunderstorm", 0xFF121624, 0x2C1E2337, 0xFF4B5069, 76, true,  false),
        new ThemePalette("sunset_coast", 0xFF2A3052, 0x1EFF7828, 0xFFFFD7B9, 66, false, false),
        new ThemePalette("arctic_ice",   0xFF2A4E70, 0x14A0DCFF, 0xFFEBF8FF, 66, false, false),
        new ThemePalette("desert",       0xFF1E415F, 0x16F0C882, 0xFFFCF0DC, 58, false, false),
        new ThemePalette("stratosphere", 0xFF102858, 0x14508CF0, 0xFFF8FCFF, 62, false, false),
        new ThemePalette("industrial",   0xFF19232D, 0x1C3C414B, 0xFF7D828C, 58, false, false),
        new ThemePalette("aurora",       0xFF0E2030, 0x1814B478, 0xFF73AF9B, 52, false, true),
        new ThemePalette("blood_moon",   0xFF26121C, 0x26DC141E, 0xFFB48C96, 60, false, false)
    };

    public static ThemePalette getTheme(String id) {
        for (ThemePalette t : THEMES) {
            if (t.id.equals(id)) return t;
        }
        return THEMES[0];
    }

    public static final class StageSpec {
        public final int stage;
        public final String title;
        public final String themeId;
        public final String midBossName;
        public final int midBossHp;
        public final float midBossTime;
        public final String bossName;
        public final int bossHp;
        public final float spawnDuration;
        public final float enemyDensity;
        public final float bulletSpeedMult;
        public final boolean isRagnarok;

        public StageSpec(int stage, String title, String themeId,
                         String midBossName, int midBossHp, float midBossTime,
                         String bossName, int bossHp, float spawnDuration,
                         float enemyDensity, float bulletSpeedMult, boolean isRagnarok) {
            this.stage = stage;
            this.title = title;
            this.themeId = themeId;
            this.midBossName = midBossName;
            this.midBossHp = midBossHp;
            this.midBossTime = midBossTime;
            this.bossName = bossName;
            this.bossHp = bossHp;
            this.spawnDuration = spawnDuration;
            this.enemyDensity = enemyDensity;
            this.bulletSpeedMult = bulletSpeedMult;
            this.isRagnarok = isRagnarok;
        }
    }

    public static final StageSpec[] STAGES = new StageSpec[] {
        new StageSpec(1,  "第01關：太平洋群島",   "ocean_dawn",   "疾隼中隊機", 3200,  34f, "暴風隼超重機", 7500,  72f, 1.05f, 0.95f, false),
        new StageSpec(2,  "第02關：珊瑚礁要塞",   "coral_reef",   "海狼重空機", 3600,  35f, "天鷹座可變機", 8500,  74f, 1.10f, 1.00f, false),
        new StageSpec(3,  "第03關：午夜深海",     "night_ocean",  "黑豹匿蹤機", 4000,  36f, "黑夜幽靈旗艦", 9500,  76f, 1.15f, 1.05f, false),
        new StageSpec(4,  "第04關：火山群島",     "volcano",      "炎翼突擊機", 4400,  37f, "炎魔鳳凰重機", 10500, 78f, 1.20f, 1.08f, false),
        new StageSpec(5,  "第05關：密林要塞",     "jungle",       "巨犀突擊機", 4800,  38f, "泰坦猛禽要塞", 11800, 80f, 1.25f, 1.12f, false),
        new StageSpec(6,  "第06關：雷暴積雲",     "thunderstorm", "電弧截擊機", 5200,  39f, "鳴神前掠神機", 13000, 82f, 1.30f, 1.15f, false),
        new StageSpec(7,  "第07關：夕陽海灣",     "sunset_coast", "紅鳶突擊機", 5600,  40f, "海象突擊王",   14200, 84f, 1.35f, 1.18f, false),
        new StageSpec(8,  "第08關：極地凍海",     "arctic_ice",   "白熊急凍機", 6000,  40f, "霜龍匿蹤超機", 15500, 85f, 1.40f, 1.20f, false),
        new StageSpec(9,  "第09關：荒漠峽谷",     "desert",       "沙蠍突擊機", 6500,  41f, "沙皇鷹突擊機", 16800, 86f, 1.45f, 1.22f, false),
        new StageSpec(10, "第10關：直布羅陀海峽", "ocean_dawn",   "深海巨齒機", 7000,  42f, "海妖女皇旗艦", 18200, 88f, 1.50f, 1.25f, false),
        new StageSpec(11, "第11關：平流層極速",   "stratosphere", "幻影幽靈機", 7500,  42f, "暗影掠奪者",   19600, 90f, 1.55f, 1.28f, false),
        new StageSpec(12, "第12關：百慕達海域",   "night_ocean",  "深淵狂濤艇", 8000,  43f, "利維坦之翼",   21000, 90f, 1.60f, 1.30f, false),
        new StageSpec(13, "第13關：工業重工要塞", "industrial",   "鐵壁電磁機", 8500,  44f, "雷神突擊機",   22500, 92f, 1.65f, 1.32f, false),
        new StageSpec(14, "第14關：極光夜空",     "aurora",       "碧影極光機", 9000,  44f, "幻象神鷲機",   24000, 94f, 1.70f, 1.35f, false),
        new StageSpec(15, "第15關：秘密孤島核心", "volcano",      "火蜥蜴試作機",9500, 45f, "九頭蛇核心",   25500, 95f, 1.75f, 1.38f, false),
        new StageSpec(16, "第16關：鋼鐵半島",     "industrial",   "鋼鐵衛士機", 10000, 45f, "鋼鐵之星王牌", 27000, 96f, 1.80f, 1.40f, false),
        new StageSpec(17, "第17關：血月汪洋",     "blood_moon",   "血刃旗艦機", 10800, 46f, "頂點神鷹機",   29000, 98f, 1.85f, 1.42f, false),
        new StageSpec(18, "第18關：風暴之眼",     "thunderstorm", "海燕重雷機", 11500, 47f, "宙斯雷霆機",   31000, 100f,1.90f, 1.45f, false),
        new StageSpec(19, "第19關：帝國大要塞",   "sunset_coast", "冥府先鋒機", 12200, 48f, "滅世之翼超機", 33500, 102f,1.95f, 1.48f, false),
        new StageSpec(20, "第20關：諸神黃昏核心", "stratosphere", "芬里爾極限機",13500, 50f, "諸神黃昏終極機",38000,105f,2.05f, 1.52f, true)
    };
}
