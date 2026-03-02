package uk.co.oliwali.HawkEye.database;

import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashMap;
import java.util.List;
import java.util.Map.Entry;
import java.util.Timer;
import java.util.TimerTask;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;

import uk.co.oliwali.HawkEye.DataType;
import uk.co.oliwali.HawkEye.HawkEye;
import uk.co.oliwali.HawkEye.entry.DataEntry;
import uk.co.oliwali.HawkEye.util.BlockUtil;
import uk.co.oliwali.HawkEye.util.Config;
import uk.co.oliwali.HawkEye.util.Util;

/**
 * Handler for everything to do with the database.
 * All queries except searching goes through this class.
 * @author oliverw92
 */
public class DataManager extends TimerTask {

	private static final LinkedBlockingQueue<DataEntry> queue = new LinkedBlockingQueue<DataEntry>();
	private static ConnectionManager connections;
	public static Timer loggingTimer = null;
	public static Timer cleanseTimer = null;
	public static final HashMap<String, Integer> dbPlayers = new HashMap<String, Integer>();
	public static final HashMap<String, Integer> dbWorlds = new HashMap<String, Integer>();
	private static DataManager manager;
	private static final Object flushLock = new Object();
	private static final AtomicBoolean immediateFlushRunning = new AtomicBoolean(false);
	private static final AtomicBoolean shuttingDown = new AtomicBoolean(false);
	private static final int SQLITE_BUSY_MAX_RETRIES = 8;
	private static final long SQLITE_BUSY_RETRY_DELAY_MS = 75L;

	/**
	 * Initiates database connection pool, checks tables, starts cleansing utility
	 * Throws an exception if it is unable to complete setup
	 * @param instance
	 * @throws Exception
	 */
	public DataManager(HawkEye instance) throws Exception {

		shuttingDown.set(false);
		manager = this;
		Util.info("Initializing database backend: " + Config.DbType + " (" + Config.DbUrl + ")");
		connections = new ConnectionManager(Config.DbUrl, Config.DbUser, Config.DbPassword);
		JDCConnection initialConnection = getConnection();
		if (initialConnection == null)
			throw new Exception("Unable to establish initial database connection");
		initialConnection.close();

		//Check tables and update player/world lists
		if (!checkTables())
			throw new Exception();
		if (!updateDbLists())
			throw new Exception();

		//Start cleansing utility
		try {
			new CleanseUtil();
		} catch (Exception e) {
			Util.severe(e.getMessage());
			Util.severe("Unable to start cleansing utility - check your cleanse age");
		}

		//Start logging timer
		loggingTimer = new Timer();
		loggingTimer.scheduleAtFixedRate(this, 2000, 2000);
	}

	/**
	 * Closes down all connections
	 */
	public static void close() {
		shuttingDown.set(true);
		queue.clear();
		if (connections != null)
			connections.close();
		if (cleanseTimer != null) cleanseTimer.cancel();
		if (loggingTimer != null) loggingTimer.cancel();
	}

	/**
	 * Requests an immediate asynchronous flush of queued entries.
	 * Used for event types where operators expect near-instant query visibility.
	 */
	public static void requestImmediateFlush() {
		final DataManager current = manager;
		if (isShuttingDown() || current == null || queue.isEmpty())
			return;
		if (!immediateFlushRunning.compareAndSet(false, true))
			return;
		Thread flushThread = new Thread(new Runnable() {
			public void run() {
				try { current.run(); }
				finally { immediateFlushRunning.set(false); }
			}
		}, "HawkEye-ImmediateFlush");
		flushThread.setDaemon(true);
		flushThread.start();
	}

	/**
	 * Adds a {@link DataEntry} to the database queue.
	 * {Rule}s are checked at this point
	 * @param entry {@link DataEntry} to be added
	 * @return
	 */
	public static void addEntry(DataEntry entry) {
		if (entry == null || isShuttingDown())
			return;

		if (!Config.isLogged(entry.getType())) return;

		//Check block filter
		switch (entry.getType()) {
		case BLOCK_BREAK:
			if (Config.BlockFilter.contains(BlockUtil.getBlockStringName(entry.getSqlData())))
				return;
			break;
		case BLOCK_PLACE:
			String txt = null;
			if (entry.getSqlData().indexOf("-") == -1)
				txt = BlockUtil.getBlockStringName(entry.getSqlData());
			else
				txt = BlockUtil.getBlockStringName(entry.getSqlData().substring(entry.getSqlData().indexOf("-") + 1));
			if (Config.BlockFilter.contains(txt))
				return;
		}

		//Check world ignore list
		if (Config.IgnoreWorlds.contains(entry.getWorld())) return;

		queue.add(entry);
	}

