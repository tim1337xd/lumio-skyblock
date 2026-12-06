package dev.tim1337.lumio.skyblock.mixin;

import dev.tim1337.lumio.skyblock.SkyBlockFeatures;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;

/**
 * A teleport of the player by the server: where he stood just before the game applies it (after the switch to the game's thread, so this runs
 * once), and how he stands and faces right after it. Only read; the game handles the teleport as always.
 */
@Mixin(ClientPacketListener.class)
public abstract class TeleportPacketMixin {
	@Unique
	private double evskyblock$fromX;
	@Unique
	private double evskyblock$fromZ;

	@Inject(method = "handleMovePlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V", shift = At.Shift.AFTER))
	private void evskyblock$beforeTeleport(ClientboundPlayerPositionPacket packet, CallbackInfo ci) {
		LocalPlayer player = Minecraft.getInstance().player;
		evskyblock$fromX = player == null ? Double.NaN : player.getX();
		evskyblock$fromZ = player == null ? Double.NaN : player.getZ();
	}

	@Inject(method = "handleMovePlayer", at = @At("TAIL"))
	private void evskyblock$afterTeleport(ClientboundPlayerPositionPacket packet, CallbackInfo ci) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player != null && !Double.isNaN(evskyblock$fromX)) {
			SkyBlockFeatures.DUNGEON_PUZZLES.teleported(evskyblock$fromX, evskyblock$fromZ, player, packet);
		}
	}
}
