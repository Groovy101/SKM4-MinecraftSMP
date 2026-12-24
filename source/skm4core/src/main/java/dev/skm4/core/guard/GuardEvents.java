package dev.skm4.core.guard;

import dev.skm4.core.SKM4Core;
import dev.skm4.core.SkmRegistry;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.Comparator;

/** /guard place | remove | reload (operators only), and how mobs and items treat him. */
@EventBusSubscriber(modid = SKM4Core.MODID)
public final class GuardEvents {
    private GuardEvents() {}

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("guard").requires(s -> s.hasPermission(2))
                .then(Commands.literal("place").executes(c -> place(c.getSource())))
                .then(Commands.literal("remove").executes(c -> remove(c.getSource())))
                .then(Commands.literal("reload").executes(c -> {
                    if (GuardConfig.reload()) {
                        c.getSource().sendSuccess(() -> Component.literal("Guard settings loaded."), true);
                        return 1;
                    }
                    c.getSource().sendFailure(Component.literal("guard.json could not be read, see the server log. Using the built-in settings."));
                    return 0;
                })));
    }

    private static int place(CommandSourceStack source) {
        GuardEntity guard = SkmRegistry.GUARD.get().create(source.getLevel());
        if (guard == null) return 0;
        guard.standAt(source.getPosition(), source.getRotation().y);
        source.getLevel().addFreshEntity(guard);
        source.sendSuccess(() -> Component.literal("Pak Suharto guards this spot now, facing the way you look. To move him: /guard remove, then /guard place."), true);
        return 1;
    }

    private static int remove(CommandSourceStack source) {
        GuardEntity guard = source.getLevel().getEntitiesOfClass(GuardEntity.class, AABB.ofSize(source.getPosition(), 128, 128, 128)).stream()
                .min(Comparator.comparingDouble(g -> g.distanceToSqr(source.getPosition()))).orElse(null);
        if (guard == null) {
            source.sendFailure(Component.literal("No guard within 64 blocks."));
            return 0;
        }
        BlockPos at = guard.blockPosition();
        guard.discard();
        source.sendSuccess(() -> Component.literal("Removed the guard at " + at.toShortString() + "."), true);
        return 1;
    }

    /** Hostile mobs leave him alone, even after he shot them. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void target(LivingChangeTargetEvent event) {
        if (event.getNewAboutToBeSetTarget() instanceof GuardEntity) event.setCanceled(true);
    }

    /** Fishing rods would drag him away from the gate. */
    @SubscribeEvent
    public static void hook(ProjectileImpactEvent event) {
        if (event.getProjectile() instanceof FishingHook && event.getRayTraceResult() instanceof EntityHitResult hit
                && hit.getEntity() instanceof GuardEntity) event.setCanceled(true);
    }

    /** No name tags, leads or lassos. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void interact(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof GuardEntity guard)) return;
        event.setCanceled(true);
        // Whatever is in the hand, a right-click is only ever a chat with him.
        if (!event.getLevel().isClientSide && !dev.skm4.core.jail.JailManager.isHeld(event.getEntity())) guard.clicked(event.getEntity(), event.getHand());
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
    }
}
