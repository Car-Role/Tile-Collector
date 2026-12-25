package com.tilecollector;

import java.util.Arrays;
import net.runelite.api.Client;
import net.runelite.api.CollisionData;
import net.runelite.api.Constants;
import net.runelite.api.Tile;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;

/**
 * The tiles of the loaded scene that the player can walk to, by scene coordinate. Grows
 * while the player stays on the same floor of the same scene, so an area that was open
 * before stays highlighted. Only use on the client thread.
 */
class ReachableArea
{
	private final WorldPoint[][] tiles = new WorldPoint[Constants.SCENE_SIZE][Constants.SCENE_SIZE];
	private int baseX = -1;
	private int baseY = -1;
	private int plane = -1;

	void clear()
	{
		for (WorldPoint[] column : tiles)
		{
			Arrays.fill(column, null);
		}
		baseX = -1;
		baseY = -1;
		plane = -1;
	}

	/**
	 * @return whether this holds the given floor of the loaded scene
	 */
	boolean isFor(WorldView worldView, int plane)
	{
		return baseX == worldView.getBaseX() && baseY == worldView.getBaseY() && this.plane == plane;
	}

	/**
	 * @return the tile's place in the world, or null if it can't be reached
	 */
	WorldPoint get(int sceneX, int sceneY)
	{
		return sceneX < 0 || sceneY < 0 || sceneX >= Constants.SCENE_SIZE || sceneY >= Constants.SCENE_SIZE
			? null : tiles[sceneX][sceneY];
	}

	void scan(Client client, WorldView worldView, int sceneX, int sceneY, int plane)
	{
		if (!isFor(worldView, plane))
		{
			clear();
		}

		CollisionData[] collision = worldView.getCollisionMaps();
		if (collision == null || plane >= collision.length || collision[plane] == null)
		{
			return;
		}

		Tile[][] ground = worldView.getScene().getTiles()[plane];
		boolean[][] reached = FloodFill.from(sceneX, sceneY, collision[plane].getFlags(), (x, y) -> hasGround(ground[x][y]));
		for (int x = 0; x < tiles.length; x++)
		{
			for (int y = 0; y < tiles[x].length; y++)
			{
				if (reached[x][y] && tiles[x][y] == null)
				{
					tiles[x][y] = toWorld(client, worldView, x, y, plane);
				}
			}
		}

		baseX = worldView.getBaseX();
		baseY = worldView.getBaseY();
		this.plane = plane;
	}

	private static boolean hasGround(Tile tile)
	{
		return tile != null
			&& (tile.getSceneTilePaint() != null || tile.getSceneTileModel() != null || tile.getBridge() != null);
	}

	/**
	 * The place of a scene tile in the world. The rooms of an instance, such as a raid or a
	 * house, are copies of map tiles that get different coordinates on every visit. This
	 * returns the tile they are a copy of, so that it counts once.
	 */
	static WorldPoint toWorld(Client client, WorldView worldView, int sceneX, int sceneY, int plane)
	{
		return WorldPoint.fromLocalInstance(client, LocalPoint.fromScene(sceneX, sceneY, worldView), plane);
	}
}
