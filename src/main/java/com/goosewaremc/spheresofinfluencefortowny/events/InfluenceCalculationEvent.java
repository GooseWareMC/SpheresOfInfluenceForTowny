package com.goosewaremc.spheresofinfluencefortowny.events;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import org.bukkit.Bukkit;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

import com.palmergames.bukkit.towny.object.Town;

/**
 * Fired when a town's base influence is calculated, so that other plugins can add to it.
 *
 * It is fired for every town which gives out influence at each hourly update, and also when the town's screen is shown,
 * which can be off the main thread. So listeners should be quick, and should not change anything.
 *
 * WondersOfTheWorldForTowny finds this class and its methods by name, so they must not be renamed or moved.
 */
public class InfluenceCalculationEvent extends Event {

	private static final HandlerList HANDLER_LIST = new HandlerList();

	private final Town town;
	private final Map<String, Double> additions = new LinkedHashMap<>();

	public InfluenceCalculationEvent(Town town) {
		super(!Bukkit.isPrimaryThread());
		this.town = town;
	}

	/** The town which gives out the influence. */
	public Town getTown() {
		return town;
	}

	/**
	 * Add influence, alongside the influence from residents and claims, before any multipliers.
	 *
	 * @param name what the influence comes from, as shown on the town's screen
	 */
	public void addInfluence(String name, double influence) {
		additions.merge(name, influence, Double::sum);
	}

	/** The influence which has been added, by name, in the order it was added. */
	public Map<String, Double> getAdditions() {
		return Collections.unmodifiableMap(additions);
	}

	public static HandlerList getHandlerList() {
		return HANDLER_LIST;
	}

	@NotNull
	@Override
	public HandlerList getHandlers() {
		return HANDLER_LIST;
	}
}
