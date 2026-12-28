package igentuman.nc.entity.anomaly;

import igentuman.nc.config.Common;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.List;

public class PsychoAnomalyEntity extends AnomalyEntity {

    private int vexTimer = -1;

    public PsychoAnomalyEntity(EntityType<? extends Mob> type, Level level) {
        super(type, level);
    }

    @Override
    public AnomalyType getAnomalyType() {
        return AnomalyType.PSYCHO;
    }

    @Override
    protected double ambientParticleRadius() {
        return 2.5D;
    }

    @Override
    protected void applyEffects() {
        tickVexSpawn();

        int interval = Common.ANOMALY_CONFIG.PSYCHO_INTERVAL.get();
        if (!onInterval(interval)) {
            return;
        }
        double radius = Common.ANOMALY_CONFIG.PSYCHO_RADIUS.get();
        double r2 = radius * radius;
        int amplifier = Common.ANOMALY_CONFIG.PSYCHO_AMPLIFIER.get();
        int duration = interval + 40;
        List<Player> players = level().getEntitiesOfClass(Player.class, effectBox(radius),
                p -> p.isAlive() && !p.isCreative() && !p.isSpectator()
                        && p.position().distanceToSqr(position()) <= r2);
        for (Player player : players) {
            player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, duration, amplifier, false, false));
            player.addEffect(new MobEffectInstance(MobEffects.NAUSEA, duration, amplifier, false, false));
            player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, duration, amplifier, false, false));
            player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, duration, amplifier, false, false));
        }
    }

    @Override
    protected boolean checkCounterplay() {
        return false;
    }

    @Override
    protected boolean acceptsQ36Counterplay() {
        return true;
    }

    private void tickVexSpawn() {
        if (vexTimer < 0) {
            vexTimer = nextVexDelay();
        }
        if (--vexTimer > 0) {
            return;
        }
        vexTimer = nextVexDelay();

        int max = Common.ANOMALY_CONFIG.PSYCHO_VEX_MAX.get();
        if (max <= 0) {
            return;
        }
        double radius = Common.ANOMALY_CONFIG.PSYCHO_RADIUS.get();
        if (!hasPlayerInRadius(radius)) {
            return;
        }
        if (level().getEntitiesOfClass(Vex.class, effectBox(radius)).size() >= max) {
            return;
        }
        spawnVex();
    }

    private int nextVexDelay() {
        int base = Math.max(1, Common.ANOMALY_CONFIG.PSYCHO_VEX_INTERVAL.get());
        int jitter = Math.max(1, base / 4);
        return base - jitter + random.nextInt(jitter * 2 + 1);
    }

    private boolean hasPlayerInRadius(double radius) {
        double r2 = radius * radius;
        return !level().getEntitiesOfClass(Player.class, effectBox(radius),
                p -> p.isAlive() && !p.isSpectator()
                        && p.position().distanceToSqr(position()) <= r2).isEmpty();
    }

    private void spawnVex() {
        if (!(level() instanceof ServerLevel server)) {
            return;
        }
        Vex vex = EntityTypes.VEX.create(server, EntitySpawnReason.MOB_SUMMONED);
        if (vex == null) {
            return;
        }
        double angle = random.nextDouble() * Math.PI * 2.0;
        double dist = 1.0 + random.nextDouble() * 3.0;
        double x = getX() + Math.cos(angle) * dist;
        double z = getZ() + Math.sin(angle) * dist;
        double y = getY() + random.nextDouble() * 2.0;
        vex.snapTo(x, y, z, random.nextFloat() * 360.0F, 0.0F);
        vex.finalizeSpawn(server, server.getCurrentDifficultyAt(vex.blockPosition()),
                EntitySpawnReason.MOB_SUMMONED, null);
        int lifetime = Common.ANOMALY_CONFIG.PSYCHO_VEX_LIFETIME.get();
        if (lifetime > 0) {
            vex.setLimitedLife(lifetime);
        }
        server.addFreshEntity(vex);
    }
}
