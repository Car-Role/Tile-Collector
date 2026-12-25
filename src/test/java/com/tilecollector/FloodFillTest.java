package com.tilecollector;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class FloodFillTest
{
	private final int[][] flags = new int[5][5];

	private static int count(boolean[][] reached)
	{
		int count = 0;
		for (boolean[] column : reached)
		{
			for (boolean tile : column)
			{
				count += tile ? 1 : 0;
			}
		}
		return count;
	}

	@Test
	public void wallSeparatesTiles()
	{
		// A wall on the east side of column 1, from either side
		for (int y = 0; y < 5; y++)
		{
			flags[1][y] = y % 2 == 0 ? FloodFill.BLOCK_EAST : 0;
			flags[2][y] = y % 2 == 1 ? FloodFill.BLOCK_WEST : 0;
		}
		assertEquals(10, count(FloodFill.from(0, 0, flags, (x, y) -> true)));

		// A gate
		flags[1][2] = 0;
		assertEquals(25, count(FloodFill.from(0, 0, flags, (x, y) -> true)));
	}

	@Test
	public void startsFromABlockedTile()
	{
		flags[2][2] = FloodFill.BLOCK_FULL;
		assertEquals(25, count(FloodFill.from(2, 2, flags, (x, y) -> true)));
		assertFalse(FloodFill.from(0, 0, flags, (x, y) -> true)[2][2]);
	}

	@Test
	public void skipsMissingGround()
	{
		boolean[][] reached = FloodFill.from(0, 0, flags, (x, y) -> x < 2);
		assertTrue(reached[1][4]);
		assertEquals(10, count(reached));
		assertEquals(0, count(FloodFill.from(-1, 9, flags, (x, y) -> true)));
	}

	@Test
	public void findsTheFirstStepOfARun()
	{
		assertArrayEquals(new int[]{1, 0}, TileCollectorPlugin.step(2, 0, false));
		assertArrayEquals(new int[]{-1, 1}, TileCollectorPlugin.step(-2, 2, false));
		assertArrayEquals(new int[]{1, 0}, TileCollectorPlugin.step(2, -1, false));
		assertArrayEquals(new int[]{1, -1}, TileCollectorPlugin.step(2, -1, true));
		assertArrayEquals(new int[]{0, 1}, TileCollectorPlugin.step(0, 2, true));
	}

	@Test
	public void levels()
	{
		assertEquals(1, TileCollectorPanel.getLevelForXP(0));
		assertEquals(2, TileCollectorPanel.getLevelForXP(83));
		assertEquals(99, TileCollectorPanel.getLevelForXP(13_034_431));
		assertEquals(99, TileCollectorPanel.getLevelForXP(200_000_000));
	}
}
