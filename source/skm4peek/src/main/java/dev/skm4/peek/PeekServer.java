package dev.skm4.peek;

import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.PlayerEnderChestContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.CommandEvent;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Knows what everybody is doing and who stands close enough to see it. The items come from the server's own copy of the open container, never from
 * the player's game, and only slots that changed are sent, and only to players who are looking.
 */
public final class PeekServer {
    private static final int LOOK_EVERY = 10, ITEMS_EVERY = 3, MAX_MOVES = 6;
    // Somebody with a changed game must not be able to flood the others: so many at once, and one more every so many ticks. What comes too soon waits,
    // and only the newest of it is kept; nothing is thrown away, because the player's game says everything just once.
    private static final int PANELS_SAVED = 8, PANEL_EVERY = 4, STATES_SAVED = 12, STATE_EVERY = 6;
    // Everybody in one hall: whoever has many onlookers is told to them less often. So many onlookers, and then ticks between two hands and between two boards.
    private static final int FEW = 8, SOME = 16;
    private static final Map<UUID, Busy> ALL = new HashMap<>();
    private static final List<Net.State> CHANGED = new ArrayList<>();
    private static int tick;

    private PeekServer() {}

    private static final class Busy {
        final ServerPlayer player;
        byte share = 2;
        boolean panels = true, boxes = true;
        Kind kind = Kind.NONE;
        byte flags;
        boolean stateDirty;
        byte sentKind, sentFlags;
        Item sentIcon = Items.AIR;

        PanelLayout layout, waiting;
        /** A window that is no container; never at the same time as a layout. */
        Board board, waitingBoard;
        byte touchClicks;
        boolean touchDirty;
        int nextBoard;
        /** How many could be looking, as of the last look around. */
        int near;
        /** Those whose games have this player in their world. A panel sent any earlier would find nobody to belong to. */
        final Set<ServerPlayer> seers = new HashSet<>();
        final List<ServerPlayer> watchers = new ArrayList<>();
        boolean watched;
        Net.MyHand hand;
        boolean handDirty;

        // What was open last, and what it was opened from
        int menu;
        Item icon = Items.AIR;
        BlockPos block;
        int entity;
        boolean remote;
        int usedAt = -100, commandAt = -100;
        BlockPos usedBlock;
        Entity usedEntity;
        Item usedItem = Items.AIR;

        // The items as the watchers know them
        AbstractContainerMenu seenMenu;
        ItemStack[] seen = new ItemStack[0];
        ItemStack carried = ItemStack.EMPTY;
        boolean carriedIsMine;
        final List<ItemStack> made = new ArrayList<>();

        int panelsLeft = PANELS_SAVED, statesLeft = STATES_SAVED;

        Busy(ServerPlayer player) {
            this.player = player;
        }
    }

    private static Busy busy(ServerPlayer player) {
        Busy b = ALL.get(player.getUUID());
        if (b == null || b.player != player) {
            Busy fresh = new Busy(player);
            if (b != null) {
                // Died or came back from the End: a new player object, but the same wishes
                fresh.share = b.share;
                fresh.panels = b.panels;
                fresh.boxes = b.boxes;
                fresh.sentKind = b.sentKind;
                fresh.sentFlags = b.sentFlags;
                fresh.sentIcon = b.sentIcon;
                fresh.watched = b.watched;
                fresh.stateDirty = true;
                dropWatchers(b);
            }
            ALL.put(player.getUUID(), fresh);
            b = fresh;
        }
        return b;
    }

    static boolean has(ServerPlayer player, CustomPacketPayload.Type<?> type) {
        return !(player instanceof FakePlayer) && player.connection != null && player.connection.hasChannel(type);
    }

    private static void send(ServerPlayer player, CustomPacketPayload payload) {
        if (has(player, payload.type())) player.connection.send(payload);
    }

    // ---- what the player's game tells us ----

    static void wishes(ServerPlayer player, Net.Wishes p) {
        if (player.hasDisconnected()) return;
        Busy b = busy(player);
        b.share = (byte) Math.clamp(p.share(), 0, 2);
        b.panels = p.panels();
        b.boxes = p.boxes();
        if (b.share < 2) shut(b);
        b.stateDirty = true;
    }

    static void doing(ServerPlayer player, Net.Doing p) {
        if (player.hasDisconnected()) return;
        Busy b = busy(player);
        b.kind = Kind.of(p.kind());
        b.flags = (byte) (p.flags() & (Net.Doing.TYPING | Net.Doing.IDLE));
        b.stateDirty = true;
    }

