package com.example.shadowmonarch;

import net.minecraft.commands.Commands;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingExperienceDropEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class ShadowEvents {
    /** The only target each shadow is currently allowed to attack. */
    private final Map<UUID, UUID> orders = new HashMap<>();

    @SubscribeEvent
    public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        CompoundTag data = Hunter.data(p);
        if (!data.getBoolean("started")) {
            data.putBoolean("started", true);
            data.putInt("level", 1);
            Hunter.setMana(p, Hunter.maxMana(p));
            p.sendSystemMessage(Component.literal("[System] You have been chosen as a Player."));
        }
        Hunter.applyStats(p);
        giveItems(p);
    }

    @SubscribeEvent
    public void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Hunter.applyStats(p);
        p.setHealth(p.getMaxHealth());
        giveItems(p);
    }

    private void giveItems(ServerPlayer p) {
        for (Item item : List.of(ShadowMonarch.CORE.get(), ShadowMonarch.FANG.get())) {
            ItemStack stack = new ItemStack(item);
            if (!p.getInventory().contains(stack)) p.getInventory().add(stack);
        }
    }

    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            Shadows.dismissAll(p);
            Shadows.CORPSES.remove(p.getUUID());
        }
    }

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer p)) return;
        if (p.tickCount % 20 != 0) return;
        Hunter.setMana(p, Hunter.mana(p) + 2 + Hunter.level(p) * 0.2);
        if (p.getMainHandItem().is(ShadowMonarch.CORE.get()) || p.getMainHandItem().is(ShadowMonarch.FANG.get())) {
            Hunter.say(p, "Lv " + Hunter.level(p) + " | Mana " + (int) Hunter.mana(p) + "/" + Hunter.maxMana(p)
                    + " | Army " + Hunter.army(p).size() + "/" + Hunter.maxArmy(p));
        }
    }

    @SubscribeEvent
    public void onDeath(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (dead.level().isClientSide()) return;
        if (dead instanceof ServerPlayer p) { Shadows.dismissAll(p); return; }
        if (Shadows.isShadow(dead)) { orders.remove(dead.getUUID()); return; }

        Entity killer = event.getSource().getEntity();
        ServerPlayer player = null;
        if (killer instanceof ServerPlayer p) player = p;
        else if (killer != null && Shadows.isShadow(killer)) {
            player = dead.getServer().getPlayerList().getPlayer(Shadows.owner(killer));
        }
        if (player == null || !(dead instanceof Enemy)) return;

        Hunter.addXp(player, Math.max(5, (int) dead.getMaxHealth()));
        Hunter.questKill(player);
        if (Shadows.canExtract(dead.getType())) {
            Shadows.CORPSES.put(player.getUUID(), new Shadows.Corpse(dead.getType(), dead.getX(), dead.getY(),
                    dead.getZ(), dead.getMaxHealth(), dead.level().getGameTime(), new int[1]));
            Hunter.say(player, "A shadow lingers. Use the Shadow Core to make it ARISE.");
        }
    }

    @SubscribeEvent
    public void onShadowTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Mob mob) || mob.level().isClientSide() || !Shadows.isShadow(mob)) return;
        mob.clearFire();
        if (mob.tickCount % 10 != 0) return;

        UUID ownerId = Shadows.owner(mob);
        ServerPlayer owner = mob.getServer().getPlayerList().getPlayer(ownerId);
        Map<Integer, UUID> out = Shadows.ACTIVE.get(ownerId);
        // Removes leftovers from a reload, a logout or a dimension change.
        if (owner == null || owner.level() != mob.level() || out == null || !out.containsValue(mob.getUUID())) {
            mob.discard();
            return;
        }

        LivingEntity target = pickTarget(mob, owner);
        if (target != null) {
            orders.put(mob.getUUID(), target.getUUID());
            mob.setTarget(target);
        } else {
            orders.remove(mob.getUUID());
            mob.setTarget(null);
            if (mob.distanceToSqr(owner) > 36) mob.getNavigation().moveTo(owner, 1.2);
        }
        if (mob.distanceToSqr(owner) > 576) mob.teleportTo(owner.getX(), owner.getY(), owner.getZ());
    }

    private LivingEntity pickTarget(Mob mob, ServerPlayer owner) {
        LivingEntity attacked = owner.getLastHurtMob();
        if (valid(attacked, owner) && owner.tickCount - owner.getLastHurtMobTimestamp() < 200) return attacked;
        LivingEntity attacker = owner.getLastHurtByMob();
        if (valid(attacker, owner)) return attacker;
        return mob.level().getEntitiesOfClass(Mob.class, owner.getBoundingBox().inflate(12),
                        e -> e instanceof Enemy && valid(e, owner) && mob.hasLineOfSight(e))
                .stream().min((a, b) -> Double.compare(mob.distanceToSqr(a), mob.distanceToSqr(b)))
                .orElse(null);
    }

    private boolean valid(LivingEntity e, ServerPlayer owner) {
        return e != null && e != owner && e.isAlive() && !owner.getUUID().equals(Shadows.owner(e))
                && e.distanceToSqr(owner) < 576;
    }

    @SubscribeEvent
    public void onChangeTarget(LivingChangeTargetEvent event) {
        LivingEntity mob = event.getEntity();
        LivingEntity target = event.getNewTarget();
        if (target == null || !Shadows.isShadow(mob)) return;
        if (!target.getUUID().equals(orders.get(mob.getUUID()))) event.setCanceled(true);
    }

    @SubscribeEvent
    public void onAttack(LivingAttackEvent event) {
        Entity attacker = event.getSource().getEntity();
        if (attacker == null) return;
        LivingEntity victim = event.getEntity();
        UUID a = Shadows.isShadow(attacker) ? Shadows.owner(attacker) : attacker.getUUID();
        UUID v = Shadows.isShadow(victim) ? Shadows.owner(victim) : victim.getUUID();
        if ((Shadows.isShadow(attacker) || Shadows.isShadow(victim)) && a.equals(v)) event.setCanceled(true);
    }

    @SubscribeEvent
    public void onDrops(LivingDropsEvent event) {
        if (Shadows.isShadow(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public void onXpDrop(LivingExperienceDropEvent event) {
        if (Shadows.isShadow(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("shadow")
                .then(Commands.literal("status").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    CompoundTag d = Hunter.data(p);
                    p.sendSystemMessage(Component.literal("Level " + Hunter.level(p) + " | XP " + d.getInt("xp")
                            + "/" + Hunter.level(p) * 50 + " | Mana " + (int) Hunter.mana(p) + "/" + Hunter.maxMana(p)
                            + " | Army " + Hunter.army(p).size() + "/" + Hunter.maxArmy(p)));
                    long today = p.level().getDayTime() / 24000L;
                    int kills = d.getLong("questDay") == today ? d.getInt("questKills") : 0;
                    p.sendSystemMessage(Component.literal("Daily quest: " + Math.min(kills, Hunter.QUEST_KILLS)
                            + "/" + Hunter.QUEST_KILLS + " kills"));
                    return 1;
                }))
                .then(Commands.literal("release").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    Shadows.dismissAll(p);
                    Hunter.army(p).clear();
                    p.sendSystemMessage(Component.literal("Your army has been released."));
                    return 1;
                })));
    }
}
