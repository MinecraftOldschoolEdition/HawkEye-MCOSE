package uk.co.oliwali.HawkEye.listeners;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockIgniteEvent.IgniteCause;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.block.LeavesDecayEvent;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.material.MaterialData;

import uk.co.oliwali.HawkEye.DataType;
import uk.co.oliwali.HawkEye.HawkEvent;
import uk.co.oliwali.HawkEye.HawkEye;
import uk.co.oliwali.HawkEye.database.DataManager;
import uk.co.oliwali.HawkEye.entry.BlockChangeEntry;
import uk.co.oliwali.HawkEye.entry.BlockEntry;
import uk.co.oliwali.HawkEye.entry.SignEntry;
import uk.co.oliwali.HawkEye.entry.SimpleRollbackEntry;
import uk.co.oliwali.HawkEye.util.FireOriginTracker;
import uk.co.oliwali.HawkEye.util.FireOriginTracker.FireOrigin;
import uk.co.oliwali.HawkEye.util.FluidOriginTracker;
import uk.co.oliwali.HawkEye.util.FluidOriginTracker.FluidOrigin;
import uk.co.oliwali.HawkEye.util.GrowthOriginTracker;

/**
 * Block listener class for HawkEye
 * @author oliverw92
 */
public class MonitorBlockListener extends HawkEyeListener {

	private static final long GROWTH_MONITOR_INTERVAL_TICKS = 100L;
	private static final long GROWTH_MONITOR_MAX_AGE_MS = 7L * 24L * 60L * 60L * 1000L;
	private static final int GROWTH_EVENTS_COMPLETE_THRESHOLD = 4;
	private static final int TREE_FALLBACK_RADIUS = 8;
	private static final int TREE_FALLBACK_HEIGHT = 32;
	private static final int MUSHROOM_FALLBACK_RADIUS = 6;
	private static final int MUSHROOM_FALLBACK_HEIGHT = 16;

	private final Map<String, PendingGrowthMonitor> pendingGrowthMonitors = new HashMap<String, PendingGrowthMonitor>();
	private boolean growthMonitorStarted = false;

	public MonitorBlockListener(HawkEye HawkEye) {
		super(HawkEye);
	}

	@HawkEvent(dataType = DataType.BLOCK_BREAK)
	public void onBlockBreak(BlockBreakEvent event) {
		Block block = event.getBlock();
		this.pendingGrowthMonitors.remove(coordKey(block.getLocation()));
		FireOriginTracker.clearPlacedFuel(block.getLocation());
		FluidOriginTracker.clear(block.getLocation());
		GrowthOriginTracker.clear(block.getLocation());
		if (block.getType() == Material.WALL_SIGN || block.getType() == Material.SIGN_POST)
			DataManager.addEntry(new SignEntry(event.getPlayer(), DataType.SIGN_BREAK, event.getBlock()));
		else
			DataManager.addEntry(new BlockEntry(event.getPlayer(), DataType.BLOCK_BREAK, block));
	}

	@HawkEvent(dataType = DataType.BLOCK_PLACE)
	public void onBlockPlace(BlockPlaceEvent event) {
		Block block = event.getBlock();
		FireOriginTracker.recordPlacedFuel(event.getPlayer().getName(), block);
		FluidOriginTracker.clear(block.getLocation());
		GrowthOriginTracker.recordPlacement(event.getPlayer().getName(), block);
		trackPendingGrowth(event.getPlayer().getName(), block);
		if (block.getType() == Material.WALL_SIGN || block.getType() == Material.SIGN_POST) return;
		DataManager.addEntry(new BlockChangeEntry(event.getPlayer(), DataType.BLOCK_PLACE, block.getLocation(), event.getBlockReplacedState(), block.getState()));
	}

	@HawkEvent(dataType = DataType.SIGN_PLACE)
	public void onSignChange(SignChangeEvent event) {
		DataManager.addEntry(new SignEntry(event.getPlayer(), DataType.SIGN_PLACE, event.getBlock(), event.getLines()));
	}

	@HawkEvent(dataType = DataType.BLOCK_FORM)
	public void onBlockForm(BlockFormEvent event) {
		DataManager.addEntry(new BlockChangeEntry("Environment", DataType.BLOCK_FORM, event.getBlock().getLocation(), event.getBlock().getState(), event.getNewState()));
	}

