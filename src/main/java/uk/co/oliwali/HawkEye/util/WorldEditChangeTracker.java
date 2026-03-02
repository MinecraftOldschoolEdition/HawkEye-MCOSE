package uk.co.oliwali.HawkEye.util;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import uk.co.oliwali.HawkEye.DataType;
import uk.co.oliwali.HawkEye.HawkEye;
import uk.co.oliwali.HawkEye.database.DataManager;
import uk.co.oliwali.HawkEye.entry.BlockChangeEntry;

/**
 * Bridges legacy WorldEdit edit history into HawkEye block logs.
 * Uses reflection so HawkEye can still compile/run without WorldEdit on the classpath.
 */
public class WorldEditChangeTracker implements Runnable {

	private final HawkEye plugin;
	private final Plugin worldEditPlugin;
	private final Method getSessionMethod;
	private final Field historyField;
	private final Field originalField;
	private final Field currentField;
	private final Field worldField;
	private final Field listAField;
	private final Field listBField;
	private final Method getBlockXMethod;
	private final Method getBlockYMethod;
	private final Method getBlockZMethod;
	private final Method getTypeMethod;
	private final Method getDataMethod;
	private final Method bukkitWorldAccessor;
	private final ExecutorService worker;
	private final Map<String, Integer> lastHistoryAnchor = new HashMap<String, Integer>();

	private volatile boolean stopped = false;
	private int taskId = -1;

	private WorldEditChangeTracker(HawkEye plugin, Plugin worldEditPlugin, Method getSessionMethod, Field historyField,
			Field originalField, Field currentField, Field worldField, Field listAField, Field listBField,
			Method getBlockXMethod, Method getBlockYMethod, Method getBlockZMethod, Method getTypeMethod,
			Method getDataMethod, Method bukkitWorldAccessor) {
		this.plugin = plugin;
		this.worldEditPlugin = worldEditPlugin;
		this.getSessionMethod = getSessionMethod;
		this.historyField = historyField;
		this.originalField = originalField;
		this.currentField = currentField;
		this.worldField = worldField;
		this.listAField = listAField;
		this.listBField = listBField;
		this.getBlockXMethod = getBlockXMethod;
		this.getBlockYMethod = getBlockYMethod;
		this.getBlockZMethod = getBlockZMethod;
		this.getTypeMethod = getTypeMethod;
		this.getDataMethod = getDataMethod;
		this.bukkitWorldAccessor = bukkitWorldAccessor;
		this.worker = Executors.newSingleThreadExecutor(new ThreadFactory() {
			public Thread newThread(Runnable runnable) {
				Thread thread = new Thread(runnable, "HawkEye-WorldEdit-Tracker");
				thread.setDaemon(true);
				return thread;
			}
		});
	}

	public static WorldEditChangeTracker create(HawkEye plugin, Plugin worldEditPlugin) {
		try {
			Method getSessionMethod = worldEditPlugin.getClass().getMethod("getSession", Player.class);

			Class<?> localSessionClass = Class.forName("com.sk89q.worldedit.LocalSession");
			Field historyField = localSessionClass.getDeclaredField("history");
			historyField.setAccessible(true);

			Class<?> editSessionClass = Class.forName("com.sk89q.worldedit.EditSession");
			Field originalField = editSessionClass.getDeclaredField("original");
			Field currentField = editSessionClass.getDeclaredField("current");
			Field worldField = editSessionClass.getDeclaredField("world");
			originalField.setAccessible(true);
			currentField.setAccessible(true);
			worldField.setAccessible(true);

			Class<?> doubleArrayListClass = Class.forName("com.sk89q.worldedit.DoubleArrayList");
			Field listAField = doubleArrayListClass.getDeclaredField("listA");
			Field listBField = doubleArrayListClass.getDeclaredField("listB");
			listAField.setAccessible(true);
			listBField.setAccessible(true);

			Class<?> vectorClass = Class.forName("com.sk89q.worldedit.Vector");
			Method getBlockXMethod = vectorClass.getMethod("getBlockX");
			Method getBlockYMethod = vectorClass.getMethod("getBlockY");
			Method getBlockZMethod = vectorClass.getMethod("getBlockZ");

			Class<?> baseBlockClass = Class.forName("com.sk89q.worldedit.blocks.BaseBlock");
			Method getTypeMethod = baseBlockClass.getMethod("getType");
			Method getDataMethod = baseBlockClass.getMethod("getData");

			Method bukkitWorldAccessor = null;
			try {
				Class<?> bukkitWorldClass = Class.forName("com.sk89q.worldedit.bukkit.BukkitWorld");
				bukkitWorldAccessor = bukkitWorldClass.getMethod("getWorld");
			} catch (Throwable ignored) { }

			return new WorldEditChangeTracker(plugin, worldEditPlugin, getSessionMethod, historyField, originalField,
					currentField, worldField, listAField, listBField, getBlockXMethod, getBlockYMethod, getBlockZMethod,
					getTypeMethod, getDataMethod, bukkitWorldAccessor);
		} catch (Throwable ex) {
			Util.warning("WorldEdit detected, but edit tracking could not be initialized: " + ex.getMessage());
			if (Config.Debug)
				ex.printStackTrace();
			return null;
		}
	}

	public void start() {
		if (taskId >= 0)
			return;
		taskId = HawkEye.server.getScheduler().scheduleSyncRepeatingTask(plugin, this, 20L, 20L);
		if (taskId < 0)
			Util.warning("WorldEdit change tracker failed to start");
	}

	public void stop() {
		stopped = true;
		if (taskId >= 0)
			HawkEye.server.getScheduler().cancelTask(taskId);
		taskId = -1;
		lastHistoryAnchor.clear();
		worker.shutdownNow();
	}

