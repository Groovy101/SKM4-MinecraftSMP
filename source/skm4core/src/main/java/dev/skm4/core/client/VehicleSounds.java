package dev.skm4.core.client;

import dev.skm4.core.SkmRegistry;
import dev.skm4.core.parcel.HahamoveVan;
import dev.skm4.core.ride.GerakCar;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Sounds of the Gerak car and the Hahamove van, all on the client: an engine that idles and revs with speed, tyres
 * rolling, the crunch of the ground under the wheels, and a brake squeal when it pulls up.
 */
public final class VehicleSounds {
    private VehicleSounds() {}

    private static final Set<Entity> PLAYING = Collections.newSetFromMap(new WeakHashMap<>());

    static void register() {
        NeoForge.EVENT_BUS.addListener(VehicleSounds::onJoin);
    }

    private static void onJoin(EntityJoinLevelEvent e) {
        if (!e.getLevel().isClientSide) return;
        Entity v = e.getEntity();
        if (!(v instanceof GerakCar || v instanceof HahamoveVan) || !PLAYING.add(v)) return;
        Minecraft mc = Minecraft.getInstance();
        Engine engine = new Engine(v);
        mc.getSoundManager().play(engine);
        mc.getSoundManager().play(new Tyres(v, engine));
    }

    /** Speed in blocks a tick, smoothed (the car and van move themselves on the client, a little each tick). */
    private abstract static class Loop extends AbstractTickableSoundInstance {
        final Entity vehicle;

        Loop(Entity vehicle, SoundEvent sound) {
            super(sound, SoundSource.NEUTRAL, SoundInstance.createUnseededRandom());
            this.vehicle = vehicle;
            looping = true;
            delay = 0;
            x = vehicle.getX();
            y = vehicle.getY() + 0.6;
            z = vehicle.getZ();
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        boolean follow() {
            if (vehicle.isRemoved()) {
                stop();
                return false;
            }
            x = vehicle.getX();
            y = vehicle.getY() + 0.6;
            z = vehicle.getZ();
            return true;
        }
    }

    /** Engine: idles quietly when parked, louder and higher as it speeds up. Also does the crunch and the brakes. */
    private static final class Engine extends Loop {
        double speed, rolled;
        private double topSpeed;

        Engine(Entity vehicle) {
            super(vehicle, SkmRegistry.VEHICLE_ENGINE.get());
            volume = 0.3F;
            pitch = 0.8F;
        }

        @Override
        public void tick() {
            if (!follow()) return;
            double raw = Math.hypot(vehicle.getX() - vehicle.xo, vehicle.getZ() - vehicle.zo);
            if (raw > 2) raw = 0; // a teleport, not driving
            speed = speed * 0.75 + raw * 0.25;
            float s = (float) Mth.clamp(speed / 0.35, 0, 1);
            volume = 0.3F + 0.45F * s;
            pitch = 0.8F + 0.75F * s;

            // Pulling up after a proper run: brakes squeal once.
            topSpeed = Math.max(topSpeed * 0.995, speed);
            if (topSpeed > 0.14 && raw < 0.01) {
                topSpeed = 0;
                play(SkmRegistry.VEHICLE_BRAKE.get(), 0.55F, 0.95F + vehicle.level().random.nextFloat() * 0.1F);
            }

            // The ground under the wheels, every block and a half or so.
            rolled += raw;
            if (rolled > 1.4) {
                rolled = 0;
                BlockPos below = BlockPos.containing(vehicle.getX(), vehicle.getY() - 0.2, vehicle.getZ());
                BlockState state = vehicle.level().getBlockState(below);
                if (!state.isAir()) {
                    SoundType type = state.getSoundType(vehicle.level(), below, vehicle);
                    play(type.getStepSound(), type.getVolume() * 0.35F, type.getPitch() * 0.7F);
                }
            }
        }

        private void play(SoundEvent sound, float vol, float pit) {
            Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(sound, SoundSource.NEUTRAL, vol, pit,
                    SoundInstance.createUnseededRandom(), vehicle.getX(), vehicle.getY() + 0.3, vehicle.getZ()));
        }
    }

    /** Tyres rolling on the road: silent standing still, up with speed. */
    private static final class Tyres extends Loop {
        private final Engine engine;

        Tyres(Entity vehicle, Engine engine) {
            super(vehicle, SkmRegistry.VEHICLE_TIRES.get());
            this.engine = engine;
            volume = 0.01F;
        }

        @Override
        public void tick() {
            if (!follow()) return;
            float s = (float) Mth.clamp(engine.speed / 0.35, 0, 1);
            volume = Math.max(0.01F, 0.7F * s);
            pitch = 0.75F + 0.45F * s;
        }
    }
}
