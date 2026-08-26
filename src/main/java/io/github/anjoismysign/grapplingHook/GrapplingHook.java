package io.github.anjoismysign.grapplingHook;

import io.github.anjoismysign.grapplingHook.event.GrapplingHookEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Function;

public class GrapplingHook extends JavaPlugin implements Listener, GrapplingHookAPI {

    private static final double MAX_DISTANCE = 30.0;
    private static final double ROPE_SPACING = 0.8;
    private static final double PULL_SPEED = 0.45;
    private static final double STOP_DISTANCE = 2.5;
    private static final Map<Plugin, Function<ItemStack, Boolean>> DISCRIMINATORS = new WeakHashMap<>();

    private final Map<UUID, Grapple> grapples = new HashMap<>();

    private BukkitTask tickTask;

    @Override
    public void onEnable() {
        Bukkit.getPluginManager().registerEvents(this, this);
        tickTask = Bukkit.getScheduler().runTaskTimer(this, this::tick, 1L, 1L);
    }

    @Override
    public void onDisable() {
        if (tickTask != null) {
            tickTask.cancel();
        }
        for (Grapple grapple : grapples.values()) {
            grapple.remove();
        }
        grapples.clear();
    }

    private boolean isGrapplingHook(ItemStack stack) {
        return DISCRIMINATORS.values()
                .stream()
                .anyMatch(discriminator -> Boolean.TRUE.equals(discriminator.apply(stack)));
    }

    @EventHandler
    public void onSneak(PlayerToggleSneakEvent event){
        if (!event.isSneaking()){
            return;
        }
        stopGrapple(event.getPlayer());
    }

    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND){
            return;
        }
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR) {
            return;
        }
        Player player = event.getPlayer();
        ItemStack stack = event.getItem();
        if (!isGrapplingHook(stack)) {
            return;
        }
        event.setCancelled(true);
        if (grapples.containsKey(player.getUniqueId())) {
            return;
        }
        GrapplingHookEvent grapplingHookEvent = new GrapplingHookEvent(player, stack);
        Bukkit.getPluginManager().callEvent(grapplingHookEvent);
        if (grapplingHookEvent.isCancelled()){
            return;
        }
        startGrapple(player, stack);
    }

    private void startGrapple(Player player, ItemStack stack) {
        var result = player.rayTraceBlocks(MAX_DISTANCE);
        if (result == null) {
            return;
        }
        ItemMeta itemMeta = stack.getItemMeta();
        if (itemMeta instanceof Damageable damageable){
            int maxDurability = damageable.getMaxDamage();
            int newDamage = damageable.getDamage() + 1;
            if (newDamage >= maxDurability) {
                stack.setAmount(stack.getAmount() - 1);
                player.playSound(player.getLocation(), Sound.ENTITY_ITEM_BREAK, 1.0F, 1.0F);
                return;
            } else {
                damageable.setDamage(newDamage);
                stack.setItemMeta(damageable);
            }
        }
        Location target = result.getHitPosition().toLocation(player.getWorld());
        ItemDisplay hook = player.getWorld().spawn(target, ItemDisplay.class);
        hook.setPersistent(false);
        hook.setItemStack(new ItemStack(Material.COBWEB));
        Grapple grapple = new Grapple(player, target, hook);
        grapples.put(player.getUniqueId(), grapple);
        updateRope(grapple);
    }

    private void tick() {
        Grapple[] active = grapples.values().toArray(new Grapple[0]);
        for (Grapple grapple : active) {
            Player player = grapple.player;
            if (!player.isOnline()) {
                grapple.remove();
                grapples.remove(player.getUniqueId());
                continue;
            }
            if (player.isDead()) {
                stopGrapple(player);
                continue;
            }
            updateRope(grapple);
            pullPlayer(grapple);
        }
    }

    private void updateRope(Grapple grapple) {
        Location start = grapple.player.getEyeLocation();
        Location end = grapple.target;
        Vector difference = end.toVector().subtract(start.toVector());
        double distance = difference.length();
        if (distance <= 0.05) {
            return;
        }
        Vector direction = difference.normalize();
        int requiredWebs = (int) Math.ceil(distance / ROPE_SPACING);
        while (grapple.rope.size() < requiredWebs) {
            BlockDisplay web = start.getWorld().spawn(start, BlockDisplay.class);
            web.setPersistent(false);
            web.setBlock(Material.COBWEB.createBlockData());
            grapple.rope.add(web);
        }
        while (grapple.rope.size() > requiredWebs) {
            int last = grapple.rope.size() - 1;
            BlockDisplay web = grapple.rope.remove(last);
            web.remove();
        }

        for (int index = 0; index < requiredWebs; index++) {
            double distanceAlongRope = index * ROPE_SPACING;
            if (distanceAlongRope > distance) {
                distanceAlongRope = distance;
            }
            Location position = start.clone().add(direction.clone().multiply(distanceAlongRope));
            grapple.rope.get(index).teleport(position);
        }
    }

    private void pullPlayer(Grapple grapple) {
        Player player = grapple.player;
        Location target = grapple.target;
        Location playerLocation = player.getLocation();
        Vector direction = target.toVector().subtract(playerLocation.toVector());
        double distance = direction.length();
        if (distance <= STOP_DISTANCE) {
            stopGrapple(player);
            if (target.getY() <= playerLocation.getY()){
                return;
            }
            player.setVelocity(new Vector(0,0.65,0));
            return;
        }
        direction.normalize();
        double speed = Math.min(PULL_SPEED, distance);
        Vector velocity = direction.multiply(speed);
        player.setVelocity(velocity);
    }

    private void stopGrapple(Player player) {
        player.setFallDistance(0.0F);
        Grapple grapple = grapples.remove(player.getUniqueId());
        if (grapple == null) {
            return;
        }
        grapple.remove();
    }

    @Override
    public void addGrapplingHookDiscriminator(@NotNull Plugin plugin, @NotNull Function<ItemStack, Boolean> discriminator) {
        if (DISCRIMINATORS.containsKey(plugin)){
            throw new IllegalStateException("'plugin' was already registered!");
        }
        DISCRIMINATORS.put(plugin, discriminator);
    }

    private static class Grapple {
        private final Player player;
        private final Location target;
        private final ItemDisplay hook;
        private final List<BlockDisplay> rope = new ArrayList<>();

        private Grapple(Player player, Location target, ItemDisplay hook) {
            this.player = player;
            this.target = target;
            this.hook = hook;
        }

        private void remove() {
            if (!hook.isDead()) {
                hook.remove();
            }
            for (BlockDisplay web : rope) {
                if (!web.isDead()) {
                    web.remove();
                }
            }
        }
    }
}