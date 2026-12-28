package com.warspace1945;

import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * 粒子與爆炸特效管理器 (純 Java 無 Android 相依)。
 * 集中管理粒子數量上限、命中火花、衝擊波爆炸與每幀生命週期更新。
 */
public final class ParticleSystem {
    public static final int MAX_PARTICLES = 160;

    private final List<Entities.Particle> particles;
    private final Random rng;

    public ParticleSystem(List<Entities.Particle> particles, Random rng) {
        this.particles = particles;
        this.rng = rng;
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

    public void update(float dt) {
        Iterator<Entities.Particle> it = particles.iterator();
        while (it.hasNext()) {
            if (!it.next().update(dt)) it.remove();
        }
    }

    public void clear() {
        particles.clear();
    }
}
