package dev.tim1337.lumio.skyblock.mixin;

import dev.tim1337.lumio.skyblock.SkyBlockFeatures;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundMapItemDataPacket;

/**
 * The server's map data, after the game stored it (at the end, on the game's own thread): the dungeon map panel learns which map is the
 * dungeon's from it, without waiting for the hotbar's map item. Only read; the game handles the packet as always.
 */
@Mixin(ClientPacketListener.class)
public abstract class MapDataPacketMixin {
	@Inject(method = "handleMapItemData", at = @At("TAIL"))
	private void evskyblock$mapData(ClientboundMapItemDataPacket packet, CallbackInfo ci) {
		var patch = packet.colorPatch();
		SkyBlockFeatures.DUNGEON_MAP.mapData(packet.mapId().id(), patch.isPresent() ? patch.get().width() : 0,
			patch.isPresent() ? patch.get().height() : 0);
	}
}
