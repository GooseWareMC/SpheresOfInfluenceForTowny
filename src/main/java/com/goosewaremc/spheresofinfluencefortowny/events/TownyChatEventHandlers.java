package com.goosewaremc.spheresofinfluencefortowny.events;

import java.util.HashSet;
import java.util.Set;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.jetbrains.annotations.Nullable;

import com.goosewaremc.spheresofinfluencefortowny.utils.DataUtils;
import com.palmergames.bukkit.TownyChat.Chat;
import com.palmergames.bukkit.TownyChat.channels.Channel;
import com.palmergames.bukkit.TownyChat.channels.channelTypes;
import com.palmergames.bukkit.TownyChat.events.AsyncChatHookEvent;
import com.palmergames.bukkit.towny.TownyAPI;
import com.palmergames.bukkit.towny.object.Nation;
import com.palmergames.bukkit.towny.object.Resident;
import com.palmergames.bukkit.towny.object.Town;

/**
 * Occupied towns keep chatting with their home nation.
 *
 * In the nation and alliance channels, the residents of an occupied town talk and listen as members
 * of their home nation, not of the nation occupying them. Only registered if TownyChat is installed.
 */
public class TownyChatEventHandlers implements Listener {

	/*
	 * TownyChat only fires its AsyncChatHookEvent for channels which are hooked, and by default none are.
	 * So hook the nation and alliance channels, just before TownyChat handles the message.
	 * This is checked on every message, because reloading TownyChat resets its channels.
	 */
	@EventHandler(priority = EventPriority.LOWEST)
	public void onPlayerChat(AsyncPlayerChatEvent event) {
		for (Channel channel : Chat.getTownyChat().getChannelsHandler().getAllChannels().values())
			if (!channel.isHooked() && (channel.getType() == channelTypes.NATION || channel.getType() == channelTypes.ALLIANCE))
				channel.setHooked(true);
	}

	@EventHandler(ignoreCancelled = true)
	public void onChat(AsyncChatHookEvent event) {
		channelTypes type = event.getChannel().getType();
		if (type != channelTypes.NATION && type != channelTypes.ALLIANCE)
			return;

		// Leave the chat alone unless an occupied town is involved.
		Set<Player> players = new HashSet<>(Bukkit.getOnlinePlayers());
		players.add(event.getPlayer());
		if (players.stream().noneMatch(TownyChatEventHandlers::isInOccupiedTownWithHomeNation))
			return;

		Nation senderChatNation = getChatNation(event.getPlayer());
		if (senderChatNation == null)
			return;

		Set<Player> recipients = new HashSet<>();
		for (Player player : players) {
			Nation chatNation = getChatNation(player);
			if (chatNation == null)
				continue;
			if (chatNation.equals(senderChatNation) || (type == channelTypes.ALLIANCE && senderChatNation.hasAlly(chatNation)))
				recipients.add(player);
		}
		event.setRecipients(recipients);
	}

	/**
	 * @return the nation whose nation chat the player belongs to: the home nation if the player's town is occupied
	 *         (and its home nation still exists), otherwise the player's own nation. Null if there is neither.
	 */
	@Nullable
	private static Nation getChatNation(Player player) {
		Town town = getTown(player);
		if (town == null)
			return null;
		Nation homeNation = DataUtils.getHomeNation(town);
		return homeNation != null ? homeNation : town.getNationOrNull();
	}

	private static boolean isInOccupiedTownWithHomeNation(Player player) {
		Town town = getTown(player);
		return town != null && DataUtils.getHomeNation(town) != null;
	}

	@Nullable
	private static Town getTown(Player player) {
		Resident resident = TownyAPI.getInstance().getResident(player);
		return resident == null ? null : resident.getTownOrNull();
	}
}
