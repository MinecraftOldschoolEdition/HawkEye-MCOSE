package uk.co.oliwali.HawkEye.commands;

import uk.co.oliwali.HawkEye.util.Permission;
import uk.co.oliwali.HawkEye.util.Util;

/**
 * Stub command retained for compatibility.
 * WorldEdit-specific rollback integration is disabled for this server build.
 */
public class WorldEditRollbackCommand extends BaseCommand {

	public WorldEditRollbackCommand() {
		name = "werollback";
		argLength = 0;
		usage = "<parameters> <- unsupported on this server build";
	}

	@Override
	public boolean execute() {
		Util.sendMessage(sender, "&cWorldEdit selection rollbacks are not supported on this server build.");
		return true;
	}

	@Override
	public void moreHelp() {
		Util.sendMessage(sender, "&cWorldEdit selection rollbacks are unavailable in this port.");
	}

	@Override
	public boolean permission() {
		return Permission.rollback(sender);
	}
}
