package dev.tim1337.lumio.skyblock.mixin;

import dev.tim1337.lumio.skyblock.SkyBlockAddon;
import dev.tim1337.lumio.skyblock.SkyBlockFeatures;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * No paths from grass on 26.2: here the game sets the path only on the server, and the client of a shovel only plays the flatten sound. So that is
 * all that is left out; the method still returns what it returns, and the click is sent as the game sends it. (26.3 turns blocks in another class:
 * its own version of this mixin lies under mc/26.3.)
 */
@Mixin(ShovelItem.class)
public abstract class GrassPathMixin {
	/** The sound is played only in the branch that flattens; the second block state of the method is what the block would become. */
	@WrapOperation(method = "useOn", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/level/Level;playSound(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/BlockPos;Lnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FF)V"))
	private void evskyblock$flattenSound(Level level, Entity player, BlockPos pos, SoundEvent sound, SoundSource source, float volume, float pitch,
		Operation<Void> original, @Local(argsOnly = true) UseOnContext context, @Local(ordinal = 1) BlockState becomes) {
		if (SkyBlockAddon.active() && SkyBlockFeatures.NO_GRASS_PATHS.keepsBlock(level, context.getItemInHand(), becomes)) {
			return;
		}
		original.call(level, player, pos, sound, source, volume, pitch);
	}
}
