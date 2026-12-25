package com.tilecollector;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;
import net.runelite.api.coords.WorldPoint;

/**
 * The tiles that have been walked on: one bit per tile, grouped by map region and plane.
 * Safe to use from any thread, because the config is saved off the client thread.
 */
class TileStore
{
	private static final int REGION_BITS = 6;
	private static final int REGION_SIZE = 1 << REGION_BITS;
	private static final int REGION_MASK = REGION_SIZE - 1;

	// region id and plane -> a row of 64 bits for each x in the region
	private final Map<Integer, long[]> regions = new HashMap<>();
	private final Set<Integer> changed = new HashSet<>();
	private int size;

	/**
	 * @return whether the tile is new
	 */
	synchronized boolean add(WorldPoint tile)
	{
		long[] rows = regions.computeIfAbsent(key(tile), k -> new long[REGION_SIZE]);
		int row = tile.getX() & REGION_MASK;
		long bit = 1L << (tile.getY() & REGION_MASK);
		if ((rows[row] & bit) != 0)
		{
			return false;
		}
		rows[row] |= bit;
		size++;
		changed.add(key(tile));
		return true;
	}

	synchronized boolean contains(WorldPoint tile)
	{
		long[] rows = regions.get(key(tile));
		return rows != null && (rows[tile.getX() & REGION_MASK] & 1L << (tile.getY() & REGION_MASK)) != 0;
	}

	synchronized int size()
	{
		return size;
	}

	synchronized void clear()
	{
		regions.clear();
		changed.clear();
		size = 0;
	}

	/**
	 * Regions are saved one by one, so that two clients on the same profile only write the
	 * regions they walked in, and don't undo each other's progress elsewhere.
	 *
	 * @return the regions that changed since the last call, by name
	 */
	synchronized Map<String, String> encodeChanged()
	{
		Map<String, String> encoded = new HashMap<>();
		for (int key : changed)
		{
			encoded.put((key >> 2) + "_" + (key & 3), encode(regions.get(key)));
		}
		changed.clear();
		return encoded;
	}

	private static String encode(long[] rows)
	{
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (DataOutputStream out = new DataOutputStream(new DeflaterOutputStream(bytes)))
		{
			for (long row : rows)
			{
				out.writeLong(row);
			}
		}
		catch (IOException e)
		{
			throw new IllegalStateException(e); // not possible when writing to memory
		}
		return Base64.getEncoder().encodeToString(bytes.toByteArray());
	}

	/**
	 * Adds a region that {@link #encodeChanged()} returned. Nothing is added if it can't be read.
	 */
	synchronized void addEncoded(String name, String encoded) throws IOException
	{
		int key;
		long[] rows = new long[REGION_SIZE];
		try (DataInputStream in = new DataInputStream(new InflaterInputStream(
			new ByteArrayInputStream(Base64.getDecoder().decode(encoded)))))
		{
			String[] parts = name.split("_");
			key = Integer.parseInt(parts[0]) << 2 | Integer.parseInt(parts[1]);
			for (int row = 0; row < REGION_SIZE; row++)
			{
				rows[row] = in.readLong();
			}
		}
		catch (IllegalArgumentException | ArrayIndexOutOfBoundsException e)
		{
			throw new IOException(e);
		}

		long[] own = regions.computeIfAbsent(key, k -> new long[REGION_SIZE]);
		for (int row = 0; row < REGION_SIZE; row++)
		{
			size += Long.bitCount(rows[row] & ~own[row]);
			own[row] |= rows[row];
		}
	}

	/**
	 * Adds the tiles of the "x,y,plane;x,y,plane" text that versions up to 1.0 saved.
	 *
	 * @return the number of entries that could not be read
	 */
	synchronized int addLegacy(String data)
	{
		int unreadable = 0;
		for (String entry : data.split(";"))
		{
			if (entry.isEmpty())
			{
				continue;
			}

			String[] parts = entry.split(",");
			try
			{
				add(new WorldPoint(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2])));
			}
			catch (NumberFormatException | ArrayIndexOutOfBoundsException e)
			{
				unreadable++;
			}
		}
		return unreadable;
	}

	private static int key(WorldPoint tile)
	{
		return tile.getRegionID() << 2 | tile.getPlane();
	}
}