	@HawkEvent(dataType = DataType.BLOCK_FADE)
	public void onBlockFade(BlockFadeEvent event) {
		if (event.getBlock().getType() == Material.FIRE)
			FireOriginTracker.clear(event.getBlock().getLocation());
		FluidOriginTracker.clear(event.getBlock().getLocation());
		GrowthOriginTracker.clear(event.getBlock().getLocation());
		DataManager.addEntry(new BlockChangeEntry("Environment", DataType.BLOCK_FADE, event.getBlock().getLocation(), event.getBlock().getState(), event.getNewState()));
	}

	@HawkEvent(dataType = DataType.BLOCK_BURN)
	public void onBlockBurn(BlockBurnEvent event) {
		FireOrigin origin = FireOriginTracker.resolveForBurn(event.getBlock());
		if (origin == null) {
			origin = FireOriginTracker.resolvePlacedFuelNear(event.getBlock());
			if (origin != null)
				FireOriginTracker.markInitialFromOrigin(origin, event.getBlock().getLocation());
		}
		if (origin != null)
			FireOriginTracker.propagateToLocation(origin, event.getBlock().getLocation());
		if (origin != null)
			propagateOriginToNearbyFire(origin, event.getBlock());
		if (event.getBlock().getType() != Material.TNT)
			FireOriginTracker.clearPlacedFuel(event.getBlock().getLocation());
		GrowthOriginTracker.clear(event.getBlock().getLocation());
		String player = origin == null ? FireOriginTracker.resolveFuelOwner(event.getBlock()) : origin.getPlayer();
		if (player == null)
			player = isAdjacentToLava(event.getBlock()) ? "Lava" : "Fire";
		DataManager.addEntry(new BlockEntry(player, DataType.BLOCK_BURN, event.getBlock()));
	}

	@HawkEvent(dataType = {DataType.FLINT_AND_STEEL, DataType.BLOCK_BURN})
	public void onBlockIgnite(BlockIgniteEvent event) {
		if (event.getCause() == IgniteCause.FLINT_AND_STEEL && event.getPlayer() != null)
			FireOriginTracker.markInitial(event.getPlayer().getName(), event.getBlock().getLocation());
		else if (event.getCause() == IgniteCause.LAVA) {
			FireOrigin fuelOrigin = FireOriginTracker.resolvePlacedFuelNear(event.getBlock());
			if (fuelOrigin != null) {
				FireOriginTracker.markInitialFromOrigin(fuelOrigin, event.getBlock().getLocation());
				if (FireOriginTracker.markFireLogged(event.getBlock().getLocation()))
					DataManager.addEntry(new SimpleRollbackEntry(fuelOrigin.getPlayer(), DataType.FLINT_AND_STEEL, event.getBlock().getLocation(), FireOriginTracker.formatOriginData(fuelOrigin) + " cause:lava"));
			}
		}
		else if (event.getCause() == IgniteCause.SPREAD) {
			FireOrigin spreadOrigin = FireOriginTracker.resolveForBurn(event.getBlock());
			if (spreadOrigin == null)
				spreadOrigin = FireOriginTracker.resolvePlacedFuelNear(event.getBlock());
			if (spreadOrigin != null) {
				FireOriginTracker.markInitialFromOrigin(spreadOrigin, event.getBlock().getLocation());
				if (FireOriginTracker.markFireLogged(event.getBlock().getLocation()))
					DataManager.addEntry(new SimpleRollbackEntry(spreadOrigin.getPlayer(), DataType.FLINT_AND_STEEL, event.getBlock().getLocation(), FireOriginTracker.formatOriginData(spreadOrigin) + " cause:spread"));
			}
		}
	}

	@HawkEvent(dataType = {DataType.FLINT_AND_STEEL, DataType.BLOCK_BURN})
	public void onBlockSpread(BlockSpreadEvent event) {
		if (event.getNewState().getType() != Material.FIRE)
			return;
		if (!FireOriginTracker.hasOrigin(event.getBlock().getLocation()))
			FireOriginTracker.propagateFromBlock(event.getSource(), event.getBlock());
		FireOrigin origin = FireOriginTracker.resolveForBurn(event.getBlock());
		if (origin == null)
			origin = FireOriginTracker.resolvePlacedFuelNear(event.getBlock());
		if (origin == null)
			return;
		FireOriginTracker.markInitialFromOrigin(origin, event.getBlock().getLocation());
		if (!FireOriginTracker.markFireLogged(event.getBlock().getLocation()))
			return;
		DataManager.addEntry(new SimpleRollbackEntry(origin.getPlayer(), DataType.FLINT_AND_STEEL, event.getBlock().getLocation(), FireOriginTracker.formatOriginData(origin) + " cause:spread"));
	}

