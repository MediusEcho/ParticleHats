package com.mediusecho.particlehats.listeners;

import com.mediusecho.particlehats.ParticleHats;
import com.mediusecho.particlehats.database.type.DatabaseType;
import com.mediusecho.particlehats.database.type.yaml.YamlDatabase;
import com.mediusecho.particlehats.hooks.VanishHook;
import com.mediusecho.particlehats.managers.HookManager;
import com.mediusecho.particlehats.managers.SettingsManager;
import com.mediusecho.particlehats.particles.Hat;
import com.mediusecho.particlehats.particles.HatReference;
import com.mediusecho.particlehats.player.EntityState;
import com.mediusecho.particlehats.player.PlayerState;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerKickEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class ConnectionListener implements Listener {

	private final ParticleHats core;
	private final Set<UUID> savedOnKick = ConcurrentHashMap.newKeySet();
	
	public ConnectionListener (final ParticleHats core)
	{
		this.core = core;
		core.getServer().getPluginManager().registerEvents(this, core);
	}
	
	@EventHandler(priority = EventPriority.MONITOR)
	public void onPlayerJoin (PlayerJoinEvent event)
	{
		Player player = event.getPlayer();
		UUID id = player.getUniqueId();
		savedOnKick.remove(id);

		if (!player.isOnline()) {
			return;
		}

		PlayerState playerState = core.getNewPlayerState(player);
		
		// Load equipped hats
		core.getDatabase().loadPlayerEquippedHats(id, (loadedHats) ->
		{
			if (!player.isOnline() || !core.isCurrentEntityState(id, playerState)) {
				return;
			}

			if (loadedHats instanceof List)
			{
				HookManager hookManager = core.getHookManager();
				VanishHook vanishHook = hookManager != null ? hookManager.getVanishHook() : null;
				boolean vanished = vanishHook != null && vanishHook.isVanished(player);

				@SuppressWarnings("unchecked")
				List<Hat> hats = (List<Hat>)loadedHats;
				for (Hat hat : hats)
				{
					if (vanished) {
						hat.setVanished(true);
					}
					playerState.addHat(hat);
				}
			}
		});
		
		// Load purchased hats
		core.getDatabase().loadPlayerPurchasedHats(id, (purchasedHats) ->
		{
			if (!player.isOnline() || !core.isCurrentEntityState(id, playerState)) {
				return;
			}

			if (purchasedHats instanceof List)
			{
				@SuppressWarnings("unchecked")
				List<HatReference> hats = (List<HatReference>)purchasedHats;
				for (HatReference hat : hats) {
					playerState.addPurchasedHat(hat);
				}
			}
		});
		
		// Load legacy purchased hats
		if (SettingsManager.CHECK_AGAINST_LEGACY_PURCHASES.getBoolean() && core.getDatabaseType() == DatabaseType.YAML)
		{
			YamlDatabase database = (YamlDatabase)core.getDatabase();
			database.loadPlayerLegacyPurchasedHats(id, (legacyHats) ->
			{
				if (!player.isOnline() || !core.isCurrentEntityState(id, playerState)) {
					return;
				}

				if (legacyHats instanceof List)
				{
					@SuppressWarnings("unchecked")
					List<String> hats = (List<String>)legacyHats;
					for (String path : hats) {
						playerState.addLegacyPurchasedHat(path);
					}
				}
			}); 
		}
	}
	
	@EventHandler(priority = EventPriority.MONITOR)
	public void onPlayerQuit (PlayerQuitEvent event)
	{
		Player player = event.getPlayer();
		boolean alreadySaved = savedOnKick.remove(player.getUniqueId());
		handleDisconnect(player, !alreadySaved);
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onPlayerKick (PlayerKickEvent event)
	{
		Player player = event.getPlayer();
		if (handleDisconnect(player, true)) {
			savedOnKick.add(player.getUniqueId());
		}
	}

	private boolean handleDisconnect (Player player, boolean save)
	{
		UUID id = player.getUniqueId();
		EntityState entityState = core.detachEntityState(id);
		if (entityState == null) {
			return false;
		}

		List<Hat> activeHats = new ArrayList<Hat>(entityState.getActiveHats());
		entityState.invalidate();
		entityState.clearActiveHats();

		if (save && entityState instanceof PlayerState) {
			core.getDatabase().savePlayerEquippedHats(id, activeHats);
		}

		return true;
	}
}
