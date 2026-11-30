package com.gmail.goosius.spheresofinfluencefortowny.command;

import java.util.List;
import java.util.Locale;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.jetbrains.annotations.NotNull;

import com.gmail.goosius.spheresofinfluencefortowny.SphereManager;
import com.gmail.goosius.spheresofinfluencefortowny.SpheresOfInfluenceForTowny;
import com.palmergames.bukkit.towny.TownyMessaging;
import com.palmergames.bukkit.towny.object.Translatable;

/**
 * /soia reload | recalculate
 */
public class SoiaCommand implements TabExecutor {

	private static final List<String> SUBCOMMANDS = List.of("reload", "recalculate");
	private static final String PERMISSION_PREFIX = "spheresofinfluencefortowny.command.admin.";

	@Override
	public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, String[] args) {
		String subcommand = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
		switch (subcommand) {
			case "" -> sendHelp(sender, label);
			case "reload" -> {
				if (!hasPermission(sender, subcommand))
					return true;
				if (SpheresOfInfluenceForTowny.getPlugin().reload())
					TownyMessaging.sendMsg(sender, Translatable.of("soia_msg_reloaded"));
				else
					TownyMessaging.sendErrorMsg(sender, Translatable.of("soia_msg_reload_failed"));
			}
			case "recalculate" -> {
				if (!hasPermission(sender, subcommand))
					return true;
				if (SphereManager.recalculate())
					TownyMessaging.sendMsg(sender, Translatable.of("soia_msg_recalculation_started"));
				else
					TownyMessaging.sendErrorMsg(sender, Translatable.of("soia_msg_recalculation_already_running"));
			}
			default -> TownyMessaging.sendErrorMsg(sender, Translatable.of("soia_msg_err_unknown_subcommand"));
		}
		return true;
	}

	private static boolean hasPermission(CommandSender sender, String subcommand) {
		if (sender.hasPermission(PERMISSION_PREFIX + subcommand))
			return true;
		TownyMessaging.sendErrorMsg(sender, Translatable.of("soia_msg_err_no_permission"));
		return false;
	}

	private static void sendHelp(CommandSender sender, String label) {
		TownyMessaging.sendMsg(sender, Translatable.of("soia_help_header"));
		for (String subcommand : SUBCOMMANDS)
			TownyMessaging.sendMsg(sender, Translatable.of("soia_help_line", label, subcommand,
					Translatable.of("soia_help_" + subcommand)));
	}

	@Override
	public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, String[] args) {
		if (args.length != 1)
			return List.of();
		String typed = args[0].toLowerCase(Locale.ROOT);
		return SUBCOMMANDS.stream().filter(s -> s.startsWith(typed)).toList();
	}
}
