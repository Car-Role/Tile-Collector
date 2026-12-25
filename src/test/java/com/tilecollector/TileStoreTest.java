package com.tilecollector;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import java.io.IOException;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import net.runelite.api.coords.WorldPoint;
import org.junit.Test;

public class TileStoreTest
{
	@Test
	public void keepsTilesThroughSaveAndLoad() throws IOException
	{
		Random random = new Random(1);
		Set<WorldPoint> expected = new HashSet<>();
		TileStore store = new TileStore();
		for (int i = 0; i < 50_000; i++)
		{
			WorldPoint tile = new WorldPoint(random.nextInt(16384), random.nextInt(16384), random.nextInt(4));
			assertEquals(expected.add(tile), store.add(tile));
		}

		TileStore loaded = new TileStore();
		loaded.addEncoded(store.encodeIfChanged());
		assertEquals(expected.size(), loaded.size());
		for (WorldPoint tile : expected)
		{
			assertTrue(loaded.contains(tile));
		}
		assertFalse(loaded.contains(new WorldPoint(3200, 20000, 0)));
	}

	@Test
	public void readsTilesOfTheFirstVersion()
	{
		TileStore store = new TileStore();
		assertEquals(2, store.addLegacy("3200,3201,0;3200,3201,1;broken;1,x,0;;3202,3201,0"));
		assertEquals(3, store.size());
		assertTrue(store.contains(new WorldPoint(3200, 3201, 1)));
	}

	@Test
	public void largeCollectionStaysBelowSyncLimit()
	{
		// RuneLite's servers have refused config values of 262,144 characters or more
		TileStore store = new TileStore();
		StringBuilder legacy = new StringBuilder();
		Random random = new Random(1);
		for (int x = 2944; x < 3344; x++)
		{
			for (int y = 3136; y < 3536; y++)
			{
				if (random.nextInt(4) != 0)
				{
					store.add(new WorldPoint(x, y, 0));
					legacy.append(x).append(',').append(y).append(",0;");
				}
			}
		}
		assertTrue(store.size() > 100_000);
		assertTrue(legacy.length() > 1_000_000);
		assertTrue(store.encodeIfChanged().length() < 40_000);
	}

	@Test
	public void savesOnlyAfterAChange()
	{
		TileStore store = new TileStore();
		assertNull(store.encodeIfChanged());
		store.add(new WorldPoint(1, 2, 0));
		assertNotNull(store.encodeIfChanged());
		store.add(new WorldPoint(1, 2, 0));
		assertNull(store.encodeIfChanged());
	}

	@Test
	public void damagedDataAddsNothing()
	{
		TileStore store = new TileStore();
		store.add(new WorldPoint(1, 2, 0));
		String half = store.encodeIfChanged().substring(0, 20);
		for (String bad : new String[]{"", "not base64!", half})
		{
			try
			{
				store.addEncoded(bad);
				fail(bad);
			}
			catch (IOException expected)
			{
				assertEquals(1, store.size());
			}
		}
	}
}
