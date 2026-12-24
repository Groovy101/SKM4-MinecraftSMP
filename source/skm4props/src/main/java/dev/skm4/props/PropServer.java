package dev.skm4.props;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.skm4.core.jail.JailManager;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = SKM4Props.MODID)
public final class PropServer {
    /** Same operator level as the core's /admin. */
    private static final int LEVEL = 2;
    /** Disguised players in creative flight. The game only tells the player themself, and others would see them flail. */
    private static final Set<UUID> FLYING = new HashSet<>();
    private static final boolean CORE = ModList.get().isLoaded("skm4core");

    private PropServer() {
    }

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent event) {
        var root = Commands.literal("prop").requires(s -> s.hasPermission(LEVEL)).executes(c -> {
            ServerPlayer p = c.getSource().getPlayerOrException();
            return choose(p, Props.of(p) == null ? PropKind.BARREL : null);
        });
        for (PropKind kind : PropKind.values()) {
            root.then(Commands.literal(kind.key).executes(c -> choose(c, kind)));
        }
        event.getDispatcher().register(root.then(Commands.literal("off").executes(c -> choose(c, null))));
    }

    private static int choose(com.mojang.brigadier.context.CommandContext<CommandSourceStack> c, PropKind kind) throws CommandSyntaxException {
        return choose(c.getSource().getPlayerOrException(), kind);
    }

    private static int choose(ServerPlayer p, PropKind kind) {
        if (kind != null && held(p)) {
            p.displayClientMessage(Component.translatable("msg.skm4props.held").withStyle(ChatFormatting.RED), true);
            return 0;
        }
        set(p, kind);
        p.displayClientMessage(Component.translatable("msg.skm4props." + (kind == null ? "off" : kind.key)).withStyle(ChatFormatting.GOLD), true);
        return 1;
    }

    private static void set(ServerPlayer p, PropKind kind) {
        PropKind old = kind == null ? Props.SERVER.remove(p.getUUID()) : Props.SERVER.put(p.getUUID(), kind);
        if (old != kind) {
            p.refreshDimensions();
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, state(p, true));
            SKM4Props.LOG.info("[SKM4 props] {} is now {}", p.getGameProfile().getName(), kind == null ? "undisguised" : "a " + kind.key);
        }
    }

    private static PropNet.State state(ServerPlayer p, boolean fresh) {
        return new PropNet.State(p.getUUID(), PropKind.id(Props.of(p)), FLYING.contains(p.getUUID()), fresh);
    }

    /** Arrested or jailed by the core's guard: his arrest scene needs the real player. */
    private static boolean held(ServerPlayer p) {
        return CORE && Core.held(p);
    }

    /** Its own class, so the core's classes are only loaded when the core is there. */
    private static final class Core {
        static boolean held(ServerPlayer p) {
            return JailManager.isHeld(p);
        }
    }

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || Props.of(p) == null) {
            return;
        }
        if (p.tickCount % 10 == 0 && (held(p) || !p.hasPermissions(LEVEL))) {
            set(p, null);
        } else if (p.getAbilities().flying ? FLYING.add(p.getUUID()) : FLYING.remove(p.getUUID())) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, state(p, false));
        }
    }

    /** Sent for undisguised players too: the viewer may remember a disguise that ended while out of sight. */
    @SubscribeEvent
    public static void seen(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer target && event.getEntity() instanceof ServerPlayer viewer) {
            PacketDistributor.sendToPlayer(viewer, state(target, false));
        }
    }

    @SubscribeEvent
    public static void left(PlayerEvent.PlayerLoggedOutEvent event) {
        Props.SERVER.remove(event.getEntity().getUUID());
        FLYING.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) {
        Props.SERVER.clear();
        FLYING.clear();
    }

    /** Right-clicking a hidden prop, like trying to open it, rattles the lid. First in line, or Carry On picks the player up. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void knock(PlayerInteractEvent.EntityInteract event) {
        if (event.getTarget() instanceof net.minecraft.world.entity.player.Player t && Props.hidden(t)) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            if (event.getHand() == InteractionHand.MAIN_HAND) {
                poke(t);
            }
        }
    }

    @SubscribeEvent
    public static void hit(AttackEntityEvent event) {
        poke(event.getTarget());
    }

    private static void poke(Entity target) {
        if (target instanceof ServerPlayer p && Props.of(p) != null) {
            UUID id = p.getUUID();
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new PropNet.Poke(id));
        }
    }
}
