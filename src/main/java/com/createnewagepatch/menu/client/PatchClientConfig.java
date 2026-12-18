package com.createnewagepatch.menu.client;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Client-side options for the custom All of Create main menu background and logo. */
public final class PatchClientConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue MAIN_MENU_CUSTOM_BACKGROUND_ENABLED;
    public static final ModConfigSpec.IntValue MAIN_MENU_BACKGROUND_VARIANT;
    public static final ModConfigSpec.BooleanValue MOVE_DEEP_CREATE_CONFIG_BUTTON;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.push("mainMenu");
        MAIN_MENU_CUSTOM_BACKGROUND_ENABLED = b
                .comment("Replace the rotating panorama on the main menu (TitleScreen) with a flat custom All of Create background and draw the golden ALL OF CREATE / CUSTOM EDITION logo at the top.")
                .define("mainMenuCustomBackgroundEnabled", true);
        MAIN_MENU_BACKGROUND_VARIANT = b
                .comment("Which custom main menu background to show:",
                        "1 = Forest Mill (night water mill by the river)",
                        "2 = Canopy Workshop (jungle workshop with gears)",
                        "3 = Timber Aqueduct (bridge and wooden aqueduct) [default]")
                .defineInRange("mainMenuBackgroundVariant", 3, 1, 3);
        MOVE_DEEP_CREATE_CONFIG_BUTTON = b
                .comment("Move the Deep Create Config (Create Deep Seas goggles) button on the main menu to the bottom-left corner, next to the Create button if it sits there. Menu buttons are never moved.")
                .define("moveDeepCreateConfigButtonToBottomLeft", true);
        b.pop();
        SPEC = b.build();
    }

    private PatchClientConfig() {}

    public static boolean customBackgroundEnabled() {
        try {
            return SPEC.isLoaded() ? MAIN_MENU_CUSTOM_BACKGROUND_ENABLED.get() : true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    public static int backgroundVariant() {
        try {
            if (!SPEC.isLoaded()) return 3;
            int v = MAIN_MENU_BACKGROUND_VARIANT.get();
            return (v >= 1 && v <= 3) ? v : 3;
        } catch (RuntimeException e) {
            return 3;
        }
    }

    public static boolean moveDeepButton() {
        try {
            return SPEC.isLoaded() ? MOVE_DEEP_CREATE_CONFIG_BUTTON.get() : true;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