	@HawkEvent(dataType = {DataType.TREE_GROW, DataType.MUSHROOM_GROW})
	public void onGrowthSpread(BlockSpreadEvent event) {
		Block source = event.getSource();
		BlockState newState = event.getNewState();
		if (source == null || newState == null)
			return;

		String actor = null;
		DataType type = null;

		actor = GrowthOriginTracker.resolveTreeOwner(source.getLocation());
		if (actor == null)
			actor = GrowthOriginTracker.resolveTreeOwnerNear(source.getLocation());
		if (actor == null)
			actor = GrowthOriginTracker.resolveTreeOwnerNear(event.getBlock().getLocation());
		if (actor != null) {
			type = DataType.TREE_GROW;
		} else {
			actor = GrowthOriginTracker.resolveMushroomOwner(source.getLocation());
			if (actor == null)
				actor = GrowthOriginTracker.resolveMushroomOwnerNear(source.getLocation());
			if (actor == null)
				actor = GrowthOriginTracker.resolveMushroomOwnerNear(event.getBlock().getLocation());
			if (actor != null)
				type = DataType.MUSHROOM_GROW;
		}

		if (actor == null || type == null)
			return;

		Location location = event.getBlock().getLocation();
		DataManager.addEntry(new BlockChangeEntry(actor, type, location, event.getBlock().getState(), newState));
		GrowthOriginTracker.markGrowthEvent(source.getLocation());
		if (type == DataType.TREE_GROW)
			GrowthOriginTracker.propagateTreeOwner(source.getLocation(), location);
		else if (type == DataType.MUSHROOM_GROW)
			GrowthOriginTracker.propagateMushroomOwner(source.getLocation(), location);
		FireOriginTracker.recordPlacedFuel(actor, location, newState.getTypeId());
	}

