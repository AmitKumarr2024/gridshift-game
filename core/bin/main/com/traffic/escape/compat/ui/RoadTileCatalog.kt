package com.traffic.escape.compat.ui

import com.badlogic.gdx.assets.AssetManager
import com.badlogic.gdx.assets.loaders.TextureLoader
import com.badlogic.gdx.graphics.Texture

enum class RoadPort {
    NORTH,
    EAST,
    SOUTH,
    WEST
}

data class RoadTileDefinition(
    val path: String,
    val width: Int,
    val height: Int,
    val connections: Set<RoadPort>,
    val connectionInsetPixels: Float
)

object RoadTileCatalog {
    val tiles = listOf(
        tile("roads/straight/road-horizontal.png", 211, 159, RoadPort.WEST, RoadPort.EAST),
        tile("roads/straight/road-vertical.png", 165, 173, RoadPort.NORTH, RoadPort.SOUTH),
        tile("roads/curves/road-corner-east-south-01.png", 177, 172, RoadPort.EAST, RoadPort.SOUTH),
        tile("roads/curves/road-corner-east-south-02.png", 159, 176, RoadPort.EAST, RoadPort.SOUTH),
        tile("roads/curves/road-corner-west-south-01.png", 177, 173, RoadPort.WEST, RoadPort.SOUTH),
        tile("roads/curves/road-corner-west-south-02.png", 159, 176, RoadPort.WEST, RoadPort.SOUTH),
        tile(
            "roads/intersections/four-way-crosswalk.png",
            180,
            158,
            RoadPort.NORTH,
            RoadPort.EAST,
            RoadPort.SOUTH,
            RoadPort.WEST
        ),
        tile(
            "roads/intersections/four-way-wide.png",
            246,
            151,
            RoadPort.NORTH,
            RoadPort.EAST,
            RoadPort.SOUTH,
            RoadPort.WEST
        ),
        tile(
            "roads/intersections/four-way.png",
            186,
            159,
            RoadPort.NORTH,
            RoadPort.EAST,
            RoadPort.SOUTH,
            RoadPort.WEST
        ),
        tile(
            "roads/intersections/t-junction-south-01.png",
            195,
            160,
            RoadPort.EAST,
            RoadPort.SOUTH,
            RoadPort.WEST
        ),
        tile(
            "roads/intersections/t-junction-south-02.png",
            216,
            159,
            RoadPort.EAST,
            RoadPort.SOUTH,
            RoadPort.WEST
        ),
        tile(
            "roads/markings/crosswalk-road-horizontal.png",
            168,
            146,
            RoadPort.NORTH,
            RoadPort.EAST,
            RoadPort.SOUTH,
            RoadPort.WEST
        ),
        tile(
            "roads/markings/crosswalk-road-vertical.png",
            169,
            145,
            RoadPort.NORTH,
            RoadPort.EAST,
            RoadPort.SOUTH,
            RoadPort.WEST
        ),
        tile(
            "roads/markings/yellow-box-junction.png",
            174,
            145,
            RoadPort.NORTH,
            RoadPort.EAST,
            RoadPort.SOUTH,
            RoadPort.WEST
        ),
        tile("roads/entrances-exits/barrier-yellow-black.png", 170, 145, RoadPort.NORTH, RoadPort.SOUTH),
        tile("roads/entrances-exits/entrance-up.png", 199, 141, RoadPort.NORTH, RoadPort.SOUTH),
        tile("roads/entrances-exits/exit-down.png", 199, 141, RoadPort.NORTH, RoadPort.SOUTH),
        tile("roads/arrows/arrow-up.png", 148, 108, RoadPort.NORTH, RoadPort.SOUTH),
        tile("roads/arrows/arrow-down.png", 140, 106, RoadPort.NORTH, RoadPort.SOUTH),
        tile("roads/arrows/arrow-left.png", 137, 104, RoadPort.NORTH, RoadPort.SOUTH),
        tile("roads/arrows/arrow-right.png", 138, 104, RoadPort.NORTH, RoadPort.SOUTH),
        tile("roads/arrows/arrow-turn-left.png", 135, 102, RoadPort.NORTH, RoadPort.SOUTH),
        tile("roads/arrows/arrow-turn-right.png", 138, 103, RoadPort.NORTH, RoadPort.SOUTH),
        tile("roads/arrows/arrow-u-turn.png", 135, 102, RoadPort.NORTH, RoadPort.SOUTH),
        tile("roads/arrows/arrow-straight-right.png", 144, 102, RoadPort.NORTH, RoadPort.SOUTH),
        tile(
            "roads/environment/sidewalks/sidewalk-straight-flower.png",
            130,
            87,
            RoadPort.WEST,
            RoadPort.EAST
        ),
        tile(
            "roads/environment/sidewalks/sidewalk-straight-shrub.png",
            129,
            89,
            RoadPort.WEST,
            RoadPort.EAST
        ),
        tile("roads/environment/sidewalks/sidewalk-curve-left.png", 103, 88, RoadPort.NORTH, RoadPort.EAST),
        tile("roads/environment/sidewalks/sidewalk-curve-right.png", 103, 87, RoadPort.NORTH, RoadPort.WEST),
        tile("roads/environment/curbs/curb-straight-flower.png", 102, 66, RoadPort.WEST, RoadPort.EAST),
        tile("roads/environment/curbs/curb-straight-shrub.png", 130, 74, RoadPort.WEST, RoadPort.EAST),
        tile("roads/environment/planters/planter-small.png", 123, 66),
        tile("roads/environment/planters/planter-long.png", 156, 82),
        tile("roads/environment/planters/planter-round.png", 118, 88)
    )

