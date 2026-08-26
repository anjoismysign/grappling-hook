package io.github.anjoismysign.grapplingHook.event;

import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

public class GrapplingHookEvent extends Event implements Cancellable {
    private static final HandlerList HANDLERS_LIST = new HandlerList();

    @Override
    public HandlerList getHandlers() {
        return HANDLERS_LIST;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS_LIST;
    }

    private final @NotNull Player player;
    private final @NotNull ItemStack itemStack;
    private boolean cancel;

    public GrapplingHookEvent(@NotNull Player player,
                              @NotNull ItemStack itemStack){
        this.player = player;
        this.itemStack = itemStack;
        this.cancel = false;
    }

    public @NotNull Player getPlayer() {
        return player;
    }

    public @NotNull ItemStack getItemStack() {
        return itemStack;
    }

    @Override
    public boolean isCancelled() {
        return cancel;
    }

    @Override
    public void setCancelled(boolean cancel) {
        this.cancel = cancel;
    }
}