    static void panel(ServerPlayer player, Net.MyPanel p) {
        if (player.hasDisconnected()) return;
        Busy b = busy(player);
        if (p.layout() == null) panelGone(b);
        else {
            // What is open now is a container, so a board that still waits is an old one
            b.waitingBoard = null;
            if (b.panelsLeft > 0) panel(b, p.layout());
            else b.waiting = p.layout();
        }
    }

    private static void panel(Busy b, PanelLayout layout) {
        b.waiting = null;
        if (b.share < 2) return;
        b.panelsLeft--;
        ServerPlayer player = b.player;
        AbstractContainerMenu menu = player.containerMenu;
        if (layout.own != null) {
            // Only the creative inventory may bring its own items, because the server does not know them.
            if (!player.isCreative() || layout.own.length > 120) return;
            for (int i = 0; i < layout.own.length; i++) layout.own[i] = ShownItem.of(layout.own[i], player.registryAccess());
        } else if (layout.menu != menu.containerId) return;
        if (secret(b, menu) || personal(b, menu)) {
            panelGone(b);
            return;
        }
        if (PeekRules.SHOW_ITEMS.get()) layout.drawn.replaceAll(d -> new PanelLayout.Drawn(ShownItem.of(d.item(), player.registryAccess()), d.x(), d.y()));
        else {
            layout.drawn.clear();
            if (layout.own != null) Arrays.fill(layout.own, ItemStack.EMPTY);
        }
        boardGone(b);
        PanelLayout before = b.layout;
        b.layout = layout;
        if (b.watchers.isEmpty()) {
            look(b);
            return;
        }
        Net.Panel out = new Net.Panel(player.getId(), layout);
        for (ServerPlayer w : b.watchers) send(w, out);
        if (before == null || before.menu != layout.menu || before.slots.length != layout.slots.length) items(b, true);
        else if (before.hides(layout)) {
            // Scrolled, or another page: these slots were not on show until now
            items(b, false);
            Net.Contents more = everything(b, before);
            if (more != null) for (ServerPlayer w : b.watchers) send(w, more);
        }
    }

    static void hand(ServerPlayer player, Net.MyHand p) {
        if (player.hasDisconnected()) return;
        Busy b = busy(player);
        b.hand = p;
        b.handDirty = true;
    }

    static void board(ServerPlayer player, Net.MyBoard p) {
        if (player.hasDisconnected()) return;
        Busy b = busy(player);
        if (p.board() == null) boardGone(b);
        else {
            b.waiting = null;
            b.waitingBoard = p.board();
            if (b.panelsLeft > 0 && tick - b.nextBoard >= 0) board(b);
        }
    }

    private static void board(Busy b) {
        Board board = b.waitingBoard;
        b.waitingBoard = null;
        if (b.share < 2 || !b.player.isAlive() || board.kind() == Kind.NONE || board.kind() == Kind.BLOCKED) return;
        b.panelsLeft--;
        b.nextBoard = tick + 2 * pace(b.watchers.size());
        panelGone(b);
        b.board = checked(b, board);
        if (b.watchers.isEmpty() || secret(b, b.player.containerMenu)) {
            look(b);
            return;
        }
        Net.BoardOf out = new Net.BoardOf(b.player.getId(), b.board);
        for (ServerPlayer w : b.watchers) send(w, out);
    }

    /** Heads only of players who are here, and items only where the server shows items. */
    private static Board checked(Busy b, Board board) {
        List<Board.Tile> tiles = new ArrayList<>(board.tiles());
        tiles.replaceAll(t -> t.type() == Board.Tile.HEAD && b.player.server.getPlayerList().getPlayer(t.who()) == null || t.type() == Board.Tile.ITEM && !PeekRules.SHOW_ITEMS.get() ? Board.Tile.NOTHING : t);
        return new Board(board.kind(), board.title(), board.columns(), tiles, board.at(), board.look());
    }

    static void touch(ServerPlayer player, Net.MyTouch p) {
        if (player.hasDisconnected()) return;
        Busy b = busy(player);
        // Kept in the board itself, so that whoever comes later sees it as it is by then. For a board that is gone it means nothing.
        if (b.waitingBoard != null) b.waitingBoard = b.waitingBoard.touched(p.at(), p.fill() & 255, p.value());
        else if (b.board != null) b.board = b.board.touched(p.at(), p.fill() & 255, p.value());
        else return;
        b.touchClicks = p.clicks();
        b.touchDirty = true;
    }