	private boolean isAdjacentToLava(Block block) {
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
			int typeId = relative.getTypeId();
			if (typeId == 10 || typeId == 11)
				return true;
		}
		return false;
	}

	private void propagateOriginToNearbyFire(FireOrigin origin, Block block) {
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
			Block relative = block.getRelative(offsets[i][0], offsets[i][1], offsets[i][2]);
			if (relative.getType() != Material.FIRE)
				continue;
			FireOriginTracker.markInitialFromOrigin(origin, relative.getLocation());
		}
	}

	private void trackPendingGrowth(String actor, Block block) {
		DataType type = getGrowthTypeForSeed(block);
		if (type == null)
			return;
		PendingGrowthMonitor monitor = capturePendingGrowth(actor, block.getLocation(), type);
		if (monitor == null)
			return;
		this.pendingGrowthMonitors.put(coordKey(block.getLocation()), monitor);
		ensureGrowthMonitorTask();
	}

	private DataType getGrowthTypeForSeed(Block block) {
		if (block == null)
			return null;
		int typeId = block.getTypeId();
		if (typeId == 6)
			return DataType.TREE_GROW;
		if (typeId == 39 || typeId == 40)
			return DataType.MUSHROOM_GROW;
		return null;
	}

	private PendingGrowthMonitor capturePendingGrowth(String actor, Location source, DataType type) {
		if (source == null || source.getWorld() == null || actor == null || type == null)
			return null;
		int radius = type == DataType.TREE_GROW ? TREE_FALLBACK_RADIUS : MUSHROOM_FALLBACK_RADIUS;
		int height = type == DataType.TREE_GROW ? TREE_FALLBACK_HEIGHT : MUSHROOM_FALLBACK_HEIGHT;
		int minX = source.getBlockX() - radius;
		int maxX = source.getBlockX() + radius;
		int minZ = source.getBlockZ() - radius;
		int maxZ = source.getBlockZ() + radius;
		int minY = Math.max(0, source.getBlockY() - 1);
		int maxY = Math.min(source.getWorld().getMaxHeight() - 1, source.getBlockY() + height);
		Map<String, String> blocks = new HashMap<String, String>();
		for (int x = minX; x <= maxX; x++) {
			for (int y = minY; y <= maxY; y++) {
				for (int z = minZ; z <= maxZ; z++) {
					blocks.put(coordKey(x, y, z), uk.co.oliwali.HawkEye.util.BlockUtil.getBlockString(source.getWorld().getBlockAt(x, y, z)));
				}
			}
		}
		return new PendingGrowthMonitor(source, actor, type, minX, maxX, minY, maxY, minZ, maxZ, blocks);
	}

	private void ensureGrowthMonitorTask() {
		if (this.growthMonitorStarted)
			return;
		this.growthMonitorStarted = true;
		HawkEye.server.getScheduler().scheduleSyncRepeatingTask(plugin, new Runnable() {
			public void run() {
				pollPendingGrowthMonitors();
			}
		}, GROWTH_MONITOR_INTERVAL_TICKS, GROWTH_MONITOR_INTERVAL_TICKS);
	}

	private void pollPendingGrowthMonitors() {
		if (this.pendingGrowthMonitors.isEmpty())
			return;
		long now = System.currentTimeMillis();
		Iterator<Map.Entry<String, PendingGrowthMonitor>> iterator = this.pendingGrowthMonitors.entrySet().iterator();
		while (iterator.hasNext()) {
			Map.Entry<String, PendingGrowthMonitor> entry = iterator.next();
			PendingGrowthMonitor monitor = entry.getValue();
			if (monitor == null || monitor.source == null || monitor.source.getWorld() == null) {
				iterator.remove();
				continue;
			}
			if (now - monitor.createdAt > GROWTH_MONITOR_MAX_AGE_MS) {
				iterator.remove();
				continue;
			}
			Block sourceBlock = monitor.source.getWorld().getBlockAt(monitor.source);
			int sourceTypeId = sourceBlock.getTypeId();
			if (sourceTypeId == 6 || sourceTypeId == 39 || sourceTypeId == 40)
				continue;

			int observedGrowthEntries = GrowthOriginTracker.consumeRecentGrowthEventCount(monitor.source);
			if (monitor.type == DataType.MUSHROOM_GROW || observedGrowthEntries < GROWTH_EVENTS_COMPLETE_THRESHOLD) {
				logGrowthFallback(monitor);
			}
			iterator.remove();
		}
	}

	private void logGrowthFallback(PendingGrowthMonitor monitor) {
		for (int x = monitor.minX; x <= monitor.maxX; x++) {
			for (int y = monitor.minY; y <= monitor.maxY; y++) {
				for (int z = monitor.minZ; z <= monitor.maxZ; z++) {
					String key = coordKey(x, y, z);
					String oldData = monitor.blocks.get(key);
					if (oldData == null)
						continue;
					Block block = monitor.source.getWorld().getBlockAt(x, y, z);
					String newData = uk.co.oliwali.HawkEye.util.BlockUtil.getBlockString(block);
					if (oldData.equals(newData))
						continue;
					if (!isGrowthChangeRelevant(monitor.type, oldData, newData))
						continue;
					Location location = block.getLocation();
					DataManager.addEntry(new BlockChangeEntry(monitor.actor, monitor.type, location, oldData, newData));
					if (monitor.type == DataType.TREE_GROW)
						GrowthOriginTracker.propagateTreeOwner(monitor.source, location);
					else if (monitor.type == DataType.MUSHROOM_GROW)
						GrowthOriginTracker.propagateMushroomOwner(monitor.source, location);
				}
			}
		}
	}

	private boolean isGrowthChangeRelevant(DataType type, String oldData, String newData) {
		int oldType = uk.co.oliwali.HawkEye.util.BlockUtil.getIdFromString(oldData);
		int newType = uk.co.oliwali.HawkEye.util.BlockUtil.getIdFromString(newData);
		if (type == DataType.TREE_GROW)
			return oldType == 17 || oldType == 18 || oldType == 3 || newType == 17 || newType == 18 || newType == 3;
		if (type == DataType.MUSHROOM_GROW)
			return oldType == 39 || oldType == 40 || oldType == 99 || oldType == 100 || oldType == 3 || oldType == 110
					|| newType == 39 || newType == 40 || newType == 99 || newType == 100 || newType == 3 || newType == 110;
		return false;
	}

	private String coordKey(Location location) {
		if (location == null || location.getWorld() == null)
			return "null:0:0:0";
		return location.getWorld().getName() + ":" + location.getBlockX() + ":" + location.getBlockY() + ":" + location.getBlockZ();
	}

	private String coordKey(int x, int y, int z) {
		return x + ":" + y + ":" + z;
	}

	private static final class PendingGrowthMonitor {
		private final Location source;
		private final String actor;
		private final DataType type;
		private final int minX;
		private final int maxX;
		private final int minY;
		private final int maxY;
		private final int minZ;
		private final int maxZ;
		private final Map<String, String> blocks;
		private final long createdAt;

		private PendingGrowthMonitor(Location source, String actor, DataType type, int minX, int maxX, int minY, int maxY, int minZ, int maxZ, Map<String, String> blocks) {
			this.source = source;
			this.actor = actor;
			this.type = type;
			this.minX = minX;
			this.maxX = maxX;
			this.minY = minY;
			this.maxY = maxY;
			this.minZ = minZ;
			this.maxZ = maxZ;
			this.blocks = blocks;
			this.createdAt = System.currentTimeMillis();
		}
	}

	@HawkEvent(dataType = DataType.LEAF_DECAY)
	public void onLeavesDecay(LeavesDecayEvent event) {
		DataManager.addEntry(new SimpleRollbackEntry("Environment", DataType.LEAF_DECAY, event.getBlock().getLocation(), ""));
	}

	@HawkEvent(dataType = {DataType.LAVA_FLOW, DataType.WATER_FLOW})
	public void onBlockFromTo(BlockFromToEvent event) {
		List<Integer> fluidBlocks = Arrays.asList(0, 27, 28, 31, 32, 37, 38, 39, 40, 50, 51, 55, 59, 66, 69, 70, 75, 76, 78, 93, 94);

		//Only interested in liquids flowing
		if (!event.getBlock().isLiquid()) return;

		Location loc = event.getToBlock().getLocation();
		BlockState from = event.getBlock().getState();
		BlockState to = event.getToBlock().getState();
		MaterialData data = from.getData();
		DataType flowType = (from.getTypeId() == 10 || from.getTypeId() == 11) ? DataType.LAVA_FLOW : DataType.WATER_FLOW;
		FluidOrigin origin = FluidOriginTracker.resolveForFlow(event.getBlock(), event.getToBlock(), flowType);
		String actor = origin == null ? "Environment" : origin.getPlayer();

		//Lava
		if (from.getTypeId() == 10 || from.getTypeId() == 11) {

			//Flowing into a normal block
			if (fluidBlocks.contains(to.getTypeId())) {
				data.setData((byte)(from.getRawData() + 1));
				from.setData(data);
			}

			//Flowing into water
			else if (to.getTypeId() == 8 || to.getTypeId() == 9) {
				from.setTypeId(event.getFace() == BlockFace.DOWN?10:4);
				data.setData((byte)0);
				from.setData(data);
			}
			DataManager.addEntry(new BlockChangeEntry(actor, DataType.LAVA_FLOW, loc, to, from));
			if (origin != null && (from.getTypeId() == 10 || from.getTypeId() == 11))
				FluidOriginTracker.propagate(origin, loc);

		}

		//Water
		else if (from.getTypeId() == 8 || from.getTypeId() == 9) {

			//Normal block
			if (fluidBlocks.contains(to.getTypeId())) {
				data.setData((byte)(from.getRawData() + 1));
				from.setData(data);
				DataManager.addEntry(new BlockChangeEntry(actor, DataType.WATER_FLOW, loc, to, from));
				if (origin != null)
					FluidOriginTracker.propagate(origin, loc);
			}

			//If we are flowing over lava, cobble or obsidian will form
			BlockState lower = event.getToBlock().getRelative(BlockFace.DOWN).getState();
			if (lower.getTypeId() == 10 || lower.getTypeId() == 11) {
				from.setTypeId(lower.getData().getData() == 0?49:4);
				loc.setY(loc.getY() - 1);
				DataManager.addEntry(new BlockChangeEntry(actor, DataType.WATER_FLOW, loc, lower, from));
			}

		}

	}

}
