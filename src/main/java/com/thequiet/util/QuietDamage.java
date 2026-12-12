package com.thequiet.util;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EntityDamageSource;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.GameRules;
import net.minecraft.world.World;

/** Damage that leaves no death message, as if nothing was there. */
public final class QuietDamage {
    /** Damage type used by the invisible entity. */
    public static final String HIDDEN = "thequiet.nothing";
    /** Damage type used inside the plank dimension. */
    public static final String STAR = "thequiet.star";

    private QuietDamage() {}

    public static DamageSource hidden(Entity attacker, final boolean creative) {
        return new EntityDamageSource(HIDDEN, attacker) {
            {
                setDamageBypassesArmor();
                if (creative) {
                    setDamageAllowedInCreativeMode();
                    setDamageIsAbsolute();
                }
            }

            @Override
            public ITextComponent getDeathMessage(EntityLivingBase victim) {
                return new TextComponentString("");
            }
        };
    }

    public static DamageSource star() {
        return new DamageSource(STAR) {
            {
                setDamageBypassesArmor();
                setDamageAllowedInCreativeMode();
                setDamageIsAbsolute();
            }

            @Override
            public ITextComponent getDeathMessage(EntityLivingBase victim) {
                return new TextComponentString("");
            }
        };
    }

    /** Runs the attack with death messages switched off so chat shows nothing. */
    public static void silently(World world, Runnable attack) {
        GameRules rules = world.getGameRules();
        boolean before = rules.getBoolean("showDeathMessages");
        rules.setOrCreateGameRule("showDeathMessages", "false");
        try {
            attack.run();
        } finally {
            rules.setOrCreateGameRule("showDeathMessages", Boolean.toString(before));
        }
    }

    public static void hit(Entity attacker, EntityLivingBase target, float amount, boolean creative) {
        final DamageSource src = hidden(attacker, creative);
        silently(target.world, () -> target.attackEntityFrom(src, amount));
    }

    public static void killInDimension(EntityLivingBase target) {
        final DamageSource src = star();
        silently(target.world, () -> target.attackEntityFrom(src, 1.0E6F));
    }
}
