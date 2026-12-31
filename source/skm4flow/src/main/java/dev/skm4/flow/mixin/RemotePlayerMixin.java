package dev.skm4.flow.mixin;

import com.mojang.authlib.GameProfile;
import dev.skm4.flow.Arrival;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;

/** Whoever is not to be seen yet can't be aimed at or bumped into either, and is not on the minimap. Only in the games of the others. */
@Mixin(RemotePlayer.class)
public abstract class RemotePlayerMixin extends AbstractClientPlayer {
    private RemotePlayerMixin(ClientLevel level, GameProfile profile) { super(level, profile); }

    @Override public boolean isPickable() { return !Arrival.held(this) && super.isPickable(); }

    @Override public boolean isPushable() { return !Arrival.held(this) && super.isPushable(); }

    @Override public boolean isInvisibleTo(Player player) { return Arrival.held(this) || super.isInvisibleTo(player); }
}
