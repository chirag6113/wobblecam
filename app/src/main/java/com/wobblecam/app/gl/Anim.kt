package com.wobblecam.app.gl

/** Moves that have a sound of their own when a character.json doesn't bring one. */
enum class Anim { IDLE, DANCE, WAVE, JUMP, SPIN, FLIP, FLY }

/** Joystick amount from which characters run instead of walk. */
const val RUN_FROM = .65f
