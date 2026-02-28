package uk.co.oliwali.HawkEye.util;

import java.util.HashMap;
import java.util.Map;

import org.bukkit.Location;
import org.bukkit.block.Block;

/**
 * Tracks who started a fire so spread/burn events can retain attribution.
 */
public final class FireOriginTracker {

	private static final Map<String, FireOrigin> origins = new HashMap<String, FireOrigin>();
	private static final Map<String, FireOrigin> placedFuel = new HashMap<String, FireOrigin>();
	private static final Map<String, Long> fireLogStamps = new HashMap<String, Long>();
	private static final long MAX_AGE_MS = 30L * 60L * 1000L;
	private static final long MAX_FUEL_AGE_MS = 7L * 24L * 60L * 60L * 1000L;
	private static final long FIRE_LOG_DEDUP_MS = 5000L;

	private FireOriginTracker() { }

	public static synchronized void markInitial(String player, Location fireLoc) {
		if (player == null || fireLoc == null || fireLoc.getWorld() == null)
			return;
		put(fireLoc, new FireOrigin(player, fireLoc.getWorld().getName(), fireLoc.getBlockX(), fireLoc.getBlockY(), fireLoc.getBlockZ()));
	}

	public static synchronized void markInitialFromOrigin(FireOrigin sourceOrigin, Location fireLoc) {
		if (sourceOrigin == null || fireLoc == null || fireLoc.getWorld() == null)
			return;
		put(fireLoc, new FireOrigin(sourceOrigin.player, sourceOrigin.world, sourceOrigin.x, sourceOrigin.y, sourceOrigin.z));
	}

	public static synchronized void recordPlacedFuel(String player, Block block) {
		if (player == null || block == null || block.getWorld() == null)
			return;
		recordPlacedFuel(player, block.getLocation(), block.getTypeId());
	}

	public static synchronized void recordPlacedFuel(String player, Location location, int typeId) {
		if (player == null || location == null || location.getWorld() == null)
			return;
		if (!isTrackableFuelType(typeId)) {
			clearPlacedFuel(location);
			return;
		}
		placedFuel.put(key(location), new FireOrigin(player, location.getWorld().getName(), location.getBlockX(), location.getBlockY(), location.getBlockZ()));
	}

	public static synchronized void clearPlacedFuel(Location loc) {
		if (loc == null || loc.getWorld() == null)
			return;
		placedFuel.remove(key(loc));
	}

	public static synchronized FireOrigin resolvePlacedFuelNear(Block fireBlock) {
		return resolvePlacedFuelNearby(fireBlock);
	}

	public static synchronized String resolveFuelOwner(Block block) {
		FireOrigin origin = resolvePlacedFuelNearby(block);
		return origin == null ? null : origin.player;
	}

	public static synchronized String resolveFuelOwner(Location location) {
		FireOrigin origin = getPlacedFuel(location);
		return origin == null ? null : origin.player;
	}

	private static FireOrigin resolvePlacedFuelNearby(Block block) {
		if (block == null)
			return null;
		int[][] offsets = new int[][]{
				{0, 0, 0},
				{1, 0, 0},
				{-1, 0, 0},
				{0, 1, 0},
				{0, -1, 0},
				{0, 0, 1},
				{0, 0, -1}
		};
		for (int i = 0; i < offsets.length; i++) {
			Block candidate = block.getRelative(offsets[i][0], offsets[i][1], offsets[i][2]);
			if (!isTrackableFuelType(candidate.getTypeId()))
				continue;
			FireOrigin origin = getPlacedFuel(candidate.getLocation());
			if (origin != null)
				return origin;
		}
		return null;
	}

	public static synchronized void propagateFromBlock(Block source, Block destination) {
		if (source == null || destination == null)
			return;
		FireOrigin origin = get(source.getLocation());
		if (origin != null)
			put(destination.getLocation(), origin);
	}

	public static synchronized void propagateToLocation(FireOrigin origin, Location location) {
		if (origin == null || location == null || location.getWorld() == null)
			return;
		put(location, origin);
	}

