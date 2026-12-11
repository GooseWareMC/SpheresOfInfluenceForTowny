package com.goosewaremc.spheresofinfluencefortowny.events;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.jetbrains.annotations.Nullable;

import com.gmail.goosius.siegewar.enums.SiegeType;
import com.gmail.goosius.siegewar.events.PreSiegeCampEvent;
import com.gmail.goosius.siegewar.events.PreSiegeWarStartEvent;
import com.gmail.goosius.siegewar.events.PreSubvertTownEvent;
import com.goosewaremc.spheresofinfluencefortowny.utils.ConfigUtil;
import com.goosewaremc.spheresofinfluencefortowny.utils.LoyaltyUtils;
import com.goosewaremc.spheresofinfluencefortowny.utils.SubversionUtils;
import com.palmergames.bukkit.towny.object.Nation;
import com.palmergames.bukkit.towny.object.Town;
import com.palmergames.bukkit.towny.object.Translatable;

/**
 * Adjusts SiegeWar to this plugin. Only registered if SiegeWar is installed.
 *
 * - If this plugin's subversion is enabled, towns are only subverted with /soi subvert, so SiegeWar's peaceful subversion is stopped.
 *   If it is disabled, SiegeWar's peaceful subversion works as normal.
 * - If this plugin's subversion is enabled, an occupied town can only revolt once its loyalty to the occupier
 *   has dropped below the subversion threshold. If it is disabled, revolts work as normal.
 *
 * Messages given to SiegeWar are shown as plain text, so they must not contain colour tags.
 */
public class SiegeWarEventHandlers implements Listener {

	@EventHandler(priority = EventPriority.HIGHEST)
	public void onPreSubvertTown(PreSubvertTownEvent event) {
		if (!ConfigUtil.isSubversionEnabled())
			return;
		event.setCancelled(true);
		event.setCancellationMsg(Translatable.of("soi_msg_err_use_soi_subvert").forLocale(event.getPlayer()));
	}

	/*
	 * Checked when the revolt banner is placed, before any siege assembly.
	 * The event does not say who placed the banner, so the message is in the server's default language.
	 */
	@EventHandler(priority = EventPriority.HIGHEST)
	public void onPreSiegeCamp(PreSiegeCampEvent event) {
		Translatable message = getRevoltBlockedMessage(event.getSiegeType(), event.getTargetTown());
		if (message == null)
			return;
		event.setCancelled(true);
		event.setCancellationMsg(message.defaultLocale());
	}

	/*
	 * Checked again when the siege is about to start, in case loyalty has risen during the siege assembly.
	 */
	@EventHandler(priority = EventPriority.HIGHEST)
	public void onPreSiegeWarStart(PreSiegeWarStartEvent event) {
		Translatable message = getRevoltBlockedMessage(event.getSiegeType(), event.getTargetTown());
		if (message == null)
			return;
		event.setCancelled(true);
		event.setCancellationMsg(message.forLocale(event.getSiegeStarter()));
	}

	/**
	 * @return why the siege may not start, or null if it may.
	 */
	@Nullable
	private static Translatable getRevoltBlockedMessage(SiegeType siegeType, Town town) {
		if (!ConfigUtil.isSubversionEnabled() || siegeType != SiegeType.REVOLT)
			return null;
		Nation occupier = town.getNationOrNull();
		if (occupier == null || !SubversionUtils.hasReachedSubversionThreshold(town, occupier))
			return null;
		return Translatable.of("soi_msg_err_revolt_loyalty_too_high",
				occupier.getName().replace('_', ' '), LoyaltyUtils.formatPercent(ConfigUtil.getSubversionThreshold()));
	}
}
