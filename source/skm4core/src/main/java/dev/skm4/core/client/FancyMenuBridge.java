package dev.skm4.core.client;

import de.keksuccino.fancymenu.customization.requirement.Requirement;
import de.keksuccino.fancymenu.customization.requirement.RequirementRegistry;
import de.keksuccino.fancymenu.util.rendering.ui.screen.texteditor.TextEditorFormattingRule;
import de.keksuccino.fancymenu.util.resource.PlayableResource;
import de.keksuccino.fancymenu.util.resource.ResourceHandlers;
import de.keksuccino.fancymenu.util.rendering.ui.widget.UniqueWidget;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/** The only class that touches FancyMenu code. Load it only while FancyMenu is installed. */
final class FancyMenuBridge {
    private FancyMenuBridge() {}

    /** Adds a requirement without a value, usable in layout files as {@code [loading_requirement:<id>]}. */
    static void addRequirement(String id, String description, BooleanSupplier met) {
        addRequirement(id, description, "", value -> met.getAsBoolean());
    }

    /** Adds a requirement whose value is handed to the check. */
    static void addRequirement(String id, String description, String example, Predicate<String> met) {
        RequirementRegistry.register(new Requirement(id) {
            @Override public boolean hasValue() { return !example.isEmpty(); }
            @Override public boolean isRequirementMet(String value) { return met.test(value == null ? "" : value); }
            @Override public Component getDisplayName() { return Component.literal("SKM4: " + id); }
            @Override public Component getDescription() { return Component.literal(description); }
            @Override public String getCategory() { return "SKM4"; }
            @Override public Component getValueDisplayName() { return Component.literal("Value"); }
            @Override public String getValuePreset() { return example; }
            @Override public List<TextEditorFormattingRule> getValueFormattingRules() { return List.of(); }
        });
    }

    /** Gives a widget a fixed name for layout files. Without one FancyMenu only knows it by its screen position. */
    static void name(AbstractWidget widget, String name) {
        ((UniqueWidget) widget).setWidgetIdentifierFancyMenu(name);
    }

    /** The last ping FancyMenu made. It asks about every 30 seconds. */
    static boolean online(String address) {
        Requirement ping = RequirementRegistry.getRequirement("fancymenu_loading_requirement_is_server_online");
        return ping != null && ping.isRequirementMet(address);
    }

    /** Plays an animation of config/fancymenu/assets/skm4 from its first picture. */
    static void restart(String file) {
        if (clip(file) instanceof PlayableResource animation) {
            animation.stop();
            animation.play();
        }
    }

    /** True once an animation of config/fancymenu/assets/skm4 has played to its end since it was last started. */
    static boolean finished(String file) {
        return clip(file) instanceof PlayableResource animation && animation.getCompletedPlayCycles() > 0;
    }

    private static Object clip(String file) {
        return ResourceHandlers.getImageHandler().get("[source:local]/config/fancymenu/assets/skm4/" + file);
    }
}
