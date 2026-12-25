package com.tilecollector;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import java.io.IOException;
import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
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
		for (Map.Entry<String, String> region : store.encodeChanged().entrySet())
		{
			loaded.addEncoded(region.getKey(), region.getValue());
		}
		assertTrue(loaded.encodeChanged().isEmpty());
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
	public void savesOnlyChangedRegions()
	{
		TileStore store = new TileStore();
		assertTrue(store.encodeChanged().isEmpty());
		store.add(new WorldPoint(3200, 3200, 0));
		store.add(new WorldPoint(3264, 3200, 1));
		assertEquals(2, store.encodeChanged().size());
		store.add(new WorldPoint(3200, 3200, 0));
		assertTrue(store.encodeChanged().isEmpty());
		store.add(new WorldPoint(3201, 3200, 0));
		assertEquals(Collections.singleton("12850_0"), store.encodeChanged().keySet());
	}

	@Test
	public void regionsStaySmall()
	{
		// RuneLite's servers have refused config values of 262,144 characters or more
		TileStore store = new TileStore();
		Random random = new Random(1);
		for (int x = 2944; x < 3344; x++)
		{
			for (int y = 3136; y < 3536; y++)
			{
				if (random.nextInt(4) != 0)
				{
					store.add(new WorldPoint(x, y, 0));
				}
			}
		}
		assertTrue(store.size() > 100_000);
		int total = 0;
		for (String region : store.encodeChanged().values())
		{
			assertTrue(region.length() < 1_000);
			total += region.length();
		}
		assertTrue(total < 50_000);
	}

	@Test
	public void damagedDataAddsNothing()
	{
		TileStore store = new TileStore();
		store.add(new WorldPoint(3200, 3200, 0));
		String half = store.encodeChanged().get("12850_0").substring(0, 8);
		for (String[] bad : new String[][]{{"1_0", ""}, {"1_0", "not base64!"}, {"1_0", half}, {"x", half}, {"1", half}})
		{
			try
			{
				store.addEncoded(bad[0], bad[1]);
				fail(bad[0] + " " + bad[1]);
			}
			catch (IOException expected)
			{
				assertEquals(1, store.size());
			}
		}
	}
}
