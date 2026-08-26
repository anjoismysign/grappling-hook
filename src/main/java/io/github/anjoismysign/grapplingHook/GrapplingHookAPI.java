package io.github.anjoismysign.grapplingHook;

import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

import java.util.function.Function;

public interface GrapplingHookAPI {
    /**
     * @param discriminator return 'true' if input is a grappling hook, return 'false' otherwise
     * @throws IllegalStateException when the plugin already registered a discriminator
     */
    void addGrapplingHookDiscriminator(@NotNull Plugin plugin, @NotNull Function<ItemStack, Boolean> discriminator);
}
