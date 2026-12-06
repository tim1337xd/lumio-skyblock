package dev.tim1337.lumio.skyblock.mixin;

import dev.tim1337.lumio.skyblock.SkyBlockAddon;
import dev.tim1337.lumio.skyblock.diana.SpadeMusic;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;

/**
 * Diana's "Mute bugged spade sounds" ({@link SpadeMusic}): a music track the server started at a trail point is not played. Only the playing is left
 * out: the sound packet was handled as always before (Lumio's listeners of the server's sounds, and with them the guess, have its id and pitch), and
 * nothing is sent. Injected where the game first asks the sound for its volume: the sound is resolved by then (its pitch can be read) and nothing
 * has started yet, also for a sound the game played later than it arrived. Every other sound leaves after a cheap check.
 */
@Mixin(SoundEngine.class)
public abstract class SpadeMusicMixin {
	@Inject(method = "play", cancellable = true, at = @At(value = "INVOKE", ordinal = 0,
		target = "Lnet/minecraft/client/resources/sounds/SoundInstance;getVolume()F"))
	private void evskyblock$muteSpadeMusic(SoundInstance sound, CallbackInfoReturnable<SoundEngine.PlayResult> cir) {
		if (!SpadeMusic.muting() || !SkyBlockAddon.active()) {
			return;
		}
		if (SpadeMusic.mutes(sound.getIdentifier().toString(), sound.getX(), sound.getY(), sound.getZ(), sound.getPitch(), sound.isRelative())) {
			cir.setReturnValue(SoundEngine.PlayResult.NOT_STARTED);
		}
	}
}
