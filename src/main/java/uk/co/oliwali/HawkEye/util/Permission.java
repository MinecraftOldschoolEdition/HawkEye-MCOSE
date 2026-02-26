package uk.co.oliwali.HawkEye.util;

import java.lang.reflect.Method;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.RegisteredServiceProvider;

import uk.co.oliwali.HawkEye.HawkEye;

/**
 * Permissions handler for HawkEye
 * Supports multiple permissions systems
 * @author oliverw92
 */
public class Permission {

	private static PermissionPlugin handler = PermissionPlugin.BUKKITPERMS;
	private static net.milkbowl.vault.permission.Permission vaultPermissions;
	private static Object legacyPermissionsHandler;
	private static Object permissionsExManager;

	/**
	 * Check permissions plugins, deciding which one to use
	 * @param instance
	 */
	public Permission(HawkEye instance) {
		PluginManager pm = Bukkit.getServer().getPluginManager();

		if (pm.isPluginEnabled("Vault")) {
			RegisteredServiceProvider<net.milkbowl.vault.permission.Permission> rsp = Bukkit.getServer().getServicesManager().getRegistration(net.milkbowl.vault.permission.Permission.class);
			if (rsp != null) {
				vaultPermissions = rsp.getProvider();
				if (vaultPermissions != null) {
					handler = PermissionPlugin.VAULT;
					Util.info("Using " + vaultPermissions.getName() + " for user permissions");
					return;
				}
			}
		}

		if (pm.isPluginEnabled("PermissionsEx")) {
			try {
				Class<?> permissionsExClass = Class.forName("ru.tehkode.permissions.bukkit.PermissionsEx");
				Method getPermissionManager = permissionsExClass.getMethod("getPermissionManager");
				permissionsExManager = getPermissionManager.invoke(null);
				if (permissionsExManager != null) {
					handler = PermissionPlugin.PERMISSIONSEX;
					Util.info("Using PermissionsEx for user permissions");
					return;
				}
			} catch (Exception ignored) {
			}
		}

		if (pm.isPluginEnabled("Permissions")) {
			try {
				Plugin permissionsPlugin = pm.getPlugin("Permissions");
				if (permissionsPlugin != null) {
					Method getHandler = permissionsPlugin.getClass().getMethod("getHandler");
					legacyPermissionsHandler = getHandler.invoke(permissionsPlugin);
					if (legacyPermissionsHandler != null) {
						handler = PermissionPlugin.PERMISSIONS;
						Util.info("Using Permissions for user permissions");
						return;
					}
				}
			} catch (Exception ignored) {
			}
		}

		Util.info("No permission handler detected, defaulting to superperms");
	}

	/**
	 * Private method for checking a users permission level.
	 * Permission checks from other classes should go through a separate method for each node.
	 * @param sender
	 * @param node
	 * @return true if the user has permission, false if not
	 */
	private static boolean hasPermission(CommandSender sender, String node) {
		if (!(sender instanceof Player))
			return true;
		Player player = (Player)sender;
		// On bare superperms fallback (no external permission plugin), treat OP as fully trusted.
		if (player.isOp() && (Config.OpPermissions || handler == PermissionPlugin.BUKKITPERMS))
			return true;
		switch (handler) {
			case VAULT:
				return vaultPermissions != null && vaultPermissions.has(player, node);
			case PERMISSIONSEX:
				return invokeBoolean(permissionsExManager, "has", new Class<?>[]{ Player.class, String.class }, new Object[]{ player, node });
			case PERMISSIONS:
				return invokeBoolean(legacyPermissionsHandler, "has", new Class<?>[]{ Player.class, String.class }, new Object[]{ player, node });
			case BUKKITPERMS:
				return player.hasPermission(node);
		}
		return false;
	}

	private static boolean invokeBoolean(Object target, String methodName, Class<?>[] parameterTypes, Object[] args) {
		if (target == null)
			return false;
		try {
			Method method = target.getClass().getMethod(methodName, parameterTypes);
			Object result = method.invoke(target, args);
			return result instanceof Boolean ? ((Boolean) result).booleanValue() : false;
		} catch (Exception ignored) {
			return false;
		}
	}

