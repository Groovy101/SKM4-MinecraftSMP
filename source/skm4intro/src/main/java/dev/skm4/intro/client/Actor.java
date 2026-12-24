package dev.skm4.intro.client;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** A person in the film. Never ticks: every picture says anew where it stands and what it does. */
public final class Actor extends RemotePlayer {
    private final PlayerSkin skin;
    /** Moves arms, legs and head after the game's own walking. Angles in radians, like the game's models. */
    private Consumer<PlayerModel<?>> gesture;
    final Warp warp = new Warp();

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
    /** Breathing and everything else comes from the film's clock. */
    @Override public void tick() {}
    @Override public Vec3 getDeltaMovementLerped(float partial) { return getDeltaMovement(); }
    @Override public boolean shouldShowName() { return false; }

    /** yaw turns the whole body. The head looks the same way until look() is called. */
    public Actor put(Vec3 at, float yaw) { return put(at, yaw, 0, 0); }

    public Actor put(Vec3 at, float yaw, float stride, float pace) {
        Cast.put(this, at, yaw, 0, stride, pace);
        gesture = null;
        attackAnim = oAttackAnim = 0;
        warp.reset();
        return this;
    }

    /** Not in this picture. put() brings it back. */
    public Actor away() { Warp.away(this); return this; }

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

    /** Stretched or squashed, from the feet up. 1, 1 is normal. Like everything else it holds until the next put(). */
    public Actor scale(float wide, float tall) { warp.scale(wide, tall); return this; }

    /** Taller (above 1) or flatter, and as much thinner or wider that the body keeps its volume. */
    public Actor squash(float tall) { warp.squash(tall); return this; }

    /** Tips the whole body over its feet. Degrees: forward, and to its own right. */
    public Actor tilt(float forward, float right) { return turn(forward, right, 0, 0); }

    /** Turns the whole body around a point this high above the feet (0.9 is the middle). Degrees: forward like a somersault, to its own right like a cartwheel, around itself. */
    public Actor turn(float forward, float right, float around, float middle) { warp.turn(forward, right, around, middle); return this; }

    /** What the hands hold, null for nothing. Stays until it is changed. */
    public Actor hold(ItemStack main, ItemStack other) {
        if (main == null) main = ItemStack.EMPTY;
        if (other == null) other = ItemStack.EMPTY;
        if (getMainHandItem() != main) setItemSlot(EquipmentSlot.MAINHAND, main);
        if (getOffhandItem() != other) setItemSlot(EquipmentSlot.OFFHAND, other);
        return this;
    }

    /** Things that are no items, in the right and left hand. Until the next put(). */
    public Actor carry(Warp.Prop right, Warp.Prop left) { warp.right = right; warp.left = left; return this; }

    /** On the back: a pack or a cape. Until the next put(). */
    public Actor back(Warp.Prop p) { warp.back = p; return this; }

    /** Where this hand is in the world, for things that the scene draws itself. Known once the actor has been drawn in this picture. */
    public Vec3 hand(boolean right) { return warp.hand(right); }

    /** Uses what is in the other hand, so that a shield is held the way it is when it guards. */
    public Actor guard(boolean on) {
        if (isUsingItem() != on) {
            useItem = ItemStack.EMPTY;
            setLivingEntityFlag(LIVING_ENTITY_FLAG_OFF_HAND, on);
            setLivingEntityFlag(LIVING_ENTITY_FLAG_IS_USING, on);
        }
        return this;
    }

    /** Called by the mixin at the end of the model's own posing. */
    public boolean act(PlayerModel<?> m) {
        if (gesture == null) return false;
        try {
            gesture.accept(m);
        } catch (RuntimeException | LinkageError e) {
            Intro.broken("A gesture", e);
        }
        m.hat.copyFrom(m.head);
        m.jacket.copyFrom(m.body);
        m.leftSleeve.copyFrom(m.leftArm);
        m.rightSleeve.copyFrom(m.rightArm);
        m.leftPants.copyFrom(m.leftLeg);
        m.rightPants.copyFrom(m.rightLeg);
        return true;
    }

    public static void straighten(PlayerModel<?> m) {
        for (var p : java.util.List.of(m.head, m.hat, m.body, m.jacket, m.leftArm, m.leftSleeve, m.rightArm, m.rightSleeve, m.leftLeg, m.leftPants, m.rightLeg, m.rightPants)) p.resetPose();
    }
}
