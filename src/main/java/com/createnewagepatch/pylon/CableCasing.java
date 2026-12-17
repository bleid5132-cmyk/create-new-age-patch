package com.createnewagepatch.pylon;

import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Create-style decorative casing applied to an {@link UndergroundCableBlock} or {@link HvConnectorBlock}
 * to hide the cable/connector (and connected power-line wires) inside a solid wall block while keeping
 * full FE transfer and chunk loading active.
 */
public enum CableCasing implements StringRepresentable {
    NONE("none", null),
    ANDESITE("andesite", ResourceLocation.fromNamespaceAndPath("create", "andesite_casing")),
    BRASS("brass", ResourceLocation.fromNamespaceAndPath("create", "brass_casing")),
    COPPER("copper", ResourceLocation.fromNamespaceAndPath("create", "copper_casing"));

    private final String serializedName;
    @Nullable
    private final ResourceLocation itemId;

    CableCasing(String serializedName, @Nullable ResourceLocation itemId) {
        this.serializedName = serializedName;
        this.itemId = itemId;
    }

    @Override
    public String getSerializedName() {
        return serializedName;
    }

    public boolean isEncased() {
        return this != NONE;
    }

    @Nullable
    public ResourceLocation getItemId() {
        return itemId;
    }

    /** Resolves the matching Create casing item stack, or {@link ItemStack#EMPTY} for {@link #NONE}. */
    public ItemStack toItemStack() {
        if (itemId == null) return ItemStack.EMPTY;
        Item item = BuiltInRegistries.ITEM.get(itemId);
        if (item == Items.AIR) return ItemStack.EMPTY;
        return new ItemStack(item);
    }

    /** Localized display name of the installed casing. */
    public Component getDisplayName() {
        ItemStack stack = toItemStack();
        if (!stack.isEmpty()) return stack.getHoverName();
        return Component.translatable("createnewagepatch.casing." + serializedName);
    }

    /** Matches a held item stack against supported Create casings, or returns {@link #NONE}. */
    public static CableCasing fromItemStack(ItemStack stack) {
        if (stack.isEmpty()) return NONE;
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (key == null) return NONE;
        for (CableCasing casing : values()) {
            if (casing.itemId != null && casing.itemId.equals(key)) {
                return casing;
            }
        }
        return NONE;
    }
}
