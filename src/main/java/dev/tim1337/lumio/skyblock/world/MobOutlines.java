package dev.tim1337.lumio.skyblock.world;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * What the outlines of mobs share: whether an entity may still carry one at all (asked in every frame, so a mob loses its outline in the frame its
 * health hits zero or it goes, not at the next scan), and the game's side of {@link TagBodies}: how a name tag's mob is read and looked for.
 */
public final class MobOutlines {
	/** The game's entities as {@link TagBodies} reads them. */
	public static final TagBodies.Reader<Entity> READER = new TagBodies.Reader<>() {
		@Override
		public int id(Entity entity) {
			return entity.getId();
		}

		@Override
		public double x(Entity entity) {
			return entity.getX();
		}

		@Override
		public double y(Entity entity) {
			return entity.getY();
		}

		@Override
		public double z(Entity entity) {
			return entity.getZ();
		}

		@Override
		public boolean living(Entity entity) {
			return shows(entity);
		}

		@Override
		public boolean died(Entity entity) {
			return !(entity instanceof LivingEntity living) || entity instanceof ArmorStand || living.getHealth() <= 0f || living.deathTime > 0;
		}
	};

	/** The mobs under a name tag, from the client's world: living things that are no armor stand and not the player, dying ones included. */
	public static final TagBodies.Finder<Entity> UNDER_TAG = MobOutlines::under;

	private MobOutlines() {
	}

	/**
	 * @return whether an entity may carry an outline now: it is still in the client's world, and a mob is neither at zero health nor in its death
	 *         animation. Asked for every outlined entity in every frame: two field reads. Armor stands keep theirs (corpses, egg sacs): the server
	 *         never gives them a health of their own.
	 */
	public static boolean shows(Entity entity) {
		if (!(entity instanceof LivingEntity living) || entity instanceof ArmorStand) {
			return !entity.isRemoved();
		}
		return !gone(entity.isRemoved(), living.getHealth(), living.deathTime);
	}

	/** @return whether a mob is gone for its outline: removed or unloaded, at zero health (the server's death), or with its death animation begun */
	public static boolean gone(boolean removed, float health, int deathTime) {
		return removed || health <= 0f || deathTime > 0;
	}

	private static List<Entity> under(Entity tag, double across, double below) {
		Minecraft client = Minecraft.getInstance();
		if (client.level == null) {
			return List.of();
		}
		AABB box = new AABB(tag.getX() - across, tag.getY() - below, tag.getZ() - across, tag.getX() + across, tag.getY(), tag.getZ() + across);
		return client.level.getEntities(tag, box, entity -> entity instanceof LivingEntity && !(entity instanceof ArmorStand) && entity != client.player);
	}
}