	private static Object invokeObject(Object target, String methodName, Class<?>[] parameterTypes, Object[] args) {
		if (target == null)
			return null;
		try {
			Method method = target.getClass().getMethod(methodName, parameterTypes);
			return method.invoke(target, args);
		} catch (Exception ignored) {
			return null;
		}
	}

	/**
	 * Permission to view different pages
	 * @param player
	 * @return
	 */
	public static boolean page(CommandSender player) {
		return hasPermission(player, "hawkeye.page");
	}

	/**
	 * Permission to search the logs
	 * @param player
	 * @return
	 */
	public static boolean search(CommandSender player) {
		return hasPermission(player, "hawkeye.search");
	}

	/**
	 * Permission to search a specific data type
	 * @param player
	 * @return
	 */
	public static boolean searchType(CommandSender player, String type) {
		return hasPermission(player, "hawkeye.search." + type.toLowerCase());
	}

	/**
	 * Permission to teleport to the location of a result
	 * @param player
	 * @return
	 */
	public static boolean tpTo(CommandSender player) {
		return hasPermission(player, "hawkeye.tpto");
	}

	/**
	 * Permission to use the rollback command
	 * @param player
	 * @return
	 */
	public static boolean rollback(CommandSender player) {
		return hasPermission(player, "hawkeye.rollback");
	}

	/**
	 * Permission to the hawkeye tool
	 * @param player
	 * @return
	 */
	public static boolean tool(CommandSender player) {
		return hasPermission(player, "hawkeye.tool");
	}

	/**
	 * Permission to be notified of rule breaks
	 * @param player
	 * @return
	 */
	public static boolean notify(CommandSender player) {
		return hasPermission(player, "hawkeye.notify");
	}

	/**
	 * Permission to preview rollbacks
	 * @param player
	 * @return
	 */
	public static boolean preview(CommandSender player) {
		return hasPermission(player, "hawkeye.preview");
	}

    /**
     * Permission to bind a tool
     * @param player
     * @return
     */
	public static boolean toolBind(CommandSender player) {
		return hasPermission(player, "hawkeye.tool.bind");
	}

	/**
	 * Permission to rebuild
	 * @param player
	 * @return
	 */
	public static boolean rebuild(CommandSender player) {
		return hasPermission(player, "hawkeye.rebuild");
	}

	/**
	 * Permission to delete entires
	 * @param player
	 * @return
	 */
	public static boolean delete(CommandSender player) {
		return hasPermission(player, "hawkeye.delete");
	}

	/**
	 * Check if a player is in a group
	 * @param world
	 * @param player
	 * @param group
	 * @return
	 */
	public static boolean inGroup(World world, Player player, String group) {
		return inGroup(world.getName(), player.getName(), group);
	}
	public static boolean inGroup(String world, String player, String group) {
		switch (handler) {
			case VAULT:
				return vaultPermissions != null && vaultPermissions.playerInGroup(world, player, group);
			case PERMISSIONSEX:
				Object user = invokeObject(permissionsExManager, "getUser", new Class<?>[]{ String.class }, new Object[]{ player });
				if (user == null) {
					Player bukkitPlayer = Bukkit.getPlayer(player);
					if (bukkitPlayer != null) {
						user = invokeObject(permissionsExManager, "getUser", new Class<?>[]{ Player.class }, new Object[]{ bukkitPlayer });
					}
				}
				return invokeBoolean(user, "inGroup", new Class<?>[]{ String.class }, new Object[]{ group });
			case PERMISSIONS:
				return invokeBoolean(legacyPermissionsHandler, "inGroup", new Class<?>[]{ String.class, String.class, String.class }, new Object[]{ world, player, group });
		}
		return false;
	}

	/**
	 * Enumeration containing supported permission systems
	 * @author oliverw92
	 */
	private enum PermissionPlugin {
		VAULT,
		PERMISSIONSEX,
		PERMISSIONS,
		BUKKITPERMS
	}

}
