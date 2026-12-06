package dev.tim1337.lumio.skyblock.mixin;

import dev.tim1337.lumio.skyblock.SkyBlockAddon;
import dev.tim1337.lumio.skyblock.SkyBlockFeatures;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.BlockTransformer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;

/**
 * No paths from grass on 26.3: a tool turns a block through its block transformer, on the server and, as a guess, on the client too. On the client
 * the change to a path is left out with what comes with it (its sound, particles and game event), each wrapped where it is called; everything else
 * runs as the game's, and the method still returns SUCCESS. That result decides whether the game also sends a use of the item after the click, so
 * keeping it keeps the packets the game sends; the click itself is sent by the game before and after, untouched.
 */
@Mixin(BlockTransformer.class)
public abstract class GrassPathMixin {
	/** The block change comes first in the method: the decision is made here and shared with the calls after it. */
	@WrapOperation(method = "transformBlock", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"))
	private boolean evskyblock$keepBlock(Level level, BlockPos pos, BlockState becomes, int flags, Operation<Boolean> original,
		@Local(argsOnly = true) UseOnContext context, @Share("kept") LocalBooleanRef kept) {
		if (SkyBlockAddon.active() && SkyBlockFeatures.NO_GRASS_PATHS.keepsBlock(level, context.getItemInHand(), becomes)) {
			kept.set(true);
			// the game drops this value
			return false;
		}
		return original.call(level, pos, becomes, flags);
	}

	@WrapOperation(method = "transformBlock", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/level/Level;playSound(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/BlockPos;Lnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FF)V"))
	private void evskyblock$keepSound(Level level, Entity player, BlockPos pos, SoundEvent sound, SoundSource source, float volume, float pitch,
		Operation<Void> original, @Share("kept") LocalBooleanRef kept) {
		if (!kept.get()) {
			original.call(level, player, pos, sound, source, volume, pitch);
		}
	}

	@WrapOperation(method = "transformBlock", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/core/component/BlockTransformer$TransformParticle;send(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/BlockPos;)V"))
	private void evskyblock$keepParticles(BlockTransformer.TransformParticle particle, Level level, Entity player, BlockPos pos, Operation<Void> original,
		@Share("kept") LocalBooleanRef kept) {
		if (!kept.get()) {
			original.call(particle, level, player, pos);
		}
	}

	@WrapOperation(method = "transformBlock", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/level/Level;gameEvent(Lnet/minecraft/core/Holder;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/gameevent/GameEvent$Context;)V"))
	private void evskyblock$keepGameEvent(Level level, Holder<GameEvent> event, BlockPos pos, GameEvent.Context about, Operation<Void> original,
		@Share("kept") LocalBooleanRef kept) {
		if (!kept.get()) {
			original.call(level, event, pos, about);
		}
	}
}
