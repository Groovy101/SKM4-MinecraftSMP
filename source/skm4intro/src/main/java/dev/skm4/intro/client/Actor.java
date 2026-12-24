package dev.skm4.intro.client;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.phys.Vec3;

/** A person in the film. Never ticks: every picture says anew where it stands and what it does. */
public final class Actor extends RemotePlayer {
    private final PlayerSkin skin;
    /** Moves arms, legs and head after the game's own walking. Angles in radians, like the game's models. */
    private Consumer<PlayerModel<?>> gesture;

    Actor(ClientLevel level, String name, ResourceLocation texture, boolean slim) {
        super(level, new GameProfile(UUID.nameUUIDFromBytes(("skm4intro:" + name).getBytes(java.nio.charset.StandardCharsets.UTF_8)), name));
        skin = new PlayerSkin(texture, null, null, null, slim ? PlayerSkin.Model.SLIM : PlayerSkin.Model.WIDE, true);
        setNoGravity(true);
        noPhysics = true;
    }

    @Override public PlayerSkin getSkin() { return skin; }
    @Override public boolean isModelPartShown(PlayerModelPart part) { return part != PlayerModelPart.CAPE; }
    @Override public boolean isSpectator() { return false; }
    @Override public boolean isCreative() { return false; }
    @Override public void tick() { tickCount++; }
    @Override public boolean shouldShowName() { return false; }

    /** yaw turns the whole body. The head looks the same way until look() is called. */
    public Actor put(Vec3 at, float yaw) { return put(at, yaw, 0, 0); }

    public Actor put(Vec3 at, float yaw, float stride, float pace) {
        Cast.put(this, at, yaw, 0, stride, pace);
        gesture = null;
        attackAnim = oAttackAnim = 0;
        return this;
    }

    public Actor look(float yaw, float pitch) {
        yHeadRot = yHeadRotO = yaw;
        setXRot(pitch);
        xRotO = pitch;
        return this;
    }

    public Actor lookAt(Vec3 point) {
        View v = View.at(getEyePosition(), point, 0);
        return look(v.yaw(), v.pitch());
    }

    /** k: 0 to 1 through one swing of the main hand, as when hitting. */
    public Actor swing(float k) { attackAnim = oAttackAnim = k; return this; }

    public Actor gesture(Consumer<PlayerModel<?>> how) { gesture = how; return this; }

    /** Called by the mixin at the end of the model's own posing. */
    public void act(PlayerModel<?> m) {
        if (gesture == null) return;
        gesture.accept(m);
        m.hat.copyFrom(m.head);
        m.jacket.copyFrom(m.body);
        m.leftSleeve.copyFrom(m.leftArm);
        m.rightSleeve.copyFrom(m.rightArm);
        m.leftPants.copyFrom(m.leftLeg);
        m.rightPants.copyFrom(m.rightLeg);
    }
}