	/**
	 * Retrieves an entry from the database
	 * @param id id of entry to return
	 * @return
	 */
	public static DataEntry getEntry(int id) {
		int maxAttempts = isSqliteBackend() ? SQLITE_BUSY_MAX_RETRIES : 1;
		for (int attempt = 1; attempt <= maxAttempts; attempt++) {
			JDCConnection conn = null;
			Statement stmnt = null;
			try {
				conn = getConnection();
				if (conn == null)
					return null;
				stmnt = conn.createStatement();
				ResultSet res = stmnt.executeQuery("SELECT * FROM `" + Config.DbHawkEyeTable + "` WHERE `data_id` = " + id);
				res.next();
				return createEntryFromRes(res);
			} catch (Exception ex) {
				if (isSqliteBackend() && isSqliteBusy(ex) && attempt < maxAttempts) {
					sleepQuietly(SQLITE_BUSY_RETRY_DELAY_MS * attempt);
					continue;
				}
				Util.severe("Unable to retrieve data entry from MySQL Server: " + ex);
				break;
			} finally {
				try {
					if (stmnt != null)
						stmnt.close();
				} catch (SQLException ignored) { }
				if (conn != null)
					conn.close();
			}
		}
		return null;
	}

	/**
	 * Deletes an entry from the database
	 * @param dataid id to delete
	 */
	public static void deleteEntry(int dataid) {
		Thread thread = new Thread(new DeleteEntry(dataid));
		thread.start();
	}
	public static void deleteEntries(List<?> entries) {
		Thread thread = new Thread(new DeleteEntry(entries));
		thread.start();
	}

	/**
	 * Get a players name from the database player list
	 * @param id
	 * @return player name
	 */
	public static String getPlayer(int id) {
		for (Entry<String, Integer> entry : dbPlayers.entrySet())
			if (entry.getValue() == id)
				return entry.getKey();
				return null;
	}

	/**
	 * Get a world name from the database world list
	 * @param id
	 * @return world name
	 */
	public static String getWorld(int id) {
		for (Entry<String, Integer> entry : dbWorlds.entrySet())
			if (entry.getValue() == id)
				return entry.getKey();
				return null;
	}

	/**
	 * Returns a database connection from the pool
	 * @return {JDCConnection}
	 */
	public static JDCConnection getConnection() {
		if (isShuttingDown() || connections == null)
			return null;
		try {
			return connections.getConnection();
		} catch (final SQLException ex) {
			if (!isShuttingDown())
				Util.severe("Error whilst attempting to get connection: " + ex);
			return null;
		}
	}

	public static boolean isShuttingDown() {
		return shuttingDown.get();
	}

	public static boolean isSqliteBackend() {
		return "sqlite".equalsIgnoreCase(Config.DbType);
	}

	public static boolean isSqliteBusy(Throwable throwable) {
		Throwable cursor = throwable;
		while (cursor != null) {
			if (cursor instanceof SQLException) {
				SQLException sqlEx = (SQLException) cursor;
				String message = sqlEx.getMessage();
				if (sqlEx.getErrorCode() == 5)
					return true;
				if (message != null && message.toLowerCase().contains("database is locked"))
					return true;
			}
			if (cursor.getCause() == cursor)
				break;
			cursor = cursor.getCause();
		}
		return false;
	}

	public static boolean isConnectionClosed(Throwable throwable) {
		Throwable cursor = throwable;
		while (cursor != null) {
			if (cursor instanceof SQLException) {
				String message = ((SQLException) cursor).getMessage();
				if (message != null && message.toLowerCase().contains("connection closed"))
					return true;
			}
			if (cursor.getCause() == cursor)
				break;
			cursor = cursor.getCause();
		}
		return false;
	}

	public static void sleepQuietly(long millis) {
		try {
			Thread.sleep(millis);
		} catch (InterruptedException ignored) {
			Thread.currentThread().interrupt();
		}
	}

