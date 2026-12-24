package dev.skm4.props.compat;

import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import net.neoforged.fml.ModList;

/** playerAnimator (Better Combat swings) draws your own body in first person, with only the arms left on. */
public final class FirstPersonPass {
    private static final boolean LOADED = ModList.get().isLoaded("playeranimator");

    private FirstPersonPass() {
    }

    public static boolean active() {
        return LOADED && Check.active();
    }

    private static final class Check {
        static boolean active() {
            return FirstPersonMode.isFirstPersonPass();
        }
    }
}
