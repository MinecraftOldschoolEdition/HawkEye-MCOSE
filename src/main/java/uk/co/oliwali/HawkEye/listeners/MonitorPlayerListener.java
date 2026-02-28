package uk.co.oliwali.HawkEye.listeners;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.server.Packet101CloseWindow;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerChatEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerPickupItemEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.packet.PacketReceivedEvent;
import org.bukkit.inventory.ItemStack;

import uk.co.oliwali.HawkEye.DataType;
import uk.co.oliwali.HawkEye.HawkEvent;
import uk.co.oliwali.HawkEye.HawkEye;
import uk.co.oliwali.HawkEye.database.DataManager;
import uk.co.oliwali.HawkEye.entry.BlockChangeEntry;
import uk.co.oliwali.HawkEye.entry.DataEntry;
import uk.co.oliwali.HawkEye.entry.SimpleRollbackEntry;
import uk.co.oliwali.HawkEye.util.BlockUtil;
import uk.co.oliwali.HawkEye.util.Config;
import uk.co.oliwali.HawkEye.util.GrowthOriginTracker;
import uk.co.oliwali.HawkEye.util.Util;

/**
 * Player listener class for HawkEye
 * @author oliverw92
 */
public class MonitorPlayerListener extends HawkEyeListener {

	private static final int GROWTH_FALLBACK_DELAY_TICKS = 4;
	private static final int GROWTH_EVENTS_COMPLETE_THRESHOLD = 4;
	private static final int TREE_FALLBACK_RADIUS = 8;
	private static final int TREE_FALLBACK_HEIGHT = 32;
	private static final int MUSHROOM_FALLBACK_RADIUS = 6;
	private static final int MUSHROOM_FALLBACK_HEIGHT = 16;

	public MonitorPlayerListener(HawkEye HawkEye) {
		super(HawkEye);
	}

	@HawkEvent(dataType = DataType.CHAT)
	public void onPlayerChat(PlayerChatEvent event) {
		Player player = event.getPlayer();
		//Check for inventory close
		HawkEye.containerManager.checkInventoryClose(event.getPlayer());
		DataManager.addEntry(new DataEntry(player, DataType.CHAT, player.getLocation(), event.getMessage()));
	}

	@HawkEvent(dataType = DataType.COMMAND)
	public void onPlayerCommandPreprocess(PlayerCommandPreprocessEvent event) {
		Player player = event.getPlayer();
		//Check for inventory close
		HawkEye.containerManager.checkInventoryClose(player);
		//Check command filter
		if (Config.CommandFilter.contains(event.getMessage().split(" ")[0])) return;
		DataManager.addEntry(new DataEntry(player, DataType.COMMAND, player.getLocation(), event.getMessage()));
	}

	@HawkEvent(dataType = DataType.JOIN)
	public void onPlayerJoin(PlayerJoinEvent event) {
		Player player = event.getPlayer();
		Location loc  = player.getLocation();
		DataManager.addEntry(new DataEntry(player, DataType.JOIN, loc, Config.LogIpAddresses?player.getAddress().getAddress().getHostAddress().toString():""));
	}

	@HawkEvent(dataType = DataType.QUIT)
	public void onPlayerQuit(PlayerQuitEvent event) {
		Player player = event.getPlayer();
		Location loc  = player.getLocation();

		//Check for inventory close
		HawkEye.containerManager.checkInventoryClose(player);

		//Hackish workaround for random NPE given off by the address system
		String ip = "";
		try {
			ip = player.getAddress().getAddress().getHostAddress().toString();
		} catch (Exception e) { }

		DataManager.addEntry(new DataEntry(player, DataType.QUIT, loc, Config.LogIpAddresses?ip:""));
	}

	@HawkEvent(dataType = DataType.TELEPORT)
	public void onPlayerTeleport(PlayerTeleportEvent event) {
		//Check for inventory close
		HawkEye.containerManager.checkInventoryClose(event.getPlayer());
		Location from = event.getFrom();
		Location to   = event.getTo();
		if (Util.distance(from, to) > 5)
			DataManager.addEntry(new DataEntry(event.getPlayer(), DataType.TELEPORT, from, to.getWorld().getName() + ": " + to.getX() + ", " + to.getY() + ", " + to.getZ()));
	}

	@HawkEvent(dataType = DataType.CONTAINER_TRANSACTION)
	public void onPacketReceived(PacketReceivedEvent event) {
		if (event.getPlayer() == null)
			return;
		if (event.isCancelled())
			return;
		if (event.getPacket() instanceof Packet101CloseWindow)
			HawkEye.containerManager.checkInventoryClose(event.getPlayer());
	}

