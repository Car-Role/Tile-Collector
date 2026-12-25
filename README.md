[![ko-fi](https://ko-fi.com/img/githubbutton_sm.svg)](https://ko-fi.com/car_role)
# Tile Collector

A RuneLite plugin that tracks and visualizes every tile you've walked on in Old School RuneScape. Gamifies exploration with an XP-based leveling system inspired by OSRS skills. Watch your level increase in the sidebar!

https://github.com/user-attachments/assets/afd5c318-857c-456b-9ec2-e9d88b88be40

## WARNING

This is a resource-intensive plugin. If you have an old computer, try using "potato mode" or decreasing the render scale in plugin settings.

## Features

- **Visual Tile Highlighting**: Highlights all walkable tiles you haven't visited yet with customizable colors
- **Real-time Tracking**: Automatically marks tiles as visited as you walk through the game
- **XP-Based Leveling System**: Earn XP for each new tile visited, with levels 1-99 following the OSRS XP curve
- **Statistics Panel**: View detailed stats including:
  - Total tiles visited across all of OSRS
  - Current exploration level and XP
  - Progress bar to next level
  - Tiles walked and still to walk in the area around you
- **Flood-Fill Reachability**: Only shows tiles you can actually path to (no inaccessible areas)
- **Potato Mode**: Disable tile rendering to save system resources while still tracking progress
- **Persistent Data**: Your visited tiles are saved and loaded between sessions
- **Customizable Display**:
  - Adjustable highlight and border colors
  - Toggle fill and border options
  - Configurable render distance

## How It Works

The plugin uses a flood-fill algorithm from the player's position to determine which tiles are actually reachable. As you move around, it tracks your position and marks tiles as visited. Tiles that haven't been visited yet are highlighted in the game world.

The plugin intelligently handles:
- **Gates and doors**: Rescans every few seconds, so tiles behind an opened door show up
- **Scene changes**: Accumulates reachable tiles as you explore
- **Multiple planes**: Tracks tiles on all floors/levels, and highlights the floor you are on
- **Instances**: Raids, houses and other instances count each tile once, however often you visit
- **Boats**: Walking around on a deck does not count

## Configuration Options

### Rendering
| Option | Description | Default |
|--------|-------------|---------|
| Highlight Color | Color of unvisited tiles | Yellow (22% opacity) |
| Border Color | Border color for highlighted tiles | Yellow (78% opacity) |
| Fill Tiles | Fill tiles with color | Enabled |
| Show Border | Show border around tiles | Disabled |
| Border Width | Border thickness (1-5) | 2 |

### Performance
| Option | Description | Default |
|--------|-------------|---------|
| Potato Mode | Stop looking for and drawing unvisited tiles. Your steps still count | Disabled |
| Max Render Distance | Maximum distance to render highlights (0 = unlimited) | 20 |


## Technical Details

- **Flood-fill reachability**: Uses BFS algorithm to find all tiles reachable from player position
- **Collision detection**: Respects OSRS collision flags (walls, objects, terrain)
- **Accumulated discovery**: Tiles from multiple scan positions are combined for full coverage
- **Compact saves**: One bit per tile, compressed and split by map region, written whenever RuneLite saves its settings. Resetting the plugin's settings does not erase your tiles. Tiles saved by version 1.0 are still counted, including instance tiles that it counted more than once
- **Estimated ~1.2 million walkable tiles** in OSRS (surface, dungeons, instances)


## License

BSD 2-Clause License - see RuneLite's licensing requirements.