    val assetPaths = tiles.map(RoadTileDefinition::path)

    init {
        require(tiles.size == 34 && assetPaths.distinct().size == tiles.size)
    }

    fun queue(manager: AssetManager) {
        tiles.forEach { tile ->
            val parameters = TextureLoader.TextureParameter().apply {
                minFilter = Texture.TextureFilter.Linear
                magFilter = Texture.TextureFilter.Linear
                wrapU = Texture.TextureWrap.ClampToEdge
                wrapV = Texture.TextureWrap.ClampToEdge
            }
            manager.load(tile.path, Texture::class.java, parameters)
        }
    }

    fun loadedTextures(manager: AssetManager): Map<String, Texture> =
        tiles.associate { tile ->
            check(manager.isLoaded(tile.path, Texture::class.java)) {
                "Road texture '${tile.path}' was not loaded."
            }
            tile.path to manager.get(tile.path, Texture::class.java)
        }

    fun definition(path: String): RoadTileDefinition =
        tiles.firstOrNull { it.path == path }
            ?: error("Unknown road tile '$path'.")

    fun rotatedConnections(path: String, rotationDegrees: Int): Set<RoadPort> {
        val turns = Math.floorMod(rotationDegrees / 90, 4)
        require(rotationDegrees % 90 == 0) { "Road tiles must rotate in 90-degree increments." }
        return definition(path).connections.mapTo(mutableSetOf()) { port ->
            var rotated = port
            repeat(turns) {
                rotated = when (rotated) {
                    RoadPort.NORTH -> RoadPort.WEST
                    RoadPort.EAST -> RoadPort.NORTH
                    RoadPort.SOUTH -> RoadPort.EAST
                    RoadPort.WEST -> RoadPort.SOUTH
                }
            }
            rotated
        }
    }

    private fun tile(
        path: String,
        width: Int,
        height: Int,
        vararg connections: RoadPort
    ) = RoadTileDefinition(path, width, height, connections.toSet(), CONNECTION_INSET_PIXELS)

    private const val CONNECTION_INSET_PIXELS = 6f
}