	/**
	 * Creates a {@link DataEntry} from the inputted {ResultSet}
	 * @param res
	 * @return returns a {@link DataEntry}
	 * @throws SQLException
	 */
	public static DataEntry createEntryFromRes(ResultSet res) throws Exception {
		DataType type = DataType.fromId(res.getInt("action"));
		DataEntry entry = (DataEntry)type.getEntryClass().newInstance();
		entry.setPlayer(DataManager.getPlayer(res.getInt("player_id")));
		entry.setDate(res.getString("date"));
		entry.setDataId(res.getInt("data_id"));
		entry.setType(DataType.fromId(res.getInt("action")));
		entry.interpretSqlData(res.getString("data"));
		entry.setPlugin(res.getString("plugin"));
		entry.setWorld(DataManager.getWorld(res.getInt("world_id")));
		entry.setX(res.getInt("x"));
		entry.setY(res.getInt("y"));
		entry.setZ(res.getInt("z"));
		return entry;
	}

	/**
	 * Adds a player to the database
	 */
	private boolean addPlayer(String name) {
		for (int attempt = 1; attempt <= SQLITE_BUSY_MAX_RETRIES; attempt++) {
			JDCConnection conn = null;
			Statement stmnt = null;
			try {
				Util.debug("Attempting to add player '" + name + "' to database");
				conn = getConnection();
				if (conn == null)
					return false;
				stmnt = conn.createStatement();
				stmnt.execute(ignoreInsertKeyword() + " INTO `" + Config.DbPlayerTable + "` (player) VALUES ('" + name + "');");
			} catch (SQLException ex) {
				if (isSqliteBackend() && isSqliteBusy(ex) && attempt < SQLITE_BUSY_MAX_RETRIES) {
					sleepQuietly(SQLITE_BUSY_RETRY_DELAY_MS * attempt);
					continue;
				}
				Util.severe("Unable to add player to database: " + ex);
				return false;
			} finally {
				try {
					if (stmnt != null)
						stmnt.close();
				} catch (SQLException ignored) { }
				if (conn != null)
					conn.close();
			}
			return updateDbLists();
		}
		return false;
	}

	/**
	 * Adds a world to the database
	 */
	private boolean addWorld(String name) {
		for (int attempt = 1; attempt <= SQLITE_BUSY_MAX_RETRIES; attempt++) {
			JDCConnection conn = null;
			Statement stmnt = null;
			try {
				Util.debug("Attempting to add world '" + name + "' to database");
				conn = getConnection();
				if (conn == null)
					return false;
				stmnt = conn.createStatement();
				stmnt.execute(ignoreInsertKeyword() + " INTO `" + Config.DbWorldTable + "` (world) VALUES ('" + name + "');");
			} catch (SQLException ex) {
				if (isSqliteBackend() && isSqliteBusy(ex) && attempt < SQLITE_BUSY_MAX_RETRIES) {
					sleepQuietly(SQLITE_BUSY_RETRY_DELAY_MS * attempt);
					continue;
				}
				Util.severe("Unable to add world to database: " + ex);
				return false;
			} finally {
				try {
					if (stmnt != null)
						stmnt.close();
				} catch (SQLException ignored) { }
				if (conn != null)
					conn.close();
			}
			return updateDbLists();
		}
		return false;
	}

	/**
	 * Updates world and player local lists
	 * @return true on success, false on failure
	 */
	private boolean updateDbLists() {
		for (int attempt = 1; attempt <= SQLITE_BUSY_MAX_RETRIES; attempt++) {
			JDCConnection conn = null;
			Statement stmnt = null;
			try {
				conn = getConnection();
				if (conn == null)
					return false;
				stmnt = conn.createStatement();
				ResultSet res = stmnt.executeQuery("SELECT * FROM `" + Config.DbPlayerTable + "`;");
				while (res.next())
					dbPlayers.put(res.getString("player"), res.getInt("player_id"));
				res = stmnt.executeQuery("SELECT * FROM `" + Config.DbWorldTable + "`;");
				while (res.next())
					dbWorlds.put(res.getString("world"), res.getInt("world_id"));
				return true;
			} catch (SQLException ex) {
				if (isSqliteBackend() && isSqliteBusy(ex) && attempt < SQLITE_BUSY_MAX_RETRIES) {
					sleepQuietly(SQLITE_BUSY_RETRY_DELAY_MS * attempt);
					continue;
				}
				Util.severe("Unable to update local data lists from database: " + ex);
				return false;
			} finally {
				try {
					if (stmnt != null)
						stmnt.close();
					if (conn != null)
						conn.close();
				} catch (SQLException ex) {
					Util.severe("Unable to close SQL connection: " + ex);
				}

			}
		}
		return false;
	}

