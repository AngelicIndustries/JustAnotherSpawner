package jas.mixins.early.minecraft;

import jas.common.JustAnotherSpawner;
import net.minecraft.entity.EntityLiving;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;

/**
 * With natural despawning off, a mob is never removed for being far from players or idle. Only the removal is skipped:
 * the rest of the despawn check still runs, so a mob's idle age still resets near players and its wandering keeps
 * working.
 */
@Mixin(EntityLiving.class)
public abstract class MixinEntityLivingDespawn {

	@WrapWithCondition(method = "despawnEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/EntityLiving;setDead()V"))
	private boolean jas$despawns(EntityLiving self) {
		return JustAnotherSpawner.globalSettings() == null || JustAnotherSpawner.globalSettings().naturalDespawning;
	}
}