	public static synchronized FireOrigin resolveForBurn(Block block) {
		if (block == null)
			return null;

		// The burning block is usually adjacent to the fire source.
		int[][] offsets = new int[][]{
				{0, 0, 0},
				{1, 0, 0},
				{-1, 0, 0},
				{0, 1, 0},
				{0, -1, 0},
				{0, 0, 1},
				{0, 0, -1}
		};

		for (int i = 0; i < offsets.length; i++) {
			Block candidate = block.getRelative(offsets[i][0], offsets[i][1], offsets[i][2]);
			FireOrigin origin = get(candidate.getLocation());
			if (origin != null)
				return origin;
		}
		return null;
	}

	public static synchronized boolean hasOrigin(Location location) {
		if (location == null || location.getWorld() == null)
			return false;
		return get(location) != null;
	}

	public static synchronized void clear(Location loc) {
		if (loc == null || loc.getWorld() == null)
			return;
		String key = key(loc);
		origins.remove(key);
		fireLogStamps.remove(key);
	}

	public static String formatOriginData(FireOrigin origin) {
		if (origin == null)
			return "";
		return "origin " + origin.world + ":" + origin.x + "," + origin.y + "," + origin.z;
	}

	public static synchronized boolean markFireLogged(Location location) {
		if (location == null || location.getWorld() == null)
			return false;
		pruneFireLogStamps();
		String key = key(location);
		long now = System.currentTimeMillis();
		Long previous = fireLogStamps.get(key);
		if (previous != null && now - previous.longValue() <= FIRE_LOG_DEDUP_MS)
			return false;
		fireLogStamps.put(key, Long.valueOf(now));
		return true;
	}

	private static void pruneFireLogStamps() {
		long now = System.currentTimeMillis();
		Map<String, Long> snapshot = new HashMap<String, Long>(fireLogStamps);
		for (Map.Entry<String, Long> entry : snapshot.entrySet()) {
			if (now - entry.getValue().longValue() > MAX_AGE_MS)
				fireLogStamps.remove(entry.getKey());
		}
	}

	private static FireOrigin get(Location loc) {
		if (loc == null || loc.getWorld() == null)
			return null;
		FireOrigin origin = origins.get(key(loc));
		if (origin == null)
			return null;
		if ((System.currentTimeMillis() - origin.createdAt) > MAX_AGE_MS) {
			origins.remove(key(loc));
			return null;
		}
		return origin;
	}

	private static FireOrigin getPlacedFuel(Location loc) {
		if (loc == null || loc.getWorld() == null)
			return null;
		FireOrigin origin = placedFuel.get(key(loc));
		if (origin == null)
			return null;
		if ((System.currentTimeMillis() - origin.createdAt) > MAX_FUEL_AGE_MS) {
			placedFuel.remove(key(loc));
			return null;
		}
		return origin;
	}

	private static void put(Location loc, FireOrigin origin) {
		origins.put(key(loc), origin);
	}

	private static String key(Location loc) {
		return loc.getWorld().getName() + ":" + loc.getBlockX() + ":" + loc.getBlockY() + ":" + loc.getBlockZ();
	}

	private static boolean isTrackableFuelType(int typeId) {
		switch (typeId) {
		case 5:  // WOOD
		case 17: // LOG
		case 18: // LEAVES
		case 31: // LONG_GRASS
		case 35: // WOOL
		case 46: // TNT
		case 47: // BOOKSHELF
		case 53: // WOOD_STAIRS
		case 85: // FENCE
			return true;
		default:
			return false;
		}
	}

	public static final class FireOrigin {
		private final String player;
		private final String world;
		private final int x;
		private final int y;
		private final int z;
		private final long createdAt;

		private FireOrigin(String player, String world, int x, int y, int z) {
			this.player = player;
			this.world = world;
			this.x = x;
			this.y = y;
			this.z = z;
			this.createdAt = System.currentTimeMillis();
		}

		public String getPlayer() {
			return player;
		}
	}
}