	/**
	 * Checks that all tables are up to date and exist
	 * @return true on success, false on failure
	 */
	private boolean checkTables() {

		JDCConnection conn = null;
		Statement stmnt = null;
		try {
			conn = getConnection();
			stmnt = conn.createStatement();
			DatabaseMetaData dbm = conn.getMetaData();

			//Check if tables exist
			if (!JDBCUtil.tableExists(dbm, Config.DbPlayerTable)) {
				Util.info("Table `" + Config.DbPlayerTable + "` not found, creating...");
				stmnt.execute(playerTableCreateSql());
			}
			if (!JDBCUtil.tableExists(dbm, Config.DbWorldTable)) {
				Util.info("Table `" + Config.DbWorldTable + "` not found, creating...");
				stmnt.execute(worldTableCreateSql());
			}
			if (!JDBCUtil.tableExists(dbm, Config.DbHawkEyeTable)) {
				Util.info("Table `" + Config.DbHawkEyeTable + "` not found, creating...");
				stmnt.execute(dataTableCreateSql());
				if (isSqlite()) {
					stmnt.execute("CREATE INDEX IF NOT EXISTS `idx_player_action_world` ON `" + Config.DbHawkEyeTable + "` (`player_id`,`action`,`world_id`);");
					stmnt.execute("CREATE INDEX IF NOT EXISTS `idx_x_y_z` ON `" + Config.DbHawkEyeTable + "` (`x`,`y`,`z`);");
				}
			}

		} catch (SQLException ex) {
			Util.severe("Error checking HawkEye tables: " + ex);
			return false;
		} finally {
			try {
				if (stmnt != null)
					stmnt.close();
				if (conn != null)
					conn.close();
			} catch (SQLException ex) {
				Util.severe("Unable to close SQL connection: " + ex);
			}

		}
		return true;

	}

	private boolean isSqlite() {
		return isSqliteBackend();
	}

	private String ignoreInsertKeyword() {
		return isSqlite() ? "INSERT OR IGNORE" : "INSERT IGNORE";
	}

	private String playerTableCreateSql() {
		if (isSqlite())
			return "CREATE TABLE IF NOT EXISTS `" + Config.DbPlayerTable + "` (`player_id` INTEGER PRIMARY KEY AUTOINCREMENT, `player` TEXT NOT NULL UNIQUE);";
		return "CREATE TABLE IF NOT EXISTS `" + Config.DbPlayerTable + "` (`player_id` int(11) NOT NULL AUTO_INCREMENT, `player` varchar(255) NOT NULL, PRIMARY KEY (`player_id`), UNIQUE KEY `player` (`player`) );";
	}

	private String worldTableCreateSql() {
		if (isSqlite())
			return "CREATE TABLE IF NOT EXISTS `" + Config.DbWorldTable + "` (`world_id` INTEGER PRIMARY KEY AUTOINCREMENT, `world` TEXT NOT NULL UNIQUE);";
		return "CREATE TABLE IF NOT EXISTS `" + Config.DbWorldTable + "` (`world_id` int(11) NOT NULL AUTO_INCREMENT, `world` varchar(255) NOT NULL, PRIMARY KEY (`world_id`), UNIQUE KEY `world` (`world`) );";
	}

	private String dataTableCreateSql() {
		if (isSqlite())
			return "CREATE TABLE IF NOT EXISTS `" + Config.DbHawkEyeTable + "` (`data_id` INTEGER PRIMARY KEY AUTOINCREMENT, `date` TEXT NOT NULL, `player_id` INTEGER NOT NULL, `action` INTEGER NOT NULL, `world_id` INTEGER NOT NULL, `x` REAL NOT NULL, `y` REAL NOT NULL, `z` REAL NOT NULL, `data` TEXT DEFAULT NULL, `plugin` TEXT DEFAULT 'HawkEye');";
		return "CREATE TABLE IF NOT EXISTS `" + Config.DbHawkEyeTable + "` (`data_id` int(11) NOT NULL AUTO_INCREMENT, `date` varchar(255) NOT NULL, `player_id` int(11) NOT NULL, `action` int(11) NOT NULL, `world_id` int(11) NOT NULL, `x` double NOT NULL, `y` double NOT NULL, `z` double NOT NULL, `data` varchar(500) DEFAULT NULL, `plugin` varchar(255) DEFAULT 'HawkEye', PRIMARY KEY (`data_id`), KEY `player_action_world` (`player_id`,`action`,`world_id`), KEY `x_y_z` (`x`,`y`,`z` ));";
	}

