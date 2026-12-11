package com.goosewaremc.spheresofinfluencefortowny.utils;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.palmergames.bukkit.config.CommentedConfiguration;
import com.palmergames.bukkit.towny.Towny;
import com.palmergames.bukkit.towny.permissions.TownyPerms;

/**
 * Changes to Towny's townyperms.yml.
 */
public final class TownyPermsUtil {

	/** The townyperms.yml groups which get the subvert permission on a fresh install. */
	private static final List<String> SUBVERT_PERMISSION_GROUPS = List.of("nations.king", "nations.ranks.assistant");

	private TownyPermsUtil() {}

	/**
	 * Give the subvert permission to nation kings and assistants in townyperms.yml, then reload Towny's permissions.
	 * Groups which do not exist, or which already have the permission, are left alone.
	 * Only called on a fresh install, so an admin who removes the permission later is not overridden.
	 */
	public static void addSubvertPermissionToNationLeaders(Logger logger) {
		try {
			CommentedConfiguration townyPerms = TownyPerms.getTownyPermsFile();
			List<String> updatedGroups = new ArrayList<>();
			for (String group : SUBVERT_PERMISSION_GROUPS) {
				if (!townyPerms.contains(group))
					continue;
				List<String> nodes = new ArrayList<>(townyPerms.getStringList(group));
				if (nodes.contains(SubversionUtils.SUBVERT_PERMISSION))
					continue;
				nodes.add(SubversionUtils.SUBVERT_PERMISSION);
				townyPerms.set(group, nodes);
				updatedGroups.add(group);
			}
			if (updatedGroups.isEmpty())
				return;

			townyPerms.save();
			Towny.getPlugin().loadPermissions(true);
			logger.info("Fresh install: added " + SubversionUtils.SUBVERT_PERMISSION + " to " + String.join(" and ", updatedGroups) + " in Towny's townyperms.yml.");
		} catch (Exception e) {
			logger.log(Level.WARNING, "Could not add " + SubversionUtils.SUBVERT_PERMISSION + " to Towny's townyperms.yml. Add it by hand to the nation ranks which should be able to subvert towns.", e);
		}
	}
}
