package com.goosewaremc.spheresofinfluencefortowny.command;

import java.util.List;
import java.util.Locale;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import com.goosewaremc.spheresofinfluencefortowny.utils.ConfigUtil;
import com.goosewaremc.spheresofinfluencefortowny.utils.LoyaltyUtils;
import com.goosewaremc.spheresofinfluencefortowny.utils.SubversionUtils;
import com.palmergames.bukkit.towny.TownyAPI;
import com.goosewaremc.spheresofinfluencefortowny.utils.MessagingUtil;
import com.palmergames.bukkit.towny.TownyUniverse;
import com.palmergames.bukkit.towny.object.Nation;
import com.palmergames.bukkit.towny.object.Resident;
import com.palmergames.bukkit.towny.object.Town;
import com.palmergames.bukkit.towny.object.Translatable;

/**
 * /soi subvert &lt;town&gt;
 */
public class SoiCommand implements TabExecutor {

	private static final List<String> SUBCOMMANDS = List.of("subvert");

	@Override
	public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, String[] args) {
		String subcommand = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
		switch (subcommand) {
			case "" -> sendHelp(sender, label);
			case "subvert" -> subvert(sender, args);
			default -> MessagingUtil.sendErrorMsg(sender, Translatable.of("soi_msg_err_unknown_subcommand"));
		}
		return true;
	}

	private static void subvert(CommandSender sender, String[] args) {
		if (!(sender instanceof Player player)) {
			MessagingUtil.sendErrorMsg(sender, Translatable.of("soi_msg_err_players_only"));
			return;
		}
		if (!ConfigUtil.isSubversionEnabled()) {
			MessagingUtil.sendErrorMsg(player, Translatable.of("soi_msg_err_subversion_disabled"));
			return;
		}
		if (!player.hasPermission(SubversionUtils.SUBVERT_PERMISSION)) {
			MessagingUtil.sendErrorMsg(player, Translatable.of("soia_msg_err_no_permission"));
			return;
		}
		if (args.length != 2) {
			MessagingUtil.sendErrorMsg(player, Translatable.of("soi_msg_err_subvert_usage"));
			return;
		}

		Resident resident = TownyAPI.getInstance().getResident(player);
		Nation nation = resident == null ? null : resident.getNationOrNull();
		if (nation == null) {
			MessagingUtil.sendErrorMsg(player, Translatable.of("soi_msg_err_no_nation"));
			return;
		}
		Town town = TownyUniverse.getInstance().getTown(args[1]);
		if (town == null) {
			MessagingUtil.sendErrorMsg(player, Translatable.of("soi_msg_err_unknown_town", args[1]));
			return;
		}
		String townName = town.getName().replace('_', ' ');
		if (nation.equals(town.getNationOrNull())) {
			MessagingUtil.sendErrorMsg(player, Translatable.of("soi_msg_err_town_already_in_nation", townName));
			return;
		}
		if (town.isCapital()) {
			MessagingUtil.sendErrorMsg(player, Translatable.of("soi_msg_err_town_is_capital", townName));
			return;
		}
		if (town.isRuined()) {
			MessagingUtil.sendErrorMsg(player, Translatable.of("soi_msg_err_town_is_ruined", townName));
			return;
		}
		if (!SubversionUtils.hasReachedSubversionThreshold(town, nation)) {
			// Rounded down to 2 decimal places, so it never looks as if the threshold has been reached.
			String loyalty = LoyaltyUtils.formatPercent(Math.floor(SubversionUtils.getLoyaltySharePercent(town, nation) * 100) / 100);
			MessagingUtil.sendErrorMsg(player, Translatable.of("soi_msg_err_not_enough_loyalty",
					townName, loyalty, LoyaltyUtils.formatPercent(ConfigUtil.getSubversionThreshold())));
			return;
		}

		SubversionUtils.subvertTown(town, nation);
	}

	private static void sendHelp(CommandSender sender, String label) {
		MessagingUtil.sendMsg(sender, Translatable.of("soi_help_header"));
		MessagingUtil.sendMsg(sender, Translatable.of("soi_help_subvert", label));
	}

	@Override
	public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, String[] args) {
		if (args.length == 1) {
			String typed = args[0].toLowerCase(Locale.ROOT);
			return SUBCOMMANDS.stream().filter(s -> s.startsWith(typed)).toList();
		}
		if (args.length == 2 && args[0].equalsIgnoreCase("subvert")) {
			String typed = args[1].toLowerCase(Locale.ROOT);
			return TownyUniverse.getInstance().getTowns().stream()
					.map(Town::getName)
					.filter(name -> name.toLowerCase(Locale.ROOT).startsWith(typed))
					.toList();
		}
		return List.of();
	}
}
