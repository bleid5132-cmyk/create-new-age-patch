package com.fissioncore.multiblock;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Create: New Age fuel accepted by the controller's fuel slot and how many rod fuel ticks one item is worth. */
public final class ReactorFuel {
    /** One {@code create_new_age:nuclear_fuel} = 28 800 rod ticks (CNA tag {@code create_new_age:nuclear/energy_28800}). */
    public static final int NUCLEAR_FUEL_VALUE = 28800;
    /** One {@code create_new_age:radioactive_thorium} (raw, not assembled into fuel) = a quarter of a fuel item. */
    public static final int RADIOACTIVE_THORIUM_VALUE = 7200;
    /** Cap the CNA fuel acceptor also uses for a single rod. */
    public static final int ROD_FUEL_CAP = 345600;
    /** Rods are topped up when they have less than 1 minute of fuel left ... */
    public static final int FEED_THRESHOLD = 20 * 60;
    /** ... up to one fuel item worth of ticks. */
    public static final int FEED_TARGET = NUCLEAR_FUEL_VALUE;

    public static final ResourceLocation NUCLEAR_FUEL = ResourceLocation.fromNamespaceAndPath("create_new_age", "nuclear_fuel");
    public static final ResourceLocation RADIOACTIVE_THORIUM = ResourceLocation.fromNamespaceAndPath("create_new_age", "radioactive_thorium");
    public static final TagKey<Item> CNA_FUEL_TAG = ItemTags.create(ResourceLocation.fromNamespaceAndPath("create_new_age", "nuclear/fuel"));

    private ReactorFuel() {}

    public static boolean isFuel(ItemStack stack) {
        return fuelValue(stack) > 0;
    }

    public static int fuelValue(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        // Create: New Age encodes the energy of a fuel item in tags named create_new_age:nuclear/energy_<ticks>
        int tagged = stack.getTags()
                .filter(t -> t.location().getNamespace().equals("create_new_age") && t.location().getPath().startsWith("nuclear/energy_"))
                .mapToInt(t -> {
                    try {
                        return Integer.parseInt(t.location().getPath().substring("nuclear/energy_".length()));
                    } catch (NumberFormatException e) {
                        return 0;
                    }
                }).max().orElse(0);
        if (tagged > 0) return tagged;
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (NUCLEAR_FUEL.equals(id) || stack.is(CNA_FUEL_TAG)) return NUCLEAR_FUEL_VALUE;
        if (RADIOACTIVE_THORIUM.equals(id)) return RADIOACTIVE_THORIUM_VALUE;
        return 0;
    }

    public static ItemStack nuclearFuelStack() {
        return new ItemStack(BuiltInRegistries.ITEM.get(NUCLEAR_FUEL));
    }
}
