package dev.skm4.peek;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** What a player is busy with. Sent as its index, so only ever add at the end. */
public enum Kind {
    NONE(0, "minecraft:air"),
    OTHER(0x9AA7B5, "minecraft:paper"),
    INVENTORY(0xE0A15B, "minecraft:bundle"),
    CREATIVE(0x7FD8A0, "minecraft:grass_block"),
    CRAFTING(0xE8B35A, "minecraft:crafting_table"),
    STORAGE(0xE8B35A, "minecraft:chest"),
    COOKING(0xFF8A4C, "minecraft:furnace"),
    BREWING(0xC98BFF, "minecraft:brewing_stand"),
    ENCHANTING(0xB78CFF, "minecraft:enchanting_table"),
    FORGING(0xB9C2CC, "minecraft:anvil"),
    MACHINE(0xF0C050, "minecraft:piston"),
    TRADING(0x5FE08A, "minecraft:emerald"),
    MONEY(0xFFD75E, "minecraft:gold_ingot"),
    MAP(0x8CC8FF, "minecraft:filled_map"),
    QUESTS(0x8CC8FF, "ftbquests:book", "minecraft:writable_book"),
    RECIPES(0x9BE08A, "minecraft:knowledge_book"),
    READING(0xD9B98A, "minecraft:written_book"),
    WRITING(0xD9B98A, "minecraft:writable_book"),
    CHAT(0xFFFFFF, "minecraft:oak_hanging_sign"),
    MENU(0x9AA7B5, "minecraft:comparator"),
    PHONE(0x8CC8FF, "handyphone:phone", "minecraft:recovery_compass"),
    BUILDING(0xF0C050, "minecraft:bricks"),
    LOOKS(0xFF9BC8, "minecraft:armor_stand"),
    BLOCKED(0x9AA7B5, "minecraft:paper"),
    SETTINGS(0xFF9D5C, "minecraft:comparator"),
    PAUSE(0xC9D3DE, "minecraft:clock"),
    WARDROBE(0xFF9BC8, "minecraft:armor_stand"),
    CANTEEN(0xF2B01E, "minecraft:bread"),
    NURSE(0x5FD0B8, "skm4core:plaster", "minecraft:apple"),
    TRADER(0x5FE08A, "minecraft:emerald"),
    RIDE(0x3FCF7A, "minecraft:minecart"),
    PLAYERS(0xFFD568, "minecraft:player_head");

    private static final Kind[] ALL = values();

    /** Colour of the rim around the hologram. */
    public final int colour;
    private final String[] icons;
    private ItemStack icon;

    Kind(int colour, String... icons) {
        this.colour = colour;
        this.icons = icons;
    }

    public static Kind of(int index) {
        return index >= 0 && index < ALL.length ? ALL[index] : OTHER;
    }

    public ItemStack icon() {
        if (icon == null) {
            icon = ItemStack.EMPTY;
            for (String id : icons) {
                var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
                if (item != Items.AIR) {
                    icon = new ItemStack(item);
                    break;
                }
            }
        }
        return icon;
    }

    public Component label() {
        return Component.translatable("skm4peek.kind." + name().toLowerCase(java.util.Locale.ROOT));
    }
}