	/**
	 * Handles several actions:
	 * OPEN_CHEST, DOOR_INTERACT, LEVER, STONE_BUTTON, FLINT_AND_STEEL, LAVA_BUCKET, WATER_BUCKET
	 */
	@HawkEvent(dataType = {DataType.OPEN_CONTAINER, DataType.DOOR_INTERACT, DataType.LEVER, DataType.STONE_BUTTON, DataType.LAVA_BUCKET, DataType.WATER_BUCKET, DataType.TREE_GROW, DataType.MUSHROOM_GROW})
	public void onPlayerInteract(PlayerInteractEvent event) {
		Player player = event.getPlayer();
		Block block = event.getClickedBlock();

		//Check for inventory close
		HawkEye.containerManager.checkInventoryClose(player);

		if (block != null) {

			Location loc = block.getLocation();
			Material blockType = block.getType();

			if (blockType == Material.FURNACE || blockType == Material.DISPENSER || blockType == Material.CHEST) {
				if (event.getAction() == Action.RIGHT_CLICK_BLOCK) {
					//Call container manager for inventory open
					HawkEye.containerManager.checkInventoryOpen(player, block);
					DataManager.addEntry(new DataEntry(player, DataType.OPEN_CONTAINER, loc, Integer.toString(block.getTypeId())));
				}
			}
			else if (blockType == Material.WOODEN_DOOR || blockType == Material.TRAP_DOOR) {
				DataManager.addEntry(new DataEntry(player, DataType.DOOR_INTERACT, loc, ""));
			}
			else if (blockType == Material.LEVER) {
				DataManager.addEntry(new DataEntry(player, DataType.LEVER, loc, ""));
			}
			else if (blockType == Material.STONE_BUTTON) {
				DataManager.addEntry(new DataEntry(player, DataType.STONE_BUTTON, loc, ""));
			}

			if (event.getAction() == Action.RIGHT_CLICK_BLOCK) {
				loc = block.getRelative(event.getBlockFace()).getLocation();
				ItemStack inHand = player.getItemInHand();
				Material inHandType = inHand == null ? null : inHand.getType();
				if (inHandType == Material.FLINT_AND_STEEL) {
					DataManager.addEntry(new SimpleRollbackEntry(player, DataType.FLINT_AND_STEEL, loc, "origin " + loc.getWorld().getName() + ":" + loc.getBlockX() + "," + loc.getBlockY() + "," + loc.getBlockZ()));
				}
				else if (inHandType == Material.LAVA_BUCKET) {
					DataManager.addEntry(new SimpleRollbackEntry(player, DataType.LAVA_BUCKET, loc, ""));
				}
				else if (inHandType == Material.WATER_BUCKET) {
					DataManager.addEntry(new SimpleRollbackEntry(player, DataType.WATER_BUCKET, loc, ""));
				}
				else if (inHandType == Material.INK_SACK && inHand != null && inHand.getDurability() == 15) {
					captureBonemealGrowth(player, block);
				}
			}

		}

	}

	private void captureBonemealGrowth(final Player player, final Block clickedBlock) {
		final DataType growthType = resolveGrowthType(clickedBlock);
		if (growthType == null)
			return;

		final GrowthSnapshot snapshot = captureGrowthSnapshot(clickedBlock, growthType);
		final String actor = resolveGrowthActor(player, clickedBlock, growthType);

		HawkEye.server.getScheduler().scheduleSyncDelayedTask(plugin, new Runnable() {
			public void run() {
				applyGrowthFallback(actor, snapshot);
			}
		}, GROWTH_FALLBACK_DELAY_TICKS);
	}

	private DataType resolveGrowthType(Block block) {
		if (block == null)
			return null;
		int typeId = block.getTypeId();
		if (typeId == 6)
			return DataType.TREE_GROW;
		if (typeId == 39 || typeId == 40)
			return DataType.MUSHROOM_GROW;
		return null;
	}

	private String resolveGrowthActor(Player player, Block clickedBlock, DataType type) {
		String owner;
		if (type == DataType.TREE_GROW) {
			owner = GrowthOriginTracker.resolveTreeOwner(clickedBlock.getLocation());
			if (owner == null)
				owner = GrowthOriginTracker.resolveTreeOwnerNear(clickedBlock.getLocation());
		} else {
			owner = GrowthOriginTracker.resolveMushroomOwner(clickedBlock.getLocation());
			if (owner == null)
				owner = GrowthOriginTracker.resolveMushroomOwnerNear(clickedBlock.getLocation());
		}
		return owner == null ? player.getName() : owner;
	}

	private GrowthSnapshot captureGrowthSnapshot(Block sourceBlock, DataType growthType) {
		Location source = sourceBlock.getLocation();
		World world = source.getWorld();
		if (world == null)
			return null;

		int radius = growthType == DataType.TREE_GROW ? TREE_FALLBACK_RADIUS : MUSHROOM_FALLBACK_RADIUS;
		int height = growthType == DataType.TREE_GROW ? TREE_FALLBACK_HEIGHT : MUSHROOM_FALLBACK_HEIGHT;
		int minX = source.getBlockX() - radius;
		int maxX = source.getBlockX() + radius;
		int minZ = source.getBlockZ() - radius;
		int maxZ = source.getBlockZ() + radius;
		int minY = Math.max(0, source.getBlockY() - 1);
		int maxY = Math.min(world.getMaxHeight() - 1, source.getBlockY() + height);

		Map<String, String> blocks = new HashMap<String, String>();
		for (int x = minX; x <= maxX; x++) {
			for (int y = minY; y <= maxY; y++) {
				for (int z = minZ; z <= maxZ; z++) {
					blocks.put(coordKey(x, y, z), BlockUtil.getBlockString(world.getBlockAt(x, y, z)));
				}
			}
		}
		return new GrowthSnapshot(source, growthType, minX, maxX, minY, maxY, minZ, maxZ, blocks);
	}

