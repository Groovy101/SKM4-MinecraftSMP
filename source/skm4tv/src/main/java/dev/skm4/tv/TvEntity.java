package dev.skm4.tv;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.UUID;

/** The settings of one TV. It never ticks: the pictures are worked out from the time at which the film began. */
public final class TvEntity extends BlockEntity {
    private boolean on, locked, wired;
    private int channel = 1, volume = 60;
    private String video = "", twitch = "", ownerName = "";
    private UUID owner;
    /** When the film began, by the clock of the server's computer; {@link Clock#server} is the same clock in the game of a player. */
    private long start;
    /** The start was set by this version, which gives TVs with one video nearby one start. 1.0 did that for the film only. */
    private boolean tuned;

    // Only used in the game of a player.
    /** When something else came onto the screen, by {@link Clock#now}: it flickers for a moment. */
    public long changed = Long.MIN_VALUE / 2;
    /** What the renderer keeps for this TV. */
    public Object view;
    private boolean known;

    public TvEntity(BlockPos at, BlockState s) { super(SKM4Tv.TV_ENTITY.get(), at, s); }

    public boolean on() { return on; }
    public boolean locked() { return locked; }
    public Channel channel() { return Channel.of(channel); }
    public int volume() { return volume; }
    /** The id of the video or the name of the channel, or nothing. */
    public String link(Channel c) { return switch (c) { case YOUTUBE -> video; case TWITCH -> twitch; case TRAILER, CCTV -> ""; }; }
    /** What the browser would open for the channel that is on, or null. */
    public String address() { return Links.address(channel(), link(channel())); }
    public UUID owner() { return owner; }
    public String ownerName() { return ownerName; }
    public long start() { return start; }
    /** Something with a beginning, which everybody shall see at the same place: the film or a video. Twitch is live anyway. */
    boolean plays() { return on && (channel() == Channel.TRAILER || channel() == Channel.YOUTUBE && !video.isEmpty()); }

    // ---- changes, only on the server ----

    void owner(Player p) { owner = p.getUUID(); ownerName = p.getGameProfile().getName(); setChanged(); }
    void power(boolean b) {
        if (on == b) return;
        on = b;
        tune();
        tell();
        BlockState s = getBlockState();
        if (s.getValue(TvBlock.ON) != b) level.setBlock(worldPosition, s.setValue(TvBlock.ON, b), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }
    void channel(Channel c) { if (channel == c.number()) return; channel = c.number(); tune(); tell(); }
    void volume(int v) { v = Math.clamp(v, 0, 100); if (volume == v) return; volume = v; tell(); }
    void lock(boolean b) { if (locked == b) return; locked = b; tell(); }
    void link(Links.Found f) {
        switch (f.channel()) { case YOUTUBE -> video = Links.video(f.id()); case TWITCH -> twitch = Links.twitch(f.id()); case TRAILER, CCTV -> { return; } }
        channel = f.channel().number();
        // Another video starts for everybody, also on a TV that is on already.
        tune();
        tell();
        power(true);
    }
    /** Redstone switches it on when it comes and off when it goes. In between everybody may still use the remote. */
    void wire(boolean b) { if (wired == b) return; wired = b; setChanged(); power(b); }

    /** The film starts from the beginning, or where the TVs nearby already are. */
    private void tune() { if (plays()) { start = Shows.start(this); tuned = true; } }
    private void tell() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    // ---- saving and sending ----

    private void look(CompoundTag t) {
        t.putBoolean("On", on);
        t.putBoolean("Locked", locked);
        t.putInt("Channel", channel);
        t.putInt("Volume", volume);
        t.putString("YouTube", video);
        t.putString("Twitch", twitch);
        t.putLong("Start", start);
    }
    @Override protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.saveAdditional(t, r);
        look(t);
        t.putBoolean("Wired", wired);
        t.putBoolean("Tuned", tuned);
        t.putString("OwnerName", ownerName);
        if (owner != null) t.putUUID("Owner", owner);
    }
    @Override protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.loadAdditional(t, r);
        on = t.getBoolean("On");
        locked = t.getBoolean("Locked");
        channel = Channel.of(t.contains("Channel") ? t.getInt("Channel") : 1).number();
        volume = t.contains("Volume") ? Math.clamp(t.getInt("Volume"), 0, 100) : 60;
        video = Links.video(t.getString("YouTube"));
        twitch = Links.twitch(t.getString("Twitch"));
        start = t.getLong("Start");
        wired = t.getBoolean("Wired");
        tuned = t.getBoolean("Tuned");
        ownerName = t.getString("OwnerName");
        owner = t.hasUUID("Owner") ? t.getUUID("Owner") : null;
    }
    /** Nobody but operators may give themselves a TV with settings of their choice. */
    @Override public boolean onlyOpCanSetNbt() { return true; }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider r) {
        CompoundTag t = new CompoundTag();
        look(t);
        // The clocks of two computers are never the same.
        t.putLong("Now", Clock.wall());
        return t;
    }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
    @Override public void handleUpdateTag(CompoundTag t, HolderLookup.Provider r) { sync(t, r); }
    @Override public void onDataPacket(Connection net, ClientboundBlockEntityDataPacket p, HolderLookup.Provider r) { if (p.getTag() != null) sync(p.getTag(), r); }

    private void sync(CompoundTag t, HolderLookup.Provider r) {
        boolean wasOn = on;
        int wasChannel = channel;
        String was = link(channel());
        loadWithComponents(t, r);
        if (t.contains("Now")) Clock.told(t.getLong("Now"));
        if (known && (wasOn != on || wasChannel != channel || !was.equals(link(channel())))) changed = Clock.now();
        known = true;
    }

    // ---- who is there ----

    @Override public void onLoad() {
        super.onLoad();
        if (level == null) return;
        if (level.isClientSide) { Watch.Hook.now.added(this); return; }
        Shows.add(this);
        // A video TV stored by 1.0: without this two of them would share a browser but not a start, and the picture would jump.
        if (!tuned && plays() && channel() == Channel.YOUTUBE) { tune(); tell(); }
    }
    @Override public void setRemoved() { super.setRemoved(); if (level != null && !level.isClientSide) Shows.remove(this); }
}
