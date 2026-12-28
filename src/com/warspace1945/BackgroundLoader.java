package com.warspace1945;

import android.app.ActivityManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.InputStream;

/**
 * 4K (2160x3840) 主題實境背景圖資載入器。
 * 每次僅常駐當前關卡 1 張 RGB_565 貼圖，切關立即回收；低記憶體機種自動降採樣避免 OOM。
 */
final class BackgroundLoader {
    private final Context appContext;
    private final boolean lowRamDevice;

    private String loadedThemeId = null;
    private Bitmap currentBg4k = null;

    BackgroundLoader(Context context) {
        this.appContext = context.getApplicationContext();
        boolean lowRam = false;
        try {
            ActivityManager am = (ActivityManager) appContext.getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) lowRam = am.isLowRamDevice();
        } catch (Throwable ignored) {}
        this.lowRamDevice = lowRam;
    }

    Bitmap ensureTheme(GameConfig.ThemePalette theme) {
        if (theme.id.equals(loadedThemeId) && currentBg4k != null && !currentBg4k.isRecycled()) {
            return currentBg4k;
        }
        release();
        loadedThemeId = theme.id;
        String assetPath = theme.getAsset4kPath();
        int sample = lowRamDevice ? 2 : 1;
        currentBg4k = decodeAssetSafe(assetPath, sample);
        if (currentBg4k == null && sample == 1) {
            currentBg4k = decodeAssetSafe(assetPath, 2);
        }
        return currentBg4k;
    }

    void release() {
        if (currentBg4k != null && !currentBg4k.isRecycled()) {
            currentBg4k.recycle();
        }
        currentBg4k = null;
        loadedThemeId = null;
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
}
