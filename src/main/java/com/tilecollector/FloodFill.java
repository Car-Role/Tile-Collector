package com.tilecollector;

import java.util.ArrayDeque;
import java.util.Queue;

/**
 * Finds the tiles that can be walked to from a starting tile.
 */
final class FloodFill
{
	static final int BLOCK_NORTH = 0x2;
	static final int BLOCK_EAST = 0x8;
	static final int BLOCK_SOUTH = 0x20;
	static final int BLOCK_WEST = 0x80;
	static final int BLOCK_FULL = 0x100 // object
		| 0x40000 // floor decoration
		| 0x200000; // floor

	private static final int[] DX = {0, 0, 1, -1};
	private static final int[] DY = {1, -1, 0, 0};
	private static final int[] LEAVE = {BLOCK_NORTH, BLOCK_SOUTH, BLOCK_EAST, BLOCK_WEST};
	private static final int[] ENTER = {BLOCK_SOUTH, BLOCK_NORTH, BLOCK_WEST, BLOCK_EAST};

	private FloodFill()
	{
	}

	interface TileTest
	{
		boolean test(int x, int y);
	}

	/**
	 * Only steps north, south, east and west. That finds every tile, because the game
	 * allows a diagonal step only where both straight steps are open too.
	 *
	 * @param flags the collision flags of the plane
	 * @param exists whether there is ground at a tile
	 * @return the tiles that can be reached. Always has the starting tile, because
	 * whoever stands there got there somehow
	 */
	static boolean[][] from(int startX, int startY, int[][] flags, TileTest exists)
	{
		boolean[][] reached = new boolean[flags.length][flags[0].length];
		if (startX < 0 || startY < 0 || startX >= reached.length || startY >= reached[0].length)
		{
			return reached;
		}

		Queue<int[]> queue = new ArrayDeque<>();
		reached[startX][startY] = true;
		queue.add(new int[]{startX, startY});

		while (!queue.isEmpty())
		{
			int[] tile = queue.poll();
			for (int i = 0; i < DX.length; i++)
			{
				int x = tile[0] + DX[i];
				int y = tile[1] + DY[i];
				if (x < 0 || y < 0 || x >= reached.length || y >= reached[0].length || reached[x][y])
				{
					continue;
				}

				if ((flags[tile[0]][tile[1]] & LEAVE[i]) == 0
					&& (flags[x][y] & (ENTER[i] | BLOCK_FULL)) == 0
					&& exists.test(x, y))
				{
					reached[x][y] = true;
					queue.add(new int[]{x, y});
				}
			}
		}
		return reached;
	}
}
