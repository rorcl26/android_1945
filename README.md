# 1945 II WarSpace (Android)

使用**純 Android SDK 命令列工具鏈（零 Gradle）**建置的直向彈幕射擊遊戲，支援 Android 7.0–9.0（`minSdk 24` / `targetSdk 28`）。

## 4K 戰區場景預覽

遊戲內建 13 組 `4K (2160×3840) WebP` 空拍實境無縫捲動背景，切關時自動釋放舊貼圖以維持 Android 9 記憶體穩定：

| 黎明海面 | 夕陽海岸 | 極光戰區 | 火山空域 |
| :---: | :---: | :---: | :---: |
| ![黎明海面](assets/bg_4k/bg_ocean_dawn_4k.webp) | ![夕陽海岸](assets/bg_4k/bg_sunset_coast_4k.webp) | ![極光戰區](assets/bg_4k/bg_aurora_4k.webp) | ![火山空域](assets/bg_4k/bg_volcano_4k.webp) |

<details>
<summary>查看更多戰區背景（共 13 組）</summary>

| 珊瑚礁海域 | 荒漠戰線 | 叢林前線 | 工業基地 |
| :---: | :---: | :---: | :---: |
| ![珊瑚礁海域](assets/bg_4k/bg_coral_reef_4k.webp) | ![荒漠戰線](assets/bg_4k/bg_desert_4k.webp) | ![叢林前線](assets/bg_4k/bg_jungle_4k.webp) | ![工業基地](assets/bg_4k/bg_industrial_4k.webp) |

| 極地冰原 | 夜海決戰 | 雷暴風眼 | 血月空戰 |
| :---: | :---: | :---: | :---: |
| ![極地冰原](assets/bg_4k/bg_arctic_ice_4k.webp) | ![夜海決戰](assets/bg_4k/bg_night_ocean_4k.webp) | ![雷暴風眼](assets/bg_4k/bg_thunderstorm_4k.webp) | ![血月空戰](assets/bg_4k/bg_blood_moon_4k.webp) |

| 平流層高空 |
| :---: |
| ![平流層高空](assets/bg_4k/bg_stratosphere_4k.webp) |

</details>

> **實機截圖 / GIF 待補**：接上 Android 裝置或模擬器後，可將實機畫面存放於 `docs/`（如 `docs/screenshot-gameplay.png`、`docs/demo.gif`）並嵌於此區塊上方。

## 專案特色

- **零 Gradle 建置流程**：直接透過 `aapt` → `javac` → `d8` → `zipalign` → `apksigner` 完成資源編譯、DEX 轉換、對齊與 v1/v2 簽署。
- **核心邏輯與 UI 分離**：`GameEngine`、`TouchController`、`WaveSpawner`、`ParticleSystem`、`Entities`、`GameConfig` 不依賴 Android UI，可在純 JVM 環境執行 `GameEngineTest` 自動化測試。
- **可重現 Docker 建置環境**：透過 `Dockerfile.builder` 封裝 JDK 17、Android SDK 28 與 Build Tools 30.0.3。
- **內嵌高解析背景圖資**：包含 13 組 `4K WebP` 實境背景圖資（打包時透過 `-0 webp` 保持未壓縮以利快速載入）。
- **GitHub Actions CI**：每次 push / PR 自動執行測試、建置並上傳 APK Artifact。

## 目錄結構

```text
.
├── AndroidManifest.xml            # 應用程式資訊與相容性設定 (minSdk 24, targetSdk 28)
├── Dockerfile.builder             # Android SDK 命令列建置映像檔
├── build.sh                       # 6 步驟測試、編譯、打包、簽署與驗證腳本
├── assets/                        # 遊戲背景與靜態圖資 (bg_4k/*.webp)
├── res/                           # Android 資源檔
├── src/com/warspace1945/
│   ├── GameConfig.java            # 遊戲常數與參數設定
│   ├── Entities.java              # 遊戲實體定義
│   ├── TouchController.java       # 單人/雙人多點觸控與 UI 點擊分派（純 Java）
│   ├── WaveSpawner.java           # 敵機/坦克/艦隊/Boss 波次生成（純 Java）
│   ├── ParticleSystem.java        # 粒子與爆炸特效管理（純 Java）
│   ├── GameEngine.java            # 核心邏輯（純 Java，可獨立測試）
│   ├── BackgroundLoader.java      # 4K WebP 主題背景載入與記憶體回收
│   ├── HudAndOverlayRenderer.java # Top HUD、觸控按鈕、選機與結算畫面渲染
│   ├── GameRenderer.java          # 4K 背景捲動與戰場實體渲染
│   ├── GameSurfaceView.java       # SurfaceView 遊戲迴圈與觸控輸入
│   ├── SoundEngine.java           # 音效引擎
│   └── MainActivity.java          # Android 入口 Activity
├── test/
│   └── GameEngineTest.java        # 核心邏輯與單手觸控自動化測試
└── .github/workflows/
    └── build.yml                  # GitHub Actions 自動測試與建置流程
```

## 快速開始

### 1. 使用 Docker 建置與測試（推薦）

```bash
docker build -f Dockerfile.builder -t warspace1945-builder .
docker run --rm -v "$(pwd):/workspace" warspace1945-builder bash /workspace/build.sh
```

完成後，已簽署的 APK 會輸出至：

```text
dist/1945-II-WarSpace-Android9.apk
```

### 2. 安裝到 Android 裝置或模擬器

```bash
adb install -r dist/1945-II-WarSpace-Android9.apk
```

### 3. 僅執行核心邏輯測試（純 JVM，不需 Android SDK）

```bash
mkdir -p build/test_classes
javac --release 8 -encoding UTF-8 -d build/test_classes \
  src/com/warspace1945/GameConfig.java \
  src/com/warspace1945/Entities.java \
  src/com/warspace1945/TouchController.java \
  src/com/warspace1945/ParticleSystem.java \
  src/com/warspace1945/WaveSpawner.java \
  src/com/warspace1945/GameEngine.java \
  test/GameEngineTest.java
java -cp build/test_classes com.warspace1945.GameEngineTest
```

## 簽章金鑰設定

`build.sh` 預設會在專案根目錄建立並沿用 `warspace1945.jks`（已加入 `.gitignore`，不會被提交進版控），以便後續使用 `adb install -r` 直接覆蓋安裝升級。

亦可透過環境變數覆寫：

| 環境變數 | 說明 | 預設值 |
| --- | --- | --- |
| `KEYSTORE_PATH` | Keystore 檔案路徑 | `./warspace1945.jks` |
| `KEYSTORE_ALIAS` | 金鑰別名 | `warspace1945` |
| `KEYSTORE_PASS` | Keystore 密碼 | `android1945` |
| `KEY_PASS` | 金鑰密碼 | 同 `KEYSTORE_PASS` |

> **注意**：`AndroidManifest.xml` 目前 `targetSdkVersion` 為 `28`（Android 9）。若需在 Android 14+ 裝置上順利安裝或發布，請留意高版本系統對低 `targetSdk` 的安裝限制。
