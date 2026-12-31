package com.example.shadowmonarch;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/** Use: Shadow Step (level 3). Sneak + use: Unseen Hand (level 7). */
public class ShadowFangItem extends Item {
    public ShadowFangItem(Properties properties) { super(properties); }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer p) {
            if (p.isShiftKeyDown()) unseenHand(p);
            else shadowStep(p);
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide());
    }

    private void shadowStep(ServerPlayer p) {
        if (Hunter.level(p) < 3) { Hunter.say(p, "Shadow Step unlocks at level 3"); return; }
        Vec3 start = p.getEyePosition();
        Vec3 look = p.getLookAngle();
        // Stops at the first block, so you cannot target through walls.
        Vec3 end = p.pick(16, 1.0F, false).getLocation();
        AABB search = p.getBoundingBox().expandTowards(look.scale(16)).inflate(1);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(p, start, end, search,
                e -> e instanceof LivingEntity && e.isAlive() && !p.getUUID().equals(Shadows.owner(e)), 256);
        if (hit == null) { Hunter.say(p, "Look at a target"); return; }

        Entity target = hit.getEntity();
        Vec3 facing = Vec3.directionFromRotation(0, target.getYRot());
        Vec3 behind = target.position().subtract(facing.scale(1.5));
        AABB moved = p.getBoundingBox().move(behind.subtract(p.position()));
        if (!p.level().noCollision(p, moved)) { Hunter.say(p, "No room behind the target"); return; }
        if (!Hunter.spendMana(p, 15)) return;

        Shadows.particles((ServerLevel) p.level(), p.getX(), p.getY() + 1, p.getZ(), 30);
        p.teleportTo((ServerLevel) p.level(), behind.x, behind.y, behind.z, target.getYRot(), 0);
        p.getCooldowns().addCooldown(this, 40);
    }

    private void unseenHand(ServerPlayer p) {
        if (Hunter.level(p) < 7) { Hunter.say(p, "Unseen Hand unlocks at level 7"); return; }
        if (!Hunter.spendMana(p, 30)) return;
        for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(8))) {
            if (e == p || e instanceof Player || p.getUUID().equals(Shadows.owner(e))) continue;
            Vec3 away = e.position().subtract(p.position()).normalize();
            e.hurt(p.damageSources().playerAttack(p), 4 + Hunter.level(p) * 0.3F);
            e.setDeltaMovement(away.x * 1.6, 0.6, away.z * 1.6);
            e.hurtMarked = true;
        }
        Shadows.particles((ServerLevel) p.level(), p.getX(), p.getY() + 1, p.getZ(), 80);
        p.getCooldowns().addCooldown(this, 100);
    }
}