    /** The newest there is, however many messages came in. */
    private static void touch(Busy b) {
        b.touchDirty = false;
        if (b.board == null || b.watchers.isEmpty()) return;
        Net.Touch out = touched(b);
        for (ServerPlayer w : b.watchers) send(w, out);
    }

    private static Net.Touch touched(Busy b) {
        Board.Tile t = b.board.pointed();
        return new Net.Touch(b.player.getId(), (byte) b.board.at(), (byte) (t == null ? 0 : t.fill()), t == null ? null : t.value(), b.touchClicks);
    }

    /** Ticks between two hands for this many onlookers. */
    static int pace(int onlookers) {
        return onlookers <= FEW ? 2 : onlookers <= SOME ? 4 : 8;
    }

    /** At most every other tick, however many messages came in, and always the newest. */
    private static void hand(Busy b) {
        b.handDirty = false;
        Net.MyHand p = b.hand;
        if (p == null || b.share < 1 || b.board != null) return; // on a board the hand is where the board points
        // Without a panel this is only about typing hands, and never about those at a password
        if (b.layout == null && ((b.flags & Net.Doing.TYPING) == 0 || b.kind == Kind.BLOCKED || secret(b, b.player.containerMenu))) return;
        Net.Hand out = new Net.Hand(b.player.getId(), p.x(), p.y(), p.clicks(), p.keys());
        if (b.layout != null) for (ServerPlayer w : b.watchers) send(w, out);
        else if (b.watched) for (ServerPlayer near : near(b)) send(near, out);
    }

