package com.wobblecam.app

import com.wobblecam.app.gl.Anim

enum class Category(val label: String) { ALL("All"), PALS("3D Pals"), RIDES("Rides"), FACE("Funny Face"), FESTIVE("Festive"), MINE("Mine") }

/** One warp of the camera image, anchored to a point on the face. Radius is relative to face height. */
enum class Anchor { LEFT_EYE, RIGHT_EYE, MOUTH, NOSE, CHIN, FOREHEAD, CENTER }
data class Warp(val anchor: Anchor, val radius: Float, val strength: Float)

sealed interface Effect {
    data class Character(val id: String, val moves: List<Move>, val pack: CharacterPackage? = null) : Effect
    data class Face(val warps: List<Warp>, val swirl: Float = 0f, val tint: Int = 0) : Effect
}

data class Filter(
    val id: String,
    val name: String,
    val categories: Set<Category>,
    val color: Long,
    val effect: Effect,
    val hot: Boolean = false,
)

private fun moves(vararg anims: Anim) = anims.map { Move(it.label, it) }
private val palMoves = moves(Anim.DANCE, Anim.WAVE, Anim.JUMP, Anim.SPIN, Anim.FLIP)

private fun pal(id: String, name: String, color: Long, hot: Boolean = false, vararg extra: Category) =
    Filter(id, name, setOf(Category.PALS) + extra, color, Effect.Character(id, palMoves), hot)

private fun face(id: String, name: String, color: Long, effect: Effect.Face, hot: Boolean = false) =
    Filter(id, name, setOf(Category.FACE), color, effect, hot)

/** The filters built from code. GLB characters are added by [Catalog]. */
val FILTERS = listOf(
    pal("pup", "Biscuit", 0xFFFF9F5A, hot = true),
    pal("noodle", "Noodle Man", 0xFF5CC8FF, hot = true),
    face(
        "bugeyes", "Bug Eyes", 0xFFC6F432,
        Effect.Face(listOf(Warp(Anchor.LEFT_EYE, .34f, .62f), Warp(Anchor.RIGHT_EYE, .34f, .62f))), hot = true,
    ),
    pal("penguin", "Waddles", 0xFF8FA8FF),
    Filter(
        "car", "Zoomie", setOf(Category.RIDES), 0xFFFF6B5E,
        Effect.Character("car", moves(Anim.FLY, Anim.SPIN, Anim.JUMP, Anim.FLIP)), hot = true,
    ),
    face("bigmouth", "Loud Mouth", 0xFFFF8FC7, Effect.Face(listOf(Warp(Anchor.MOUTH, .46f, .66f)))),
    pal("alien", "Zib", 0xFF9BE36B),
    pal("dino", "Chompy", 0xFF4FD6A8),
    face("swirl", "Brain Swirl", 0xFFB58CFF, Effect.Face(emptyList(), swirl = 2.6f)),
    pal("cactus", "Prickles", 0xFFFFD25C),
    face("tiny", "Tiny Face", 0xFF5CC8FF, Effect.Face(listOf(Warp(Anchor.CENTER, .8f, -.95f)))),
    pal("snowman", "Melty", 0xFFA9E4FF, extra = arrayOf(Category.FESTIVE)),
    face(
        "alienface", "Martian", 0xFF9BE36B,
        Effect.Face(
            listOf(Warp(Anchor.FOREHEAD, .6f, .45f), Warp(Anchor.LEFT_EYE, .26f, .5f), Warp(Anchor.RIGHT_EYE, .26f, .5f), Warp(Anchor.CHIN, .5f, -.6f)),
            tint = 0x5FE05A,
        ),
    ),
    face("potato", "Potato Nose", 0xFFFFB86B, Effect.Face(listOf(Warp(Anchor.NOSE, .42f, .7f)))),
)

fun filterById(id: String) = Catalog.all.let { all -> all.find { it.id == id } ?: all.first() }
fun filtersIn(category: Category) = if (category == Category.ALL) Catalog.all else Catalog.all.filter { category in it.categories }
