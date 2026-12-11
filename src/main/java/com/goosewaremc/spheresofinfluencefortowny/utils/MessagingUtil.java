package com.goosewaremc.spheresofinfluencefortowny.utils;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import com.palmergames.bukkit.towny.TownyMessaging;
import com.palmergames.bukkit.towny.object.Translatable;

/**
 * Sends this plugin's messages, with its own [SpheresOfInfluence] prefix,
 * translated to each receiver's language.
 */
public final class MessagingUtil {

	private MessagingUtil() {}

	public static void sendMsg(CommandSender sender, Translatable message) {
		send(sender, "<white>", message);
	}

	public static void sendErrorMsg(CommandSender sender, Translatable message) {
		send(sender, "<red>", message);
	}

	/** Sends a message to every online player, and to the console. */
	public static void sendGlobalMsg(Translatable message) {
		send(Bukkit.getConsoleSender(), "<white>", message);
		for (Player player : Bukkit.getOnlinePlayers())
			send(player, "<white>", message);
	}

	private static void send(CommandSender sender, String colour, Translatable message) {
		if (sender == null)
			return;
		TownyMessaging.sendMessage(sender, Translatable.of("soi_plugin_prefix").forLocale(sender) + colour + message.forLocale(sender));
	}
}