    // ---- what the server sees for itself ----

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void useBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer player && !(player instanceof FakePlayer)) used(player, event.getPos().immutable(), null, Items.AIR);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void useEntity(PlayerInteractEvent.EntityInteract event) {
        if (event.getEntity() instanceof ServerPlayer player && !(player instanceof FakePlayer)) used(player, null, event.getTarget(), Items.AIR);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void useItem(PlayerInteractEvent.RightClickItem event) {
        if (event.getEntity() instanceof ServerPlayer player && !(player instanceof FakePlayer)) used(player, null, null, event.getItemStack().getItem());
    }

    private static void used(ServerPlayer player, BlockPos block, Entity entity, Item item) {
        Busy b = busy(player);
        b.usedAt = tick;
        b.usedBlock = block;
        b.usedEntity = entity;
        b.usedItem = item;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void command(CommandEvent event) {
        if (event.getParseResults().getContext().getSource().getEntity() instanceof ServerPlayer player && !(player instanceof FakePlayer)) busy(player).commandAt = tick;
    }

    @SubscribeEvent
    public static void opened(PlayerContainerEvent.Open event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer) return;
        Busy b = busy(player);
        b.menu = event.getContainer().containerId;
        b.icon = Items.AIR;
        b.block = null;
        b.entity = 0;
        b.remote = tick - b.commandAt < 2;
        if (b.remote || tick - b.usedAt > 2) b.usedAt = -100; // by a command, a key or a button: nothing to point at
        else if (b.usedBlock != null) {
            b.block = b.usedBlock;
            b.icon = player.level().getBlockState(b.usedBlock).getBlock().asItem();
        } else if (b.usedEntity != null) {
            b.entity = b.usedEntity.getId();
            ItemStack pick = b.usedEntity instanceof AbstractVillager ? null : b.usedEntity.getPickResult();
            if (pick != null) b.icon = pick.getItem();
        } else b.icon = b.usedItem;
        b.stateDirty = true;
    }

    @SubscribeEvent
    public static void crafted(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer || event.getCrafting().isEmpty()) return;
        Busy b = ALL.get(player.getUUID());
        if (b == null || b.watchers.isEmpty()) return;
        for (ItemStack made : b.made) {
            if (ItemStack.isSameItem(made, event.getCrafting())) {
                made.grow(event.getCrafting().getCount());
                return;
            }
        }
        if (b.made.size() < MAX_MOVES) b.made.add(event.getCrafting().copy());
    }

    @SubscribeEvent
    public static void joined(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        List<Net.State> states = new ArrayList<>();
        for (Busy b : ALL.values()) if (b.sentKind != 0 || b.sentFlags != 0) states.add(new Net.State(b.player.getUUID(), b.sentKind, b.sentFlags, b.sentIcon));
        if (!states.isEmpty()) send(player, new Net.States(states));
    }

    @SubscribeEvent
    public static void left(PlayerEvent.PlayerLoggedOutEvent event) {
        Busy b = ALL.remove(event.getEntity().getUUID());
        if (b != null) {
            dropWatchers(b);
            // Their games keep the last state until they hear something else
            if (b.sentKind != 0 || b.sentFlags != 0) CHANGED.add(new Net.State(b.player.getUUID(), (byte) 0, (byte) 0, Items.AIR));
        }
        forget(event.getEntity().getUUID(), null);
    }

    /** Whoever changes worlds or gets a new body forgets all panels, and is told again once the others are back in their world. */
    @SubscribeEvent
    public static void travelled(PlayerEvent.PlayerChangedDimensionEvent event) {
        Busy b = ALL.get(event.getEntity().getUUID());
        if (b != null) boardGone(b);
        for (Busy other : ALL.values()) other.watchers.remove(event.getEntity());
    }

    @SubscribeEvent
    public static void respawned(PlayerEvent.PlayerRespawnEvent event) {
        forget(event.getEntity().getUUID(), event.getEntity());
        if (event.getEntity() instanceof ServerPlayer player) busy(player);
    }

    private static void forget(UUID who, Player except) {
        for (Busy other : ALL.values()) {
            other.watchers.removeIf(w -> w != except && w.getUUID().equals(who));
            other.seers.removeIf(w -> w != except && w.getUUID().equals(who));
        }
    }

    /** From here on this player's game has the other one in its world. */
    @SubscribeEvent
    public static void appeared(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer target && !(target instanceof FakePlayer) && event.getEntity() instanceof ServerPlayer seer) busy(target).seers.add(seer);
    }

    @SubscribeEvent
    public static void vanished(PlayerEvent.StopTracking event) {
        if (!(event.getTarget() instanceof ServerPlayer target)) return;
        Busy b = ALL.get(target.getUUID());
        if (b == null || b.player != target) return;
        b.seers.remove(event.getEntity());
        b.watchers.remove(event.getEntity());
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) {
        ALL.clear();
        CHANGED.clear();
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post event) {
        tick++;
        MinecraftServer server = event.getServer();
        for (Busy b : ALL.values()) {
            int turn = tick + b.player.getId();
            if (turn % 20 == 0) b.stateDirty = true; // may have turned invisible or been arrested
            if (turn % PANEL_EVERY == 0 && b.panelsLeft < PANELS_SAVED) b.panelsLeft++;
            if (turn % STATE_EVERY == 0 && b.statesLeft < STATES_SAVED) b.statesLeft++;
            if (b.waiting != null && b.panelsLeft > 0) panel(b, b.waiting);
            if (b.waitingBoard != null && b.panelsLeft > 0 && tick - b.nextBoard >= 0) board(b);
            if (b.handDirty && turn % pace(b.watchers.isEmpty() ? b.near : b.watchers.size()) == 0) hand(b);
            if (b.touchDirty && turn % pace(b.watchers.size()) == 0) touch(b);
            if (turn % LOOK_EVERY == 0) look(b);
            if (!b.watchers.isEmpty() && b.layout != null) {
                if (turn % ITEMS_EVERY == 0) items(b, false);
                if (!b.made.isEmpty()) made(b);
            }
            if (b.stateDirty && b.statesLeft > 0 && turn % 2 == 0) state(b);
        }
        if (!CHANGED.isEmpty()) {
            Net.States out = new Net.States(List.copyOf(CHANGED));
            CHANGED.clear();
            for (ServerPlayer player : server.getPlayerList().getPlayers()) send(player, out);
        }
    }

    // ---- state: one small message to everybody, only when it changes ----

    private static void state(Busy b) {
        b.stateDirty = false;
        ServerPlayer player = b.player;
        Kind kind = b.share == 0 || hiding(player) ? Kind.NONE : b.kind;
        byte flags = b.share == 0 || hiding(player) ? 0 : b.flags;
        Item icon = Items.AIR;
        boolean container = player.containerMenu != player.inventoryMenu && player.containerMenu.containerId == b.menu;
        if (kind != Kind.NONE && kind != Kind.OTHER && kind != Kind.BLOCKED && container && !secret(b, player.containerMenu)) icon = b.icon;
        else if (container && kind != Kind.NONE && secret(b, player.containerMenu)) kind = Kind.BLOCKED;
        if (kind == Kind.BLOCKED) {
            // Not even that a password is being typed
            kind = Kind.OTHER;
            flags &= ~Net.Doing.TYPING;
        }
        byte k = (byte) kind.ordinal();
        if (k == b.sentKind && flags == b.sentFlags && icon == b.sentIcon) return;
        b.statesLeft--;
        b.sentKind = k;
        b.sentFlags = flags;
        b.sentIcon = icon;
        CHANGED.add(new Net.State(player.getUUID(), k, flags, icon));
    }

    // ---- who is looking ----

    private static List<ServerPlayer> near(Busy b) {
        List<ServerPlayer> out = new ArrayList<>();
        ServerPlayer me = b.player;
        if (b.share == 0 || hiding(me)) return out;
        double r = PeekRules.PANEL_RANGE.get();
        for (ServerPlayer p : b.seers) {
            if (p == me || p.level() != me.level()) continue;
            // A little slack for those already watching, so that nobody flickers at the edge
            double reach = b.watchers.contains(p) ? r + 2 : r;
            if (p.distanceToSqr(me) > reach * reach || !has(p, Net.Panel.TYPE)) continue;
            Busy other = ALL.get(p.getUUID());
            if (other == null || other.panels) out.add(p);
        }
        return out;
    }

    private static void look(Busy b) {
        if (b.player.isRemoved()) return;
        List<ServerPlayer> near = near(b);
        b.near = near.size();
        boolean watched = !near.isEmpty() && b.share > 0;
        if (watched != b.watched) {
            b.watched = watched;
            send(b.player, new Net.Watched(watched));
        }
        if (b.layout != null && (b.share < 2 || secret(b, b.player.containerMenu) || personal(b, b.player.containerMenu) || (b.layout.own == null && b.layout.menu != b.player.containerMenu.containerId))) panelGone(b);
        if (b.board != null) {
            if (b.share < 2 || !b.player.isAlive()) boardGone(b);
            else if (secret(b, b.player.containerMenu)) near.clear();
            else near.removeIf(p -> !has(p, Net.BoardOf.TYPE));
        }
        if (b.layout == null && b.board == null) return;
        for (Iterator<ServerPlayer> it = b.watchers.iterator(); it.hasNext(); ) {
            ServerPlayer w = it.next();
            if (near.contains(w)) continue;
            it.remove();
            send(w, gone(b));
        }
        List<ServerPlayer> fresh = new ArrayList<>();
        for (ServerPlayer p : near) if (!b.watchers.contains(p)) fresh.add(p);
        if (fresh.isEmpty()) return;
        if (b.board != null) {
            Net.BoardOf board = new Net.BoardOf(b.player.getId(), b.board);
            Net.Touch touch = touched(b); // for the clicks: the next one is then seen as one
            for (ServerPlayer p : fresh) {
                send(p, board);
                send(p, touch);
            }
            b.watchers.addAll(fresh);
            return;
        }
        boolean first = b.watchers.isEmpty();
        if (!first) items(b, false);
        else remember(b);
        Net.Panel panel = new Net.Panel(b.player.getId(), b.layout);
        Net.Contents all = everything(b, null);
        for (ServerPlayer p : fresh) {
            send(p, panel);
            if (all != null) send(p, all);
            if (b.hand != null) send(p, new Net.Hand(b.player.getId(), b.hand.x(), b.hand.y(), b.hand.clicks(), b.hand.keys()));
        }
        b.watchers.addAll(fresh);
    }

    private static CustomPacketPayload gone(Busy b) {
        return b.board != null ? new Net.BoardOf(b.player.getId(), null) : new Net.Panel(b.player.getId(), null);
    }

    private static void dropWatchers(Busy b) {
        CustomPacketPayload gone = gone(b);
        for (ServerPlayer w : b.watchers) send(w, gone);
        b.watchers.clear();
    }

    private static void shut(Busy b) {
        panelGone(b);
        boardGone(b);
    }

    private static void boardGone(Busy b) {
        b.waitingBoard = null;
        b.touchDirty = false;
        if (b.board == null) return;
        dropWatchers(b);
        b.board = null;
    }

    private static void panelGone(Busy b) {
        if (b.board == null) dropWatchers(b); // else they are the watchers of the board
        b.layout = b.waiting = null;
        b.hand = null;
        b.handDirty = false;
        b.seenMenu = null;
        b.made.clear();
    }

    /** Players nobody should notice. */
    private static boolean hiding(ServerPlayer player) {
        return player.isSpectator() || player.isInvisible() || Arrest.held(player);
    }

    /** Everybody may know that it is open, but not what is in it. */
    private static boolean personal(Busy b, AbstractContainerMenu menu) {
        if (menu == b.player.inventoryMenu || !PeekRules.HIDE_ENDER.get()) return false;
        for (Slot slot : menu.slots) if (slot.container instanceof PlayerEnderChestContainer) return true;
        return false;
    }

    /** Containers of which others only learn that the player is busy. */
    private static boolean secret(Busy b, AbstractContainerMenu menu) {
        if (menu == b.player.inventoryMenu) return false;
        if (b.remote && b.menu == menu.containerId && PeekRules.HIDE_REMOTE.get() && b.player.hasPermissions(2)) return true;
        for (Slot slot : menu.slots) {
            // Somebody else's pockets, as with /invsee
            if (slot.container instanceof Inventory inv ? inv.player != b.player : slot.container.getClass().getSimpleName().equals("OtherPlayerInventory")) return true;
        }
        try {
            var id = BuiltInRegistries.MENU.getKey(menu.getType());
            return id != null && PeekRules.hidden(id.toString());
        } catch (UnsupportedOperationException e) {
            return false; // horses and the like have no menu type
        }
    }

    // ---- for the words over people's heads ----

    /** Those whose games show this player, up to so many blocks away, and who want to see words. The player is one of them, for F5. */
    static List<ServerPlayer> audience(ServerPlayer speaker, double range) {
        List<ServerPlayer> out = new ArrayList<>();
        Busy b = busy(speaker);
        if (b.boxes) out.add(speaker);
        if (hiding(speaker)) return out;
        for (ServerPlayer p : b.seers) if (p.level() == speaker.level() && p.distanceToSqr(speaker) <= range * range && wantsWords(p)) out.add(p);
        return out;
    }

    static boolean wantsWords(ServerPlayer player) {
        Busy b = ALL.get(player.getUUID());
        return b == null || b.boxes;
    }

    // ---- items ----

    private static boolean known(Busy b) {
        return b.layout != null && b.layout.own == null && PeekRules.SHOW_ITEMS.get() && b.layout.menu == b.player.containerMenu.containerId;
    }

    private static void remember(Busy b) {
        AbstractContainerMenu menu = b.player.containerMenu;
        b.seenMenu = menu;
        b.seen = new ItemStack[Math.min(menu.slots.size(), PanelLayout.MAX_SLOTS)];
        for (int i = 0; i < b.seen.length; i++) b.seen[i] = menu.slots.get(i).getItem().copy();
        b.carried = menu.getCarried().copy();
        b.carriedIsMine = true;
    }

    /** All items on show, or only those in slots that an earlier layout did not show. */
    private static Net.Contents everything(Busy b, PanelLayout before) {
        if (!known(b)) return null;
        List<Integer> slots = new ArrayList<>();
        List<ItemStack> items = new ArrayList<>();
        for (int i = 0; i < b.seen.length; i++) {
            if (!b.layout.shown(i) || (before == null ? b.seen[i].isEmpty() : before.shown(i))) continue;
            slots.add(i + 1);
            items.add(ShownItem.of(b.seen[i], b.player.registryAccess()));
        }
        if (before == null && !b.carried.isEmpty()) {
            slots.add(0);
            items.add(ShownItem.of(b.carried, b.player.registryAccess()));
        }
        return new Net.Contents(b.player.getId(), before == null, slots.stream().mapToInt(Integer::intValue).toArray(), items.toArray(ItemStack[]::new));
    }

    private static void items(Busy b, boolean all) {
        if (!known(b)) return;
        AbstractContainerMenu menu = b.player.containerMenu;
        if (all || b.seenMenu != menu || b.seen.length != Math.min(menu.slots.size(), PanelLayout.MAX_SLOTS)) {
            remember(b);
            Net.Contents out = everything(b, null);
            for (ServerPlayer w : b.watchers) send(w, out);
            return;
        }
        List<Integer> slots = null;
        List<ItemStack> items = null;
        Reference2IntOpenHashMap<Item> mine = null, theirs = null;
        for (int i = 0; i < b.seen.length; i++) {
            Slot slot = menu.slots.get(i);
            ItemStack now = slot.getItem(), was = b.seen[i];
            if (now == was || (now.isEmpty() && was.isEmpty()) || ItemStack.matches(now, was)) continue;
            if (slots == null) {
                slots = new ArrayList<>();
                items = new ArrayList<>();
                mine = new Reference2IntOpenHashMap<>();
                theirs = new Reference2IntOpenHashMap<>();
            }
            var side = slot.container instanceof Inventory ? mine : slot instanceof ResultSlot ? null : theirs;
            if (side != null) {
                if (!was.isEmpty()) side.addTo(was.getItem(), -was.getCount());
                if (!now.isEmpty()) side.addTo(now.getItem(), now.getCount());
            }
            b.seen[i] = now.copy();
            if (b.layout.shown(i)) {
                slots.add(i + 1);
                items.add(ShownItem.of(now, b.player.registryAccess()));
            }
        }
        ItemStack held = menu.getCarried();
        if (!ItemStack.matches(held, b.carried)) {
            if (slots == null) {
                slots = new ArrayList<>();
                items = new ArrayList<>();
                mine = new Reference2IntOpenHashMap<>();
                theirs = new Reference2IntOpenHashMap<>();
            }
            // An item on the mouse still belongs to the side it was taken from; it has moved once it is put down on the other side.
            if (!b.carried.isEmpty()) (b.carriedIsMine ? mine : theirs).addTo(b.carried.getItem(), -b.carried.getCount());
            if (!held.isEmpty()) {
                if (theirs.getInt(held.getItem()) < 0) b.carriedIsMine = false;
                else if (mine.getInt(held.getItem()) < 0) b.carriedIsMine = true;
                (b.carriedIsMine ? mine : theirs).addTo(held.getItem(), held.getCount());
            }
            b.carried = held.copy();
            slots.add(0);
            items.add(ShownItem.of(held, b.player.registryAccess()));
        }
        if (slots == null) return;
        if (!slots.isEmpty()) {
            Net.Contents out = new Net.Contents(b.player.getId(), false, slots.stream().mapToInt(Integer::intValue).toArray(), items.toArray(ItemStack[]::new));
            for (ServerPlayer w : b.watchers) send(w, out);
        }
        moves(b, mine, theirs);
    }

    /** What one side lost and the other gained has moved between them. */
    private static void moves(Busy b, Reference2IntOpenHashMap<Item> mine, Reference2IntOpenHashMap<Item> theirs) {
        if (!PeekRules.SHOW_MOVES.get() || (b.block == null && b.entity == 0) || b.menu != b.player.containerMenu.containerId) return;
        int sent = 0;
        for (var entry : mine.reference2IntEntrySet()) {
            int a = entry.getIntValue(), c = theirs.getInt(entry.getKey());
            if (a == 0 || c == 0 || (a > 0) == (c > 0) || sent++ >= MAX_MOVES) continue;
            ItemStack stack = new ItemStack(entry.getKey(), Math.min(Math.abs(a), Math.abs(c)));
            Net.Moved out = new Net.Moved(b.player.getId(), a > 0 ? Net.Moved.TO_PLAYER : Net.Moved.FROM_PLAYER, stack, b.block, b.entity);
            for (ServerPlayer w : b.watchers) send(w, out);
        }
    }

    private static void made(Busy b) {
        if (PeekRules.SHOW_ITEMS.get()) {
            for (ItemStack stack : b.made) {
                Net.Moved out = new Net.Moved(b.player.getId(), Net.Moved.MADE, ShownItem.of(stack, b.player.registryAccess()), null, 0);
                for (ServerPlayer w : b.watchers) send(w, out);
            }
        }
        b.made.clear();
    }

    /** SKM4 Core's arrests: somebody in handcuffs shows nothing. */
    private static final class Arrest {
        private static final boolean THERE = ModList.get().isLoaded("skm4core");
        private static java.lang.reflect.Method isHeld;
        private static boolean failed;

        static boolean held(Player player) {
            if (!THERE || failed) return false;
            try {
                if (isHeld == null) isHeld = Class.forName("dev.skm4.core.jail.JailManager").getMethod("phase", UUID.class);
                return isHeld.invoke(null, player.getUUID()) != null;
            } catch (ReflectiveOperationException e) {
                failed = true;
                return false;
            }
        }
    }
}
