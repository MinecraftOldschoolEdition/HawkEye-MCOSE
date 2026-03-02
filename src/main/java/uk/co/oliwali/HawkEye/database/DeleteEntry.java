package uk.co.oliwali.HawkEye.database;

import java.sql.SQLException;
import java.sql.PreparedStatement;
import java.util.ArrayList;
import java.util.List;

import uk.co.oliwali.HawkEye.entry.DataEntry;
import uk.co.oliwali.HawkEye.util.Config;
import uk.co.oliwali.HawkEye.util.Util;

public class DeleteEntry implements Runnable {

	private final List<Integer> ids = new ArrayList<Integer>();
	private static final int DELETE_BATCH_SIZE = 500;
	private static final int MAX_ATTEMPTS = 8;

	public DeleteEntry(Integer id) {
		ids.add(id);
	}
	public DeleteEntry(DataEntry entry) {
		ids.add(entry.getDataId());
	}
	public DeleteEntry(List<?> entries) {
		for (int i = 0; i < entries.size(); i++) {
			if (entries.get(i) instanceof DataEntry)
				ids.add(((DataEntry)(entries.get(i))).getDataId());
			else ids.add((Integer)entries.get(i));
		}
	}

	public void run() {
		for (int attempt = 1; attempt <= (DataManager.isSqliteBackend() ? MAX_ATTEMPTS : 1); attempt++) {
			JDCConnection conn = null;
			PreparedStatement stmnt = null;
			try {
				conn = DataManager.getConnection();
				if (conn == null)
					throw new SQLException("Unable to acquire database connection");

				conn.setAutoCommit(false);
				stmnt = conn.prepareStatement("DELETE FROM `" + Config.DbHawkEyeTable + "` WHERE `data_id` = ?");

				int queued = 0;
				for (Integer id : ids) {
					stmnt.setInt(1, id);
					stmnt.addBatch();
					queued++;
					if (queued >= DELETE_BATCH_SIZE) {
						stmnt.executeBatch();
						queued = 0;
					}
				}
				if (queued > 0)
					stmnt.executeBatch();

				conn.commit();
				return;
			} catch (SQLException ex) {
				try {
					if (conn != null)
						conn.rollback();
				} catch (SQLException ignored) { }

				if (DataManager.isSqliteBackend() && DataManager.isSqliteBusy(ex) && attempt < MAX_ATTEMPTS) {
					DataManager.sleepQuietly(75L * attempt);
					continue;
				}

				Util.severe("Unable to delete data entries from database: " + ex);
				return;
			} finally {
				try {
					if (stmnt != null)
						stmnt.close();
				} catch (SQLException ignored) { }
				if (conn != null)
					conn.close();
			}
		}
	}

}
