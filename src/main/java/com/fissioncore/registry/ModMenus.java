package com.fissioncore.registry;

import com.fissioncore.FissionCore;
import com.fissioncore.menu.HeatPortMenu;
import com.fissioncore.menu.ReactorMenu;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModMenus {
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, FissionCore.MODID);

    public static final DeferredHolder<MenuType<?>, MenuType<ReactorMenu>> REACTOR =
            MENUS.register("reactor", () -> IMenuTypeExtension.create(ReactorMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<HeatPortMenu>> HEAT_PORT =
            MENUS.register("heat_port", () -> IMenuTypeExtension.create(HeatPortMenu::new));

    private ModMenus() {}
}
