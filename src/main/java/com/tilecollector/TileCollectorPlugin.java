package com.tilecollector;

import com.google.inject.Provides;
import java.awt.image.BufferedImage;
import java.io.IOException;
import javax.inject.Inject;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.Constants;
import net.runelite.api.GameState;
import net.runelite.api.Player;
import net.runelite.api.WorldView;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigSync;
import net.runelite.client.events.ProfileChanged;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.ImageUtil;

@Slf4j
@PluginDescriptor(
	name = "Tile Collector",
	description = "Tracks and highlights tiles you haven't walked on yet",
	tags = {"tiles", "exploration", "map", "tracker"}
)
public class TileCollectorPlugin extends Plugin
{
	// Saved by versions up to 1.0. Still read, and never changed, so no progress is lost
	private static final String LEGACY_TILES_KEY = "visitedTilesData";
	private static final String REGION_KEY_PREFIX = "tiles_";
	private static final String UNREADABLE_KEY_PREFIX = "unreadableTiles_";

	// How often to look for tiles that opened up, for example behind a door
	private static final int SCAN_INTERVAL_TICKS = 5;
	private static final int RUN_DISTANCE = 2;

	@Inject
	private Client client;

	@Inject
	private ClientThread clientThread;

	@Inject
	private TileCollectorConfig config;

	@Inject
	private ConfigManager configManager;

	@Inject
	private OverlayManager overlayManager;

	@Inject
	private TileCollectorOverlay overlay;

	@Inject
	private ClientToolbar clientToolbar;

	@Getter
	private final TileStore visitedTiles = new TileStore();

	@Getter
	private final ReachableArea reachableArea = new ReachableArea();

	private WorldPoint lastPosition;
	private int ticksSinceScan;
	private long loadedProfile;
	private TileCollectorPanel panel;
	private NavigationButton navButton;

	@Override
	protected void startUp()
	{
		loadVisitedTiles();

		panel = new TileCollectorPanel();
		panel.update(visitedTiles.size(), 0, 0);
		BufferedImage icon = ImageUtil.loadImageResource(TileCollectorPlugin.class, "panel_icon.png");
		navButton = NavigationButton.builder()
			.tooltip("Tile Collector")
			.icon(icon)
			.priority(5)
			.panel(panel)
			.build();
		clientToolbar.addNavigation(navButton);
		overlayManager.add(overlay);
	}

	@Override
	protected void shutDown()
	{
		overlayManager.remove(overlay);
		clientToolbar.removeNavigation(navButton);
		saveVisitedTiles();
		clientThread.invoke(this::leaveScene);
	}

	/**
	 * RuneLite posts this right before it writes the config: every few minutes, before a
	 * profile switch, and when the client closes. Saving more often than that would not
	 * reach the disk any sooner.
	 */
	@Subscribe
	public void onConfigSync(ConfigSync event)
	{
		saveVisitedTiles();
	}

	@Subscribe
	public void onProfileChanged(ProfileChanged event)
	{
		loadVisitedTiles();
		clientThread.invoke(this::updatePanel);
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		// Keep the last position: the scene also reloads in the middle of a run
		if (event.getGameState() != GameState.LOGGED_IN)
		{
			reachableArea.clear();
			return;
		}

		// Don't wait for the next tick, or the highlights blink at every scene load
		Player player = client.getLocalPlayer();
		if (player != null && player.getWorldView().isTopLevel())
		{
			WorldView worldView = player.getWorldView();
			WorldPoint position = player.getWorldLocation();
			int sceneX = position.getX() - worldView.getBaseX();
			int sceneY = position.getY() - worldView.getBaseY();
			if (isInScene(sceneX, sceneY))
			{
				updateArea(worldView, sceneX, sceneY, position.getPlane());
			}
		}
	}

	private static boolean isInScene(int sceneX, int sceneY)
	{
		return sceneX >= 0 && sceneY >= 0 && sceneX < Constants.SCENE_SIZE && sceneY < Constants.SCENE_SIZE;
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		Player player = client.getLocalPlayer();
		if (player == null)
		{
			return;
		}

		WorldView worldView = player.getWorldView();
		if (!worldView.isTopLevel())
		{
			// On a boat. Its deck has coordinates of its own that are not part of the map.
			leaveScene();
			return;
		}

		WorldPoint position = player.getWorldLocation();
		int plane = position.getPlane();
		int sceneX = position.getX() - worldView.getBaseX();
		int sceneY = position.getY() - worldView.getBaseY();
		if (!isInScene(sceneX, sceneY))
		{
			return;
		}

		boolean changed = updateArea(worldView, sceneX, sceneY, plane);
		changed |= visitedTiles.add(ReachableArea.toWorld(client, worldView, sceneX, sceneY, plane));

		// Running covers two tiles in a tick. Anything further was a teleport.
		if (lastPosition != null && lastPosition.distanceTo(position) == RUN_DISTANCE)
		{
			changed |= visitedTiles.add(findTileBetween(worldView, lastPosition, position));
		}
		lastPosition = position;

		if (changed)
		{
			updatePanel();
		}
	}

