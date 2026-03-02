package uk.co.oliwali.HawkEye.util;

import java.util.HashMap;
import java.util.Map;

import org.bukkit.Location;
import org.bukkit.block.Block;

import uk.co.oliwali.HawkEye.DataType;

/**
 * Tracks player-attributed fluid sources so flow chains can retain ownership.
 */
public final class FluidOriginTracker {

	private static final Map<String, FluidOrigin> origins = new HashMap<String, FluidOrigin>();
	private static final long MAX_AGE_MS = 30L * 60L * 1000L;

	private FluidOriginTracker() { }

	public static synchronized void recordPlayerSource(String player, Location sourceLoc, DataType flowType) {
		if (player == null || sourceLoc == null || sourceLoc.getWorld() == null)
			return;
		if (!isFluidFlowType(flowType))
			return;
		origins.put(key(sourceLoc), new FluidOrigin(player, flowType, sourceLoc.getWorld().getName(), sourceLoc.getBlockX(), sourceLoc.getBlockY(), sourceLoc.getBlockZ()));
	}

	public static synchronized FluidOrigin resolveForFlow(Block fromBlock, DataType flowType) {
		return resolveForFlow(fromBlock, null, flowType);
	}

	public static synchronized FluidOrigin resolveForFlow(Block fromBlock, Block toBlock, DataType flowType) {
		if (fromBlock == null || flowType == null)
			return null;
		FluidOrigin origin = get(fromBlock.getLocation(), flowType);
		if (origin != null)
			return origin;

		origin = resolveAdjacent(fromBlock, flowType);
		if (origin != null)
			return origin;

		if (toBlock != null) {
			origin = get(toBlock.getLocation(), flowType);
			if (origin != null)
				return origin;
			origin = resolveAdjacent(toBlock, flowType);
		}
		return origin;
	}

	public static synchronized void propagate(FluidOrigin origin, Location location) {
		if (origin == null || location == null || location.getWorld() == null)
			return;
		origins.put(key(location), new FluidOrigin(origin.player, origin.type, origin.sourceWorld, origin.sourceX, origin.sourceY, origin.sourceZ));
	}

	public static synchronized void clear(Location location) {
		if (location == null || location.getWorld() == null)
			return;
		origins.remove(key(location));
	}

	private static FluidOrigin resolveAdjacent(Block block, DataType flowType) {
		int[][] offsets = new int[][]{
				{1, 0, 0},
				{-1, 0, 0},
				{0, 1, 0},
				{0, -1, 0},
				{0, 0, 1},
				{0, 0, -1}
		};
		for (int i = 0; i < offsets.length; i++) {
			Block relative = block.getRelative(offsets[i][0], offsets[i][1], offsets[i][2]);
			FluidOrigin origin = get(relative.getLocation(), flowType);
			if (origin != null)
				return origin;
		}
		return null;
	}

	private static FluidOrigin get(Location location, DataType flowType) {
		if (location == null || location.getWorld() == null)
			return null;
		FluidOrigin origin = origins.get(key(location));
		if (origin == null)
			return null;
		if ((System.currentTimeMillis() - origin.createdAt) > MAX_AGE_MS) {
			origins.remove(key(location));
			return null;
		}
		if (origin.type != flowType)
			return null;
		return origin;
	}

	private static boolean isFluidFlowType(DataType type) {
		return type == DataType.LAVA_FLOW || type == DataType.WATER_FLOW;
	}

	private static String key(Location location) {
		return location.getWorld().getName() + ":" + location.getBlockX() + ":" + location.getBlockY() + ":" + location.getBlockZ();
	}

	public static final class FluidOrigin {
		private final String player;
		private final DataType type;
		private final String sourceWorld;
		private final int sourceX;
		private final int sourceY;
		private final int sourceZ;
		private final long createdAt;

		private FluidOrigin(String player, DataType type, String sourceWorld, int sourceX, int sourceY, int sourceZ) {
			this.player = player;
			this.type = type;
			this.sourceWorld = sourceWorld;
			this.sourceX = sourceX;
			this.sourceY = sourceY;
			this.sourceZ = sourceZ;
			this.createdAt = System.currentTimeMillis();
		}

		public String getPlayer() {
			return player;
		}
	}
}
