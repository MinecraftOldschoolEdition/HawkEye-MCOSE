package uk.co.oliwali.HawkEye.util;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.bukkit.util.config.Configuration;

import uk.co.oliwali.HawkEye.DataType;
import uk.co.oliwali.HawkEye.HawkEye;

/**
 * Configuration manager for HawkEye.
 * Any field with the first letter capitalised is a config option
 * @author oliverw92
 */
public class Config {

	public static List<String> CommandFilter = new ArrayList<String>();
	public static List<String> IgnoreWorlds = new ArrayList<String>();
	public static List<Integer> BlockFilter = new ArrayList<Integer>();
	public static int MaxLines = 0;
	public static int MaxRadius;
	public static int DefaultHereRadius;
	public static String ToolBlock;
	public static String[] DefaultToolCommand;
	public static String CleanseAge;
	public static String CleansePeriod;
	public static boolean GiveTool;
	public static boolean CheckUpdates;
	public static boolean Debug;
	public static Util.DebugLevel DebugLevel;
	public static boolean LogIpAddresses;
	public static boolean DeleteDataOnRollback;
	public static boolean LogDeathDrops;
	public static boolean TrackFluidFlow;
	public static boolean OpPermissions;
	public static String DbType;
	public static String DbUrl;
	public static String DbUser;
	public static String DbPassword;
	public static String DbDatabase;
	public static String DbHawkEyeTable;
	public static String DbPlayerTable;
	public static String DbWorldTable;
	public static int PoolSize;

	private static Configuration config;

	/**
	 * Loads the config from file and validates the data
	 * @param plugin
	 */
	public Config(HawkEye plugin) {

		config = plugin.getConfiguration();
		config.setProperty("version", plugin.version);
		config.save();

		//Load values
		CommandFilter = config.getStringList("command-filter", defaultCommandFilter());
		BlockFilter = config.getIntList("block-filter", defaultBlockFilter());
		IgnoreWorlds = config.getStringList("ignore-worlds", defaultIgnoreWorlds());
		MaxLines = config.getInt("general.max-lines", 0);
		MaxRadius = config.getInt("general.max-radius", 0);
		DefaultHereRadius = config.getInt("general.default-here-radius", 5);
		ToolBlock = config.getString("general.tool-block", "17");
		String defaultToolCommand = config.getString("general.default-tool-command", "");
		DefaultToolCommand = defaultToolCommand.trim().length() == 0 ? new String[0] : defaultToolCommand.split(" ");
		CleanseAge = config.getString("general.cleanse-age", "0");
		CleansePeriod = config.getString("general.cleanse-period", "20m");
		GiveTool = config.getBoolean("general.give-user-tool", true);
		CheckUpdates = config.getBoolean("general.check-for-updates", true);
		Debug = config.getBoolean("general.debug", false);
		LogIpAddresses = config.getBoolean("general.log-ip-addresses", true);
		DeleteDataOnRollback = config.getBoolean("general.delete-data-on-rollback", true);
		LogDeathDrops = config.getBoolean("general.log-item-drops-on-death", false);
		if (config.getProperty("general.track-fluid-flow") == null)
			config.setProperty("general.track-fluid-flow", true);
		TrackFluidFlow = config.getBoolean("general.track-fluid-flow", true);
		OpPermissions = config.getBoolean("general.op-permissions", false);

		DbType = config.getString("database.type", "sqlite").toLowerCase();
		String sqliteFile = config.getString("database.sqlite-file", "hawkeye.db");
		if ("mysql".equals(DbType)) {
			DbUser = config.getString("mysql.username", "root");
			DbPassword = config.getString("mysql.password", "");
			DbUrl = "jdbc:mysql://" + config.getString("mysql.hostname", "localhost") + ":" + config.getInt("mysql.port", 3306) + "/" + config.getString("mysql.database", "minecraft");
			DbDatabase = config.getString("mysql.database", "minecraft");
		}
		else {
			DbType = "sqlite";
			DbUser = "";
			DbPassword = "";
			File sqlitePath = new File(sqliteFile);
			if (!sqlitePath.isAbsolute())
				sqlitePath = new File(plugin.getDataFolder(), sqliteFile);
			DbUrl = "jdbc:sqlite:" + sqlitePath.getAbsolutePath();
			DbDatabase = sqlitePath.getAbsolutePath();
		}

		DbHawkEyeTable = config.getString("mysql.hawkeye-table", "hawkeye");
		DbPlayerTable = config.getString("mysql.player-table", "hawk_players");
		DbWorldTable = config.getString("mysql.world-table", "hawk_worlds");
		PoolSize = config.getInt("mysql.max-connections", 10);

		try {
			DebugLevel = Util.DebugLevel.valueOf(config.getString("general.debug-level", "low").toUpperCase());
		} catch (Exception ex) {
			DebugLevel = Util.DebugLevel.NONE;
		}

		// Ensure log toggles exist even when config.yml is first generated from an empty file.
		for (DataType type : DataType.values()) {
			String path = "log." + type.getConfigName();
			if (config.getProperty(path) == null)
				config.setProperty(path, defaultLogState(type));
			config.getBoolean(path, defaultLogState(type));
		}

		config.save();

	}

	private static List<String> defaultCommandFilter() {
		return new ArrayList<String>(Arrays.asList("/login", "/restartsrv", "/register"));
	}

	private static List<Integer> defaultBlockFilter() {
		return new ArrayList<Integer>(Arrays.asList(140, 150));
	}

	private static List<String> defaultIgnoreWorlds() {
		return new ArrayList<String>(Arrays.asList("thisworldisignored", "soisthisone"));
	}

	private static boolean defaultLogState(DataType dataType) {
		switch (dataType) {
		case WATER_FLOW:
		case LAVA_FLOW:
			return false;
		default:
			return true;
		}
	}

	/**
	 * Check if a {@link DataType} is logged or not
	 * @param dataType
	 * @return true or false
	 */
	public static boolean isLogged(DataType dataType) {
		if (TrackFluidFlow && (dataType == DataType.LAVA_FLOW || dataType == DataType.WATER_FLOW))
			return true;
		if (config.getBoolean("log." + dataType.getConfigName(), defaultLogState(dataType)) == true)
			return true;
		return false;
	}

}
