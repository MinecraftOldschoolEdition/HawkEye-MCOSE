package uk.co.oliwali.HawkEye.database;

import java.io.Closeable;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Enumeration;
import java.util.Vector;

import uk.co.oliwali.HawkEye.util.Config;
import uk.co.oliwali.HawkEye.util.Util;

/**
 * Manages the JDBC connection pool.
 * By default 10 connections are maintained at a time
 * @author oliverw92
 */
public class ConnectionManager implements Closeable {

	private static int poolsize = 10;
	private static long timeToLive = 300000;
	private static Vector<JDCConnection> connections;
	private final ConnectionReaper reaper;
	private final String dbType;
	private final String url;
	private final String user;
	private final String password;

	/**
	 * Creates the connection manager and starts the reaper
	 * @param url url of the database
	 * @param user username to use
	 * @param password password for the database
	 * @throws ClassNotFoundException when the JDBC driver cannot be loaded
	 */
	public ConnectionManager(String url, String user, String password) throws ClassNotFoundException {
		this.dbType = Config.DbType == null ? "mysql" : Config.DbType.toLowerCase();
		loadDriver(this.dbType);
		Util.debug("Attempting to connect to database at: " + url);
		this.url = url;
		this.user = user;
		this.password = password;
		poolsize = Config.PoolSize;
		connections = new Vector<JDCConnection>(poolsize);
		reaper = new ConnectionReaper();
		reaper.start();
	}

	/**
	 * Closes all connections
	 */
	@Override
	public synchronized void close() {
		Util.debug("Closing all database connections");
		final Enumeration<JDCConnection> conns = connections.elements();
		while (conns.hasMoreElements()) {
			final JDCConnection conn = conns.nextElement();
			connections.remove(conn);
			conn.terminate();
		}
	}

	/**
	 * Returns a connection from the pool
	 * @return returns a {JDCConnection}
	 * @throws SQLException
	 */
	public synchronized JDCConnection getConnection() throws SQLException {
		JDCConnection conn;
		for (int i = 0; i < connections.size(); i++) {
			conn = connections.get(i);
				if (conn.lease()) {
					if (conn.isValid())
						return conn;
				Util.debug("Removing dead database connection");
				connections.remove(conn);
				conn.terminate();
			}
		}
		Util.debug("No available database connections, attempting to create a new one");
		conn = new JDCConnection(createConnection());
		conn.lease();
		if (!conn.isValid()) {
			conn.terminate();
			throw new SQLException("Could not create new connection");
		}
		connections.add(conn);
		return conn;
	}

	private Connection createConnection() throws SQLException {
		if ("sqlite".equals(dbType)) {
			Connection conn = DriverManager.getConnection(url);
			configureSqliteConnection(conn);
			return conn;
		}
		return DriverManager.getConnection(url, user, password);
	}

	private void configureSqliteConnection(Connection conn) {
		Statement stmnt = null;
		try {
			stmnt = conn.createStatement();
			stmnt.execute("PRAGMA busy_timeout=30000;");
			stmnt.execute("PRAGMA journal_mode=WAL;");
			stmnt.execute("PRAGMA synchronous=NORMAL;");
		} catch (SQLException ex) {
			Util.warning("Unable to apply SQLite connection settings: " + ex);
		} finally {
			if (stmnt != null) {
				try {
					stmnt.close();
				} catch (SQLException ignored) { }
			}
		}
	}

	private void loadDriver(String dbType) throws ClassNotFoundException {
		if ("sqlite".equals(dbType)) {
			try {
				Class.forName("org.sqlite.JDBC");
			} catch (ClassNotFoundException ex) {
				Util.warning("SQLite JDBC driver class not found explicitly; relying on JDBC auto-registration");
			}
			return;
		}

		// Prefer modern MySQL driver, but keep legacy fallback for older environments.
		try {
			Class.forName("com.mysql.cj.jdbc.Driver");
		} catch (ClassNotFoundException ex) {
			Class.forName("com.mysql.jdbc.Driver");
		}
	}

    /**
     * Removes a connection from the pool
     * @param {JDCConnection} to remove
     */
	public static synchronized void removeConn(Connection conn) {
		connections.remove(conn);
	}

	/**
	 * Loops through connections, reaping old ones
	 */
	private synchronized void reapConnections() {
		Util.debug("Attempting to reap dead connections");
		final long stale = System.currentTimeMillis() - timeToLive;
		final Enumeration<JDCConnection> conns = connections.elements();
		int count = 0;
		int i = 1;
		while (conns.hasMoreElements()) {
			final JDCConnection conn = conns.nextElement();

			if (conn.inUse() && stale > conn.getLastUse() && !conn.isValid()) {
				connections.remove(conn);
				count++;
			}

			if (i > poolsize) {
				connections.remove(conn);
				count++;
				conn.terminate();
			}
			i++;
		}
		Util.debug(count + " connections reaped");
	}

	/**
	 * Reaps connections
	 * @author oliverw92
	 */
	private class ConnectionReaper extends Thread
	{
		@Override
		public void run() {
			while (true) {
				try {
					Thread.sleep(300000);
				} catch (final InterruptedException e) {}
				reapConnections();
			}
		}
	}
}
