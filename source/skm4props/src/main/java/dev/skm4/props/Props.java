package dev.skm4.props;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityEvent;

/** Who is disguised. In single player both sides live in one process, so each side has its own map. */
@EventBusSubscriber(modid = SKM4Props.MODID)
public final class Props {
    static final Map<UUID, PropKind> SERVER = new ConcurrentHashMap<>();
    public static final Map<UUID, PropKind> CLIENT = new ConcurrentHashMap<>();

    private Props() {
    }

    public static PropKind of(Player player) {
        return (player.level().isClientSide ? CLIENT : SERVER).get(player.getUUID());
    }

    /** Fully inside the prop: crouching, or squeezed into a gap where the game makes you crawl. */
    public static boolean hidden(Player player) {
        return of(player) != null && !player.isPassenger() && hidingPose(player, player.getPose());
    }

    private static boolean hidingPose(Player player, Pose pose) {
        return pose == Pose.CROUCHING || pose == Pose.SLEEPING || pose == Pose.SWIMMING && !player.isInWater();
    }

    /** While hiding you are one block tall and look out just under the lid. */
    @SubscribeEvent
    public static void size(EntityEvent.Size event) {
        // The event also fires inside the Entity constructor, before the player has a profile.
        if (event.getEntity() instanceof Player p && event.getPose() == Pose.CROUCHING && p.getGameProfile() != null && of(p) != null) {
            event.setNewSize(event.getNewSize().scale(1F, 1F / 1.5F));
        }
    }
}
