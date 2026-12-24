package dev.skm4.core.admin;

import com.daqem.grieflogger.command.filter.ActionFilter;
import com.daqem.grieflogger.command.filter.FilterList;
import com.daqem.grieflogger.command.filter.IFilter;
import com.daqem.grieflogger.command.filter.RadiusFilter;
import com.daqem.grieflogger.command.filter.TimeFilter;
import com.daqem.grieflogger.command.filter.UserFilter;
import com.daqem.grieflogger.database.cache.Caches;
import com.daqem.grieflogger.database.service.Services;
import com.daqem.grieflogger.model.TimeUnit;
import com.daqem.grieflogger.model.action.BlockAction;
import com.daqem.grieflogger.model.action.IAction;
import com.daqem.grieflogger.model.action.ItemAction;
import com.daqem.grieflogger.model.history.IHistory;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Block, chest and item history from GriefLogger's own database, through its own services (the same calls as /gl lookup).
 * Only touch this class when {@link #present()} says the mod is there.
 */
public final class BlockHistory {
    private BlockHistory() {}

    public static final int MAX_ROWS = 200;

    public static boolean present() {
        return ModList.get().isLoaded("grieflogger");
    }

    /** Runs off the server thread: GriefLogger's database calls can take a moment. */
    /** GriefLogger's user ids for a name. Call on the server thread: GriefLogger's cache is not thread-safe. */
    public static Map<Integer, String> userIds(String player) {
        return Caches.USER.getAllUsernames().entrySet().stream().filter(e -> e.getValue().equalsIgnoreCase(player))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    /** ids: null for anyone, else from {@link #userIds} (on the server thread). */
    public static JsonObject lookup(CommandSourceStack at, Level level, BlockPos center, int radius, int hours, String what, String player, Map<Integer, String> ids) {
        JsonObject out = new JsonObject();
        out.addProperty("radius", String.valueOf(radius));
        out.addProperty("hours", String.valueOf(hours));
        out.addProperty("what", what);
        out.addProperty("player", player);
        List<IFilter> base = new ArrayList<>();
        base.add(new RadiusFilter(radius));
        base.add(new TimeFilter(hours, TimeUnit.HOUR));
        if (ids != null) {
            if (ids.isEmpty()) {
                out.addProperty("error", player + " has no history at all.");
                return out;
            }
            base.add(new UserFilter(ids));
        }
        // GriefLogger turns the position into whole numbers with (int), which rounds toward zero: give it the block corner
        CommandSourceStack src = at.withPosition(Vec3.atLowerCornerOf(center));
        List<IHistory> rows = new ArrayList<>();
        boolean blocks = what.equals("all") || what.equals("broke") || what.equals("placed");
        if (blocks) {
            List<IFilter> f = new ArrayList<>(base);
            if (what.equals("broke")) f.add(new ActionFilter(List.of(BlockAction.BREAK_BLOCK)));
            if (what.equals("placed")) f.add(new ActionFilter(List.of(BlockAction.PLACE_BLOCK)));
            rows.addAll(Services.BLOCK.getFilteredBlockHistory(level, new FilterList(f, src)));
        }
        if (what.equals("all") || what.equals("chests")) {
            rows.addAll(Services.CONTAINER.getFilteredContainerHistory(level, new FilterList(new ArrayList<>(base), src)));
        }
        if (what.equals("all") || what.equals("items")) {
            List<IFilter> f = new ArrayList<>(base);
            f.add(new ActionFilter(List.of(ItemAction.DROP_ITEM, ItemAction.PICKUP_ITEM, ItemAction.THROW_ITEM)));
            rows.addAll(Services.ITEM.getFilteredItemHistory(level, new FilterList(f, src)));
        }
        rows.sort(Comparator.comparingLong((IHistory h) -> h.getTime().time()).reversed());
        out.addProperty("count", rows.size());
        JsonArray arr = new JsonArray();
        for (IHistory h : rows.subList(0, Math.min(MAX_ROWS, rows.size()))) {
            JsonObject r = new JsonObject();
            r.addProperty("time", h.getTime().time());
            r.addProperty("text", h.getComponent().getString());
            r.addProperty("pos", h.getPosition().x() + " " + h.getPosition().y() + " " + h.getPosition().z());
            r.addProperty("kind", kind(h.getAction()));
            arr.add(r);
        }
        out.add("rows", arr);
        return out;
    }

    private static String kind(IAction a) {
        return switch (a.getOperation()) {
            case ADD -> "add";
            case REMOVE -> "remove";
            default -> "other";
        };
    }
}
