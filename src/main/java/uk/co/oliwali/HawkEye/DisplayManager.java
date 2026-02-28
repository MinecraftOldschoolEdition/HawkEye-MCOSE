package uk.co.oliwali.HawkEye;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.List;

import org.bukkit.Material;
import org.bukkit.command.CommandSender;

import uk.co.oliwali.HawkEye.entry.DataEntry;
import uk.co.oliwali.HawkEye.util.Util;
import uk.co.oliwali.HawkEye.util.Util.CustomColor;

/**
 * Manages displaying of search results. Includes utilities for handling pages of results
 * @author oliverw92
 */
public class DisplayManager {

	private static final int MAX_RESULTS_PER_PAGE = 5;
	private static final int MAX_LINE_VISIBLE = 56;
	private static final DecimalFormat COORD_FORMAT = new DecimalFormat("0.##");

	/**
	 * Displays a page of data from the specified {@link PlayerSession} search results.
	 * Contains appropriate methods for detecing errors e.g. no results
	 * @param session {@link PlayerSession}
	 * @param page page number to display
	 */
	public static void displayPage(PlayerSession session, int page) {

		//Check if any results are found
		List<DataEntry> results = session.getSearchResults();
		if (results == null || results.size() == 0) {
			Util.sendMessage(session.getSender(), "&cNo results found");
			return;
		}

		//Work out max pages. Return if page is higher than max pages
		int maxLines = MAX_RESULTS_PER_PAGE;
		int maxPages = (int)Math.ceil((double)results.size() / maxLines);
		if (page > maxPages || page < 1)
			return;

		//Begin displaying page
		Util.sendMessage(session.getSender(), "&8--------------------- &7Page (&c" + page + "&7/&c" + maxPages + "&7) &8--------------------" + (maxPages < 9?"-":""));

		for (int i = (page-1) * maxLines; i < ((page-1) * maxLines) + maxLines; i++) {
			if (i == results.size())
				break;
			DataEntry entry = results.get(i);

			sendLine(session.getSender(), formatHeaderLine(entry));
			sendLine(session.getSender(), formatLocationLine(entry));
			sendLine(session.getSender(), formatDataLine(entry));
		}
		Util.sendMessage(session.getSender(), "&8-----------------------------------------------------");
		return;
	}

	/**
	 * Handler for sending a result. Converts to multiple lines if it is too long
	 * @param sender {@link CommandSender} to send result to
	 * @param line text to send
	 */
	public static void sendLine(CommandSender sender, String line) {
		if (line == null)
			line = "";
		List<String> wrapped = wrapLine(line, MAX_LINE_VISIBLE);
		CustomColor lastColor = CustomColor.WHITE;
		for (String str : wrapped) {
			String output = lastColor.getCustom() + str;
			Util.sendMessage(sender, "&8| " + output);
			lastColor = Util.getLastColor(output);
		}
	}

	private static String formatHeaderLine(DataEntry entry) {
		String date = entry.getDate();
		if (date != null && date.length() > 5)
			date = date.substring(5);
		String action = entry.getType().getConfigName().replace('-', ' ');
		return "&c#" + entry.getDataId() + " &8| &7" + date + " &8| &c" + entry.getPlayer() + " &8| &7" + action;
	}

	private static String formatLocationLine(DataEntry entry) {
		return " &8-> &cLoc:&7 " + entry.getWorld() + " &8(&7" + formatCoord(entry.getX()) + ", " + formatCoord(entry.getY()) + ", " + formatCoord(entry.getZ()) + "&8)";
	}

	private static String formatDataLine(DataEntry entry) {
		String data = entry.getStringData();
		if (data == null || data.trim().length() == 0)
			data = "&7(none)";
		else if (entry.getType() == DataType.OPEN_CONTAINER && Util.isInteger(data.trim())) {
			Material containerType = Material.getMaterial(Integer.parseInt(data.trim()));
			if (containerType != null)
				data = containerType.name().replace('_', ' ');
		}
		return " &8-> &cData:&7 " + data;
	}

	private static String formatCoord(double value) {
		if (Math.abs(value - Math.rint(value)) < 0.000001D)
			return Integer.toString((int)Math.round(value));
		return COORD_FORMAT.format(value);
	}

	private static List<String> wrapLine(String line, int maxVisibleLen) {
		List<String> lines = new ArrayList<String>();
		String[] words = line.split(" ");
		String current = "";

		for (String word : words) {
			if (word.length() == 0)
				continue;
			String candidate = current.length() == 0 ? word : current + " " + word;
			if (current.length() == 0 || visibleLength(candidate) <= maxVisibleLen)
				current = candidate;
			else {
				lines.add(current);
				current = word;
			}
		}

		if (current.length() > 0)
			lines.add(current);
		if (lines.size() == 0)
			lines.add(line);
		return lines;
	}

	private static int visibleLength(String value) {
		int count = 0;
		for (int i = 0; i < value.length(); i++) {
			char c = value.charAt(i);
			if ((c == '&' || c == '\u00A7') && i + 1 < value.length()) {
				i++;
				continue;
			}
			count++;
		}
		return count;
	}

}