	public void run() {
		if (stopped || !plugin.isEnabled())
			return;
		try {
			for (Player player : HawkEye.server.getOnlinePlayers())
				pollPlayerHistory(player);
		} catch (Throwable ex) {
			Util.severe("WorldEdit change tracker poll failed: " + ex.getMessage());
			if (Config.Debug)
				ex.printStackTrace();
		}
	}

	private void pollPlayerHistory(final Player player) throws Exception {
		if (player == null)
			return;

		Object localSession = getSessionMethod.invoke(worldEditPlugin, player);
		if (localSession == null)
			return;

		Object historyRaw = historyField.get(localSession);
		if (!(historyRaw instanceof LinkedList<?>))
			return;

		LinkedList<?> history = (LinkedList<?>) historyRaw;
		if (history.isEmpty()) {
			lastHistoryAnchor.remove(player.getName());
			return;
		}

		int startIndex = resolveStartIndex(player.getName(), history);
		String fallbackWorld = player.getWorld() == null ? null : player.getWorld().getName();
		for (int i = startIndex; i < history.size(); i++) {
			final Object editSession = history.get(i);
			if (editSession == null)
				continue;
			final String actor = player.getName();
			final String worldName = fallbackWorld;
			worker.execute(new Runnable() {
				public void run() {
					captureEditSession(actor, worldName, editSession);
				}
			});
		}

		Object newest = history.get(history.size() - 1);
		if (newest != null)
			lastHistoryAnchor.put(player.getName(), Integer.valueOf(System.identityHashCode(newest)));
	}

	private int resolveStartIndex(String playerName, LinkedList<?> history) {
		Integer anchor = lastHistoryAnchor.get(playerName);
		if (anchor == null)
			return 0;
		int anchorValue = anchor.intValue();
		for (int i = history.size() - 1; i >= 0; i--) {
			Object session = history.get(i);
			if (session != null && System.identityHashCode(session) == anchorValue)
				return i + 1;
		}
		return 0;
	}

	private void captureEditSession(String actor, String fallbackWorldName, Object editSession) {
		try {
			Object original = originalField.get(editSession);
			Object current = currentField.get(editSession);
			if (original == null || current == null)
				return;

			Object positionsRaw = listAField.get(original);
			Object fromBlocksRaw = listBField.get(original);
			Object toBlocksRaw = listBField.get(current);
			if (!(positionsRaw instanceof List<?>) || !(fromBlocksRaw instanceof List<?>) || !(toBlocksRaw instanceof List<?>))
				return;

			List<?> positions = (List<?>) positionsRaw;
			List<?> fromBlocks = (List<?>) fromBlocksRaw;
			List<?> toBlocks = (List<?>) toBlocksRaw;
			int size = Math.min(positions.size(), Math.min(fromBlocks.size(), toBlocks.size()));
			if (size <= 0)
				return;

			World world = resolveWorld(editSession, fallbackWorldName);
			if (world == null)
				return;

			int logged = 0;
			for (int i = 0; i < size; i++) {
				Object vector = positions.get(i);
				Object fromBlock = fromBlocks.get(i);
				Object toBlock = toBlocks.get(i);
				if (vector == null || fromBlock == null || toBlock == null)
					continue;

				String from = blockString(fromBlock);
				String to = blockString(toBlock);
				if (from.equals(to))
					continue;

				int x = ((Number) getBlockXMethod.invoke(vector)).intValue();
				int y = ((Number) getBlockYMethod.invoke(vector)).intValue();
				int z = ((Number) getBlockZMethod.invoke(vector)).intValue();
				int fromType = BlockUtil.getIdFromString(from);
				int toType = BlockUtil.getIdFromString(to);
				if (fromType == toType && BlockUtil.getDataFromString(from) == BlockUtil.getDataFromString(to))
					continue;

				DataType type = toType == 0 && fromType != 0 ? DataType.BLOCK_BREAK : DataType.BLOCK_PLACE;
				DataManager.addEntry(new BlockChangeEntry(actor, type, new Location(world, x, y, z), from, to));
				logged++;
			}

			if (logged > 0)
				DataManager.requestImmediateFlush();
		} catch (Throwable ex) {
			Util.severe("Failed to capture WorldEdit changes for " + actor + ": " + ex.getMessage());
			if (Config.Debug)
				ex.printStackTrace();
		}
	}

	private World resolveWorld(Object editSession, String fallbackWorldName) {
		try {
			Object worldObj = worldField.get(editSession);
			if (worldObj != null) {
				if (bukkitWorldAccessor != null && bukkitWorldAccessor.getDeclaringClass().isInstance(worldObj)) {
					Object bukkitWorld = bukkitWorldAccessor.invoke(worldObj);
					if (bukkitWorld instanceof World)
						return (World) bukkitWorld;
				}

				try {
					Method getWorld = worldObj.getClass().getMethod("getWorld");
					Object bukkitWorld = getWorld.invoke(worldObj);
					if (bukkitWorld instanceof World)
						return (World) bukkitWorld;
				} catch (Throwable ignored) { }
			}
		} catch (Throwable ignored) { }

		if (fallbackWorldName == null)
			return null;
		return HawkEye.server.getWorld(fallbackWorldName);
	}

	private String blockString(Object baseBlock) throws Exception {
		int type = ((Number) getTypeMethod.invoke(baseBlock)).intValue();
		int data = ((Number) getDataMethod.invoke(baseBlock)).intValue();
		if (data != 0)
			return type + ":" + data;
		return Integer.toString(type);
	}
}
