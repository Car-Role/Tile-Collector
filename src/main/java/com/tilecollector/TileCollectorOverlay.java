package com.tilecollector;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Polygon;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.Constants;
import net.runelite.api.Perspective;
import net.runelite.api.Player;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

public class TileCollectorOverlay extends Overlay
{
	private final Client client;
	private final TileCollectorPlugin plugin;
	private final TileCollectorConfig config;

	@Inject
	private TileCollectorOverlay(Client client, TileCollectorPlugin plugin, TileCollectorConfig config)
	{
		this.client = client;
		this.plugin = plugin;
		this.config = config;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_SCENE);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		Color fill = config.fillTiles() ? config.highlightColor() : null;
		Color border = config.showBorder() ? config.borderColor() : null;
		Player player = client.getLocalPlayer();
		if (config.potatoMode() || player == null || fill == null && border == null)
		{
			return null;
		}

		WorldView worldView = player.getWorldView();
		LocalPoint location = player.getLocalLocation();
		if (!worldView.isTopLevel() || location == null || !plugin.getReachableArea().isFor(worldView, worldView.getPlane()))
		{
			return null;
		}

		graphics.setStroke(new BasicStroke(config.borderWidth()));

		// Only look at tiles in range, instead of measuring the distance to every tile
		int range = config.maxRenderDistance() > 0 ? config.maxRenderDistance() : Constants.SCENE_SIZE;
		int minX = Math.max(0, location.getSceneX() - range);
		int maxX = Math.min(Constants.SCENE_SIZE - 1, location.getSceneX() + range);
		int minY = Math.max(0, location.getSceneY() - range);
		int maxY = Math.min(Constants.SCENE_SIZE - 1, location.getSceneY() + range);
		for (int x = minX; x <= maxX; x++)
		{
			for (int y = minY; y <= maxY; y++)
			{
				WorldPoint tile = plugin.getReachableArea().get(x, y);
				if (tile != null && !plugin.getVisitedTiles().contains(tile))
				{
					renderTile(graphics, LocalPoint.fromScene(x, y, worldView), fill, border);
				}
			}
		}
		return null;
	}

	private void renderTile(Graphics2D graphics, LocalPoint tile, Color fill, Color border)
	{
		Polygon polygon = Perspective.getCanvasTilePoly(client, tile);
		if (polygon == null)
		{
			return;
		}

		if (fill != null)
		{
			graphics.setColor(fill);
			graphics.fillPolygon(polygon);
		}
		if (border != null)
		{
			graphics.setColor(border);
			graphics.drawPolygon(polygon);
		}
	}
}
