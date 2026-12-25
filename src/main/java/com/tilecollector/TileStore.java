package com.tilecollector;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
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
	private final Map<Integer, long[]> regions = new TreeMap<>();
	private int size;
	private boolean dirty;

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
		dirty = true;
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
		size = 0;
		dirty = false;
	}

	/**
	 * @return the encoded tiles, or null if nothing changed since the last call
	 */
	synchronized String encodeIfChanged()
	{
		if (!dirty)
		{
			return null;
		}
		String encoded = encode();
		dirty = false;
		return encoded;
	}

	private String encode()
	{
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(bytes)))
		{
			out.writeInt(regions.size());
			for (Map.Entry<Integer, long[]> region : regions.entrySet())
			{
				out.writeInt(region.getKey());
				for (long row : region.getValue())
				{
					out.writeLong(row);
				}
			}
		}
		catch (IOException e)
		{
			throw new IllegalStateException(e); // not possible when writing to memory
		}
		return Base64.getEncoder().encodeToString(bytes.toByteArray());
	}

	/**
	 * Adds the tiles of an encoded store. Nothing is added if the data can't be read.
	 */
	synchronized void addEncoded(String encoded) throws IOException
	{
		Map<Integer, long[]> read = new TreeMap<>();
		try (DataInputStream in = new DataInputStream(new GZIPInputStream(
			new ByteArrayInputStream(Base64.getDecoder().decode(encoded)))))
		{
			int count = in.readInt();
			for (int i = 0; i < count; i++)
			{
				int key = in.readInt();
				long[] rows = new long[REGION_SIZE];
				for (int row = 0; row < REGION_SIZE; row++)
				{
					rows[row] = in.readLong();
				}
				read.put(key, rows);
			}
		}
		catch (IllegalArgumentException e)
		{
			throw new IOException(e);
		}

		read.forEach((key, rows) ->
		{
			long[] own = regions.computeIfAbsent(key, k -> new long[REGION_SIZE]);
			for (int row = 0; row < REGION_SIZE; row++)
			{
				long added = rows[row] & ~own[row];
				if (added != 0)
				{
					own[row] |= added;
					size += Long.bitCount(added);
					dirty = true;
				}
			}
		});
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
		return tile.getX() >> REGION_BITS << 16 | tile.getY() >> REGION_BITS << 2 | tile.getPlane();
	}
}
