package uk.co.oliwali.HawkEye.util;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;

/**
 * Tracks short-lived TNT chain ownership so secondary TNT explosions can be
 * attributed to the original chain starter.
 */
public final class ExplosionOriginTracker {

	private static final Map<String, Origin> pendingTntActors = new HashMap<String, Origin>();
	private static final long MAX_AGE_MS = 2L * 60L * 1000L;
	private static final int MAX_DISTANCE_SQ = 256;

	private ExplosionOriginTracker() { }

	public static synchronized void markPrimedTnt(Block block, String actor) {
		if (block == null || block.getWorld() == null || actor == null)
			return;
		if (block.getType() != Material.TNT)
			return;
		String normalizedActor = actor.trim();
		if (normalizedActor.length() == 0)
			return;

		pruneExpired();
		Location location = block.getLocation();
		pendingTntActors.put(key(location), new Origin(normalizedActor, location));
	}

	public static synchronized String consumeActor(Location location) {
		if (location == null || location.getWorld() == null)
			return null;

		pruneExpired();

		String directKey = key(location);
		Origin direct = pendingTntActors.remove(directKey);
		if (direct != null)
			return direct.actor;

		String worldName = location.getWorld().getName();
		int x = location.getBlockX();
		int y = location.getBlockY();
		int z = location.getBlockZ();

		String bestKey = null;
		int bestDistanceSq = Integer.MAX_VALUE;

		for (Map.Entry<String, Origin> entry : pendingTntActors.entrySet()) {
			Origin origin = entry.getValue();
			if (!origin.world.equals(worldName))
				continue;
			int dx = x - origin.x;
			int dy = y - origin.y;
			int dz = z - origin.z;
			int distanceSq = dx * dx + dy * dy + dz * dz;
			if (distanceSq <= MAX_DISTANCE_SQ && distanceSq < bestDistanceSq) {
				bestDistanceSq = distanceSq;
				bestKey = entry.getKey();
			}
		}

		if (bestKey == null)
			return null;

		Origin nearest = pendingTntActors.remove(bestKey);
		return nearest == null ? null : nearest.actor;
	}

	private static void pruneExpired() {
		long now = System.currentTimeMillis();
		Iterator<Map.Entry<String, Origin>> iterator = pendingTntActors.entrySet().iterator();
		while (iterator.hasNext()) {
			Map.Entry<String, Origin> entry = iterator.next();
			if (now - entry.getValue().createdAt > MAX_AGE_MS)
				iterator.remove();
		}
	}

	private static String key(Location location) {
		return location.getWorld().getName() + ":" + location.getBlockX() + ":" + location.getBlockY() + ":" + location.getBlockZ();
	}

	private static final class Origin {
		private final String actor;
		private final String world;
		private final int x;
		private final int y;
		private final int z;
		private final long createdAt;

		private Origin(String actor, Location location) {
			this.actor = actor;
			this.world = location.getWorld().getName();
			this.x = location.getBlockX();
			this.y = location.getBlockY();
			this.z = location.getBlockZ();
			this.createdAt = System.currentTimeMillis();
		}
	}
}