	/**
	 * Empty the {@link DataEntry} queue into the database
	 */
	@Override
	public void run() {
		synchronized (flushLock) {
			if (isShuttingDown() || queue.isEmpty())
				return;

			JDCConnection conn = null;
			PreparedStatement stmnt = null;
			int busyRetries = 0;
			try {
				conn = getConnection();
				if (conn == null)
					return;

				while (true) {
					DataEntry entry = queue.peek();
					if (entry == null)
						break;

					try {
						//Sort out player IDs
						if (!dbPlayers.containsKey(entry.getPlayer()) && !addPlayer(entry.getPlayer())) {
							if (isSqliteBackend()) {
								Util.debug("Deferring queued entry due to temporary player lookup failure");
								break;
							}
							Util.debug("Player '" + entry.getPlayer() + "' not found, dropping entry");
							queue.poll();
							continue;
						}
						if (!dbWorlds.containsKey(entry.getWorld()) && !addWorld(entry.getWorld())) {
							if (isSqliteBackend()) {
								Util.debug("Deferring queued entry due to temporary world lookup failure");
								break;
							}
							Util.debug("World '" + entry.getWorld() + "' not found, dropping entry");
							queue.poll();
							continue;
						}

						//If player ID is unable to be found, continue
						if (entry.getPlayer() == null || dbPlayers.get(entry.getPlayer()) == null) {
							Util.debug("No player found, dropping entry");
							queue.poll();
							continue;
						}

						//If we are re-inserting we need to also insert the data ID
						if (entry.getDataId() > 0) {
							stmnt = conn.prepareStatement("INSERT into `" + Config.DbHawkEyeTable + "` (date, player_id, action, world_id, x, y, z, data, plugin, data_id) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?);");
							stmnt.setInt(10, entry.getDataId());
						}
						else
							stmnt = conn.prepareStatement("INSERT into `" + Config.DbHawkEyeTable + "` (date, player_id, action, world_id, x, y, z, data, plugin) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?);");
						stmnt.setString(1, entry.getDate());
						stmnt.setInt(2, dbPlayers.get(entry.getPlayer()));
						stmnt.setInt(3, entry.getType().getId());
						stmnt.setInt(4, dbWorlds.get(entry.getWorld()));
						stmnt.setDouble(5, entry.getX());
						stmnt.setDouble(6, entry.getY());
						stmnt.setDouble(7, entry.getZ());
						stmnt.setString(8, entry.getSqlData());
						stmnt.setString(9, entry.getPlugin());
						stmnt.executeUpdate();
						stmnt.close();
						stmnt = null;
						queue.poll();
						busyRetries = 0;
					} catch (Exception ex) {
						if (isShuttingDown() || isConnectionClosed(ex)) {
							if (stmnt != null) {
								try {
									stmnt.close();
								} catch (Exception ignored) { }
								stmnt = null;
							}
							if (!isShuttingDown())
								Util.warning("Database connection closed during queue flush; deferring remaining queued entries");
							break;
						}

						if (isSqliteBackend() && isSqliteBusy(ex)) {
							if (stmnt != null) {
								try {
									stmnt.close();
								} catch (Exception ignored) { }
								stmnt = null;
							}
							busyRetries++;
							if (busyRetries <= SQLITE_BUSY_MAX_RETRIES) {
								Util.debug("SQLite busy during log flush, retrying (" + busyRetries + "/" + SQLITE_BUSY_MAX_RETRIES + ")");
								sleepQuietly(SQLITE_BUSY_RETRY_DELAY_MS * busyRetries);
								continue;
							}
							Util.warning("SQLite remained busy during log flush; deferring queued entries until next cycle");
							break;
						}

						Util.severe("Exception while flushing queued entry: " + ex);
						if (stmnt != null) {
							try {
								stmnt.close();
							} catch (Exception ignored) { }
							stmnt = null;
						}
						queue.poll();
						busyRetries = 0;
					}
				}
			} finally {
				try {
					if (stmnt != null)
						stmnt.close();
					if (conn != null)
						conn.close();
				} catch (Exception ex) {
					Util.severe("Unable to close SQL connection: " + ex);
				}

			}
		}

	}

}