	/**
	 * @return whether the area was scanned again
	 */
	private boolean updateArea(WorldView worldView, int sceneX, int sceneY, int plane)
	{
		if (config.potatoMode())
		{
			reachableArea.clear();
			return false;
		}

		ticksSinceScan++;
		if (ticksSinceScan < SCAN_INTERVAL_TICKS
			&& reachableArea.isFor(worldView, plane)
			&& reachableArea.get(sceneX, sceneY) != null)
		{
			return false;
		}

		ticksSinceScan = 0;
		reachableArea.scan(client, worldView, sceneX, sceneY, plane);
		return true;
	}

	/**
	 * The tile that was passed while running between two tiles. After a run like a chess
	 * knight's move there are two candidates, so take one that can be walked on.
	 */
	private WorldPoint findTileBetween(WorldView worldView, WorldPoint from, WorldPoint to)
	{
		int[] straight = step(to.getX() - from.getX(), to.getY() - from.getY(), false);
		int[] diagonal = step(to.getX() - from.getX(), to.getY() - from.getY(), true);
		int x = from.getX() - worldView.getBaseX();
		int y = from.getY() - worldView.getBaseY();

		int[] step = reachableArea.get(x + straight[0], y + straight[1]) == null
			&& reachableArea.get(x + diagonal[0], y + diagonal[1]) != null ? diagonal : straight;
		return ReachableArea.toWorld(client, worldView, x + step[0], y + step[1], to.getPlane());
	}

	/**
	 * The first of the two steps of a run
	 *
	 * @param diagonalFirst whether a knight's move starts with its diagonal step
	 */
	static int[] step(int dx, int dy, boolean diagonalFirst)
	{
		return new int[]{
			Math.abs(dx) == RUN_DISTANCE || diagonalFirst ? Integer.signum(dx) : 0,
			Math.abs(dy) == RUN_DISTANCE || diagonalFirst ? Integer.signum(dy) : 0
		};
	}

	private void leaveScene()
	{
		reachableArea.clear();
		lastPosition = null;
	}

	private void updatePanel()
	{
		int total = 0;
		int walked = 0;
		for (int x = 0; x < Constants.SCENE_SIZE; x++)
		{
			for (int y = 0; y < Constants.SCENE_SIZE; y++)
			{
				WorldPoint tile = reachableArea.get(x, y);
				if (tile != null)
				{
					total++;
					walked += visitedTiles.contains(tile) ? 1 : 0;
				}
			}
		}
		panel.update(visitedTiles.size(), walked, total);
	}

	// Loading and saving happen on different threads. A save in the middle of a load would
	// write an incomplete collection, so they exclude each other.
	private synchronized void loadVisitedTiles()
	{
		visitedTiles.clear();
		loadedProfile = configManager.getProfile().getId();

		String prefix = TileCollectorConfig.GROUP + "." + REGION_KEY_PREFIX;
		for (String key : configManager.getConfigurationKeys(prefix))
		{
			String region = key.substring(prefix.length());
			String saved = configManager.getConfiguration(TileCollectorConfig.GROUP, REGION_KEY_PREFIX + region);
			if (saved == null)
			{
				continue;
			}

			try
			{
				visitedTiles.addEncoded(region, saved);
			}
			catch (IOException e)
			{
				// Keep a copy, because the next save of the region replaces it
				log.error("Saved tiles of region {} could not be read", region, e);
				configManager.setConfiguration(TileCollectorConfig.GROUP, UNREADABLE_KEY_PREFIX + region, saved);
			}
		}

		String legacy = configManager.getConfiguration(TileCollectorConfig.GROUP, LEGACY_TILES_KEY);
		if (legacy != null)
		{
			int unreadable = visitedTiles.addLegacy(legacy);
			if (unreadable > 0)
			{
				log.warn("Skipped {} saved tiles that could not be read", unreadable);
			}
		}
	}

	private synchronized void saveVisitedTiles()
	{
		// While RuneLite switches profiles, the config is already the new profile's and the
		// tiles are still the old one's
		if (configManager.getProfile().getId() != loadedProfile)
		{
			return;
		}

		visitedTiles.encodeChanged().forEach((region, encoded) ->
			configManager.setConfiguration(TileCollectorConfig.GROUP, REGION_KEY_PREFIX + region, encoded));
	}

	@Provides
	TileCollectorConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(TileCollectorConfig.class);
	}
}
