package com.example.shadowmonarch;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

import java.util.UUID;

/** A player's level, XP, mana, army and daily quest. Saved on the player and kept after death. */
public final class Hunter {
    private static final UUID HEALTH_ID = UUID.fromString("6f1c2a10-1111-4c3a-9a10-000000000001");
    private static final UUID DAMAGE_ID = UUID.fromString("6f1c2a10-1111-4c3a-9a10-000000000002");
    private static final UUID SPEED_ID = UUID.fromString("6f1c2a10-1111-4c3a-9a10-000000000003");
    public static final int QUEST_KILLS = 10;

    public static CompoundTag data(Player player) {
        CompoundTag root = player.getPersistentData();
        CompoundTag persisted = root.getCompound(Player.PERSISTED_NBT_TAG);
        root.put(Player.PERSISTED_NBT_TAG, persisted);
        CompoundTag mine = persisted.getCompound(ShadowMonarch.MODID);
        persisted.put(ShadowMonarch.MODID, mine);
        return mine;
    }

    public static int level(Player p) { return Math.max(1, data(p).getInt("level")); }
    public static int maxMana(Player p) { return 50 + level(p) * 10; }
    public static int maxArmy(Player p) { return 3 + level(p) / 5; }
    public static double mana(Player p) { return data(p).getDouble("mana"); }

    public static void setMana(Player p, double value) {
        data(p).putDouble("mana", Math.max(0, Math.min(maxMana(p), value)));
    }

    public static boolean spendMana(ServerPlayer p, int cost) {
        if (mana(p) < cost) {
            say(p, "Not enough mana (" + (int) mana(p) + "/" + cost + ")");
            return false;
        }
        setMana(p, mana(p) - cost);
        return true;
    }

    public static ListTag army(Player p) {
        CompoundTag data = data(p);
        ListTag list = data.getList("army", Tag.TAG_STRING);
        data.put("army", list);
        return list;
    }

    public static void addXp(ServerPlayer p, int amount) {
        CompoundTag data = data(p);
        int level = level(p);
        int xp = data.getInt("xp") + amount;
        boolean levelled = false;
        while (xp >= level * 50 && level < 100) {
            xp -= level * 50;
            level++;
            levelled = true;
        }
        data.putInt("xp", xp);
        data.putInt("level", level);
        if (levelled) {
            applyStats(p);
            p.setHealth(p.getMaxHealth());
            setMana(p, maxMana(p));
            p.sendSystemMessage(Component.literal("[System] Level up! You are now level " + level)
                    .withStyle(ChatFormatting.AQUA));
        }
    }

    /** Counts a kill toward today's quest (one quest per Minecraft day). */
    public static void questKill(ServerPlayer p) {
        CompoundTag data = data(p);
        long day = p.level().getDayTime() / 24000L;
        if (data.getLong("questDay") != day) {
            data.putLong("questDay", day);
            data.putInt("questKills", 0);
        }
        int kills = data.getInt("questKills") + 1;
        data.putInt("questKills", kills);
        if (kills == QUEST_KILLS) {
            p.sendSystemMessage(Component.literal("[System] Daily quest complete: +100 XP, full recovery")
                    .withStyle(ChatFormatting.GOLD));
            p.setHealth(p.getMaxHealth());
            p.getFoodData().setFoodLevel(20);
            addXp(p, 100);
        }
    }

    public static void applyStats(ServerPlayer p) {
        int extra = level(p) - 1;
        modify(p, Attributes.MAX_HEALTH, HEALTH_ID, Math.min(40, extra));
        modify(p, Attributes.ATTACK_DAMAGE, DAMAGE_ID, Math.min(10, extra * 0.25));
        modify(p, Attributes.MOVEMENT_SPEED, SPEED_ID, Math.min(0.04, extra * 0.001));
    }

    private static void modify(ServerPlayer p, Attribute attribute, UUID id, double amount) {
        AttributeInstance instance = p.getAttribute(attribute);
        if (instance == null) return;
        instance.removeModifier(id);
        instance.addPermanentModifier(new AttributeModifier(id, "shadowmonarch", amount,
                AttributeModifier.Operation.ADDITION));
    }

    public static void say(ServerPlayer p, String text) {
        p.displayClientMessage(Component.literal(text).withStyle(ChatFormatting.LIGHT_PURPLE), true);
    }
}
