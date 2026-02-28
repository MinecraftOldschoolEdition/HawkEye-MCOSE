package uk.co.oliwali.HawkEye.callbacks;

import java.util.List;

import org.bukkit.command.CommandSender;
import org.bukkit.plugin.Plugin;

import uk.co.oliwali.HawkEye.HawkEye;
import uk.co.oliwali.HawkEye.PlayerSession;
import uk.co.oliwali.HawkEye.Rollback;
import uk.co.oliwali.HawkEye.Rollback.RollbackType;
import uk.co.oliwali.HawkEye.database.SearchQuery.SearchError;
import uk.co.oliwali.HawkEye.entry.DataEntry;
import uk.co.oliwali.HawkEye.util.Util;

/**
 * Implementation of BaseCallback for use in rollback commands
 * @author oliverw92
 */
public class RollbackCallback extends BaseCallback {

	private final PlayerSession session;
	private final CommandSender sender;
	private final RollbackType type;

	public RollbackCallback(PlayerSession session, RollbackType type) {
		this.type = type;
		this.session = session;
		sender = session.getSender();
		Util.sendMessage(sender, "&cSearching for matching results to rollback...");
	}

	@Override
	public void execute() {
		final List<DataEntry> resultSnapshot = results;
		try {
			Plugin plugin = HawkEye.server.getPluginManager().getPlugin("HawkEye");
			if (plugin == null) {
				Util.severe("Unable to start rollback: HawkEye plugin instance not found");
				Util.sendMessage(session.getSender(), "&cRollback failed to start");
				return;
			}
			HawkEye.server.getScheduler().scheduleSyncDelayedTask(plugin, new Runnable() {
				public void run() {
					session.setRollbackResults(resultSnapshot);
					new Rollback(type, session);
				}
			});
		} catch (Throwable ex) {
			Util.severe("Unable to dispatch rollback to main thread: " + ex);
			Util.sendMessage(session.getSender(), "&cRollback failed to start; check console");
		}
	}

	@Override
	public void error(SearchError error, String message) {
		Util.sendMessage(session.getSender(), message);
	}

}