	private void applyGrowthFallback(String actor, GrowthSnapshot snapshot) {
		if (snapshot == null)
			return;
		World world = snapshot.source.getWorld();
		if (world == null)
			return;

		int observedGrowthEntries = GrowthOriginTracker.consumeRecentGrowthEventCount(snapshot.source);
		if (observedGrowthEntries >= GROWTH_EVENTS_COMPLETE_THRESHOLD && snapshot.type != DataType.MUSHROOM_GROW)
			return;
		int loggedEntries = 0;

		for (int x = snapshot.minX; x <= snapshot.maxX; x++) {
			for (int y = snapshot.minY; y <= snapshot.maxY; y++) {
				for (int z = snapshot.minZ; z <= snapshot.maxZ; z++) {
					String key = coordKey(x, y, z);
					String oldData = snapshot.blocks.get(key);
					if (oldData == null)
						continue;
					Block block = world.getBlockAt(x, y, z);
					String newData = BlockUtil.getBlockString(block);
					if (oldData.equals(newData))
						continue;
					if (!isGrowthChangeRelevant(snapshot.type, oldData, newData))
						continue;

					Location location = block.getLocation();
					DataManager.addEntry(new BlockChangeEntry(actor, snapshot.type, location, oldData, newData));
					if (snapshot.type == DataType.TREE_GROW)
						GrowthOriginTracker.propagateTreeOwner(snapshot.source, location);
					else if (snapshot.type == DataType.MUSHROOM_GROW)
						GrowthOriginTracker.propagateMushroomOwner(snapshot.source, location);
					loggedEntries++;
				}
			}
		}
		if (loggedEntries > 0)
			GrowthOriginTracker.markGrowthEvents(snapshot.source, Math.max(GROWTH_EVENTS_COMPLETE_THRESHOLD, loggedEntries));
	}

	private boolean isGrowthChangeRelevant(DataType type, String oldData, String newData) {
		int oldType = BlockUtil.getIdFromString(oldData);
		int newType = BlockUtil.getIdFromString(newData);

		if (type == DataType.TREE_GROW)
			return isTreeGrowthBlock(oldType) || isTreeGrowthBlock(newType);
		if (type == DataType.MUSHROOM_GROW)
			return isMushroomGrowthBlock(oldType) || isMushroomGrowthBlock(newType);
		return false;
	}

	private boolean isTreeGrowthBlock(int typeId) {
		return typeId == 17 || typeId == 18 || typeId == 3;
	}

	private boolean isMushroomGrowthBlock(int typeId) {
		return typeId == 39 || typeId == 40 || typeId == 99 || typeId == 100 || typeId == 3 || typeId == 110;
	}

	private String coordKey(int x, int y, int z) {
		return x + ":" + y + ":" + z;
	}

	private static final class GrowthSnapshot {
		private final Location source;
		private final DataType type;
		private final int minX;
		private final int maxX;
		private final int minY;
		private final int maxY;
		private final int minZ;
		private final int maxZ;
		private final Map<String, String> blocks;

		private GrowthSnapshot(Location source, DataType type, int minX, int maxX, int minY, int maxY, int minZ, int maxZ, Map<String, String> blocks) {
			this.source = source;
			this.type = type;
			this.minX = minX;
			this.maxX = maxX;
			this.minY = minY;
			this.maxY = maxY;
			this.minZ = minZ;
			this.maxZ = maxZ;
			this.blocks = blocks;
		}
	}

	@HawkEvent(dataType = DataType.ITEM_DROP)
	public void onPlayerDropItem(PlayerDropItemEvent event) {
		Player player = event.getPlayer();
		ItemStack stack = event.getItemDrop().getItemStack();
		String data = null;
		if (stack.getData() != null)
			data = stack.getAmount() + "x " + stack.getTypeId() + ":" + stack.getData().getData();
		else
			data = stack.getAmount() + "x " + stack.getTypeId();
		DataManager.addEntry(new DataEntry(player, DataType.ITEM_DROP, player.getLocation(), data));
	}

	@HawkEvent(dataType = DataType.ITEM_PICKUP)
	public void onPlayerPickupItem(PlayerPickupItemEvent event) {
		Player player = event.getPlayer();
		ItemStack stack = event.getItem().getItemStack();
		String data = null;
		if (stack.getData() != null)
			data = stack.getAmount() + "x " + stack.getTypeId() + ":" + stack.getData().getData();
		else
			data = stack.getAmount() + "x " + stack.getTypeId();
		DataManager.addEntry(new DataEntry(player, DataType.ITEM_PICKUP, player.getLocation(), data));
	}

}
