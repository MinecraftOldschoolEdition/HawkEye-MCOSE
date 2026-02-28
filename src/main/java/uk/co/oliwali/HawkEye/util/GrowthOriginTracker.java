package uk.co.oliwali.HawkEye.util;

import java.util.HashMap;
import java.util.Map;

import org.bukkit.Location;
import org.bukkit.block.Block;

/**
 * Tracks ownership of placed growth starters (saplings/mushrooms) so growth logs can be attributed.
 */
public final class GrowthOriginTracker {

	private static final Map<String, Origin> saplings = new HashMap<String, Origin>();
	private static final Map<String, Origin> mushrooms = new HashMap<String, Origin>();
	private static final Map<String, GrowthEventCounter> recentGrowthEvents = new HashMap<String, GrowthEventCounter>();
	private static final long MAX_AGE_MS = 7L * 24L * 60L * 60L * 1000L;
	private static final long MAX_EVENT_AGE_MS = 15000L;

	private GrowthOriginTracker() { }

	public static synchronized void recordPlacement(String player, Block block) {
		if (player == null || block == null || block.getWorld() == null)
			return;
		int typeId = block.getTypeId();
		String k = key(block.getLocation());
		if (typeId == 6) {
			saplings.put(k, new Origin(player));
		} else if (typeId == 39 || typeId == 40) {
			mushrooms.put(k, new Origin(player));
		}
	}

	public static synchronized void clear(Location location) {
		if (location == null || location.getWorld() == null)
			return;
		String k = key(location);
		saplings.remove(k);
		mushrooms.remove(k);
	}

	public static synchronized String resolveTreeOwner(Location sourceLocation) {
		return resolve(saplings, sourceLocation);
	}

	public static synchronized String resolveMushroomOwner(Location sourceLocation) {
		return resolve(mushrooms, sourceLocation);
	}

	public static synchronized String resolveTreeOwnerNear(Location sourceLocation) {
		return resolveNearby(saplings, sourceLocation);
	}

	public static synchronized String resolveMushroomOwnerNear(Location sourceLocation) {
		return resolveNearby(mushrooms, sourceLocation);
	}

	public static synchronized void propagateTreeOwner(Location sourceLocation, Location newLocation) {
		String owner = resolveTreeOwner(sourceLocation);
		if (owner == null)
			owner = resolveTreeOwnerNear(sourceLocation);
		if (owner == null || newLocation == null || newLocation.getWorld() == null)
			return;
		saplings.put(key(newLocation), new Origin(owner));
	}

	public static synchronized void propagateMushroomOwner(Location sourceLocation, Location newLocation) {
		String owner = resolveMushroomOwner(sourceLocation);
		if (owner == null)
			owner = resolveMushroomOwnerNear(sourceLocation);
		if (owner == null || newLocation == null || newLocation.getWorld() == null)
			return;
		mushrooms.put(key(newLocation), new Origin(owner));
	}

	public static synchronized void markGrowthEvent(Location sourceLocation) {
		markGrowthEvents(sourceLocation, 1);
	}

	public static synchronized void markGrowthEvents(Location sourceLocation, int count) {
		if (sourceLocation == null || sourceLocation.getWorld() == null)
			return;
		if (count < 1)
			count = 1;
		pruneGrowthEvents();
		String key = key(sourceLocation);
		GrowthEventCounter counter = recentGrowthEvents.get(key);
		if (counter == null) {
			counter = new GrowthEventCounter();
			recentGrowthEvents.put(key, counter);
		}
		counter.count += count;
		counter.lastUpdate = System.currentTimeMillis();
	}

	public static synchronized int consumeRecentGrowthEventCount(Location sourceLocation) {
		if (sourceLocation == null || sourceLocation.getWorld() == null)
			return 0;
		pruneGrowthEvents();
		GrowthEventCounter counter = recentGrowthEvents.remove(key(sourceLocation));
		return counter == null ? 0 : counter.count;
	}

	private static String resolve(Map<String, Origin> map, Location location) {
		if (location == null || location.getWorld() == null)
			return null;
		String k = key(location);
		Origin origin = map.get(k);
		if (origin == null)
			return null;
		if ((System.currentTimeMillis() - origin.createdAt) > MAX_AGE_MS) {
			map.remove(k);
			return null;
		}
		return origin.player;
	}

	private static String resolveNearby(Map<String, Origin> map, Location location) {
		if (location == null || location.getWorld() == null)
			return null;
		for (int x = -1; x <= 1; x++) {
			for (int y = -1; y <= 1; y++) {
				for (int z = -1; z <= 1; z++) {
					Location candidate = new Location(location.getWorld(), location.getBlockX() + x, location.getBlockY() + y, location.getBlockZ() + z);
					String owner = resolve(map, candidate);
					if (owner != null)
						return owner;
				}
			}
		}
		return null;
	}

	private static void pruneGrowthEvents() {
		long now = System.currentTimeMillis();
		Map<String, GrowthEventCounter> snapshot = new HashMap<String, GrowthEventCounter>(recentGrowthEvents);
		for (Map.Entry<String, GrowthEventCounter> entry : snapshot.entrySet()) {
			GrowthEventCounter counter = entry.getValue();
			if (counter == null || now - counter.lastUpdate > MAX_EVENT_AGE_MS)
				recentGrowthEvents.remove(entry.getKey());
		}
	}

	private static String key(Location location) {
		return location.getWorld().getName() + ":" + location.getBlockX() + ":" + location.getBlockY() + ":" + location.getBlockZ();
	}

	private static final class Origin {
		private final String player;
		private final long createdAt;

		private Origin(String player) {
			this.player = player;
			this.createdAt = System.currentTimeMillis();
		}
	}

	private static final class GrowthEventCounter {
		private int count;
		private long lastUpdate;

		private GrowthEventCounter() {
			this.count = 0;
			this.lastUpdate = System.currentTimeMillis();
		}
	}
}
