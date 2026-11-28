package com.sneakymouse.sneakyholos.util

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A ring of [count] slots on a flat plane facing the viewer: slot 0 at the top, then clockwise as the viewer sees it.
 * Plane coordinates are in blocks from the ring's centre, x to the viewer's right and y up. Pure maths (no Bukkit),
 * shared by [com.sneakymouse.sneakyholos.HoloWheel] and anything else that lays buttons out in a circle (a trick
 * wheel, a radial menu).
 *
 * Each slot owns the pie slice around it; [sliceAt] finds it. Nothing is hovered inside [deadZone] (the centre) or
 * beyond [outerLimit].
 */
class HoloRadialLayout(
        val count: Int,
        val radius: Double,
        val deadZone: Double = radius * 0.3,
        val outerLimit: Double = radius * 1.8
) {
    init {
        require(count > 0) { "a ring needs at least one slot" }
    }

    /** The slot's angle in radians, counter-clockwise from the viewer's right (slot 0 is pi/2, straight up). */
    fun angle(slot: Int): Double = PI / 2 - slot * (2 * PI / count)

    fun x(slot: Int): Double = cos(angle(slot)) * radius

    fun y(slot: Int): Double = sin(angle(slot)) * radius

    /** The slot whose slice holds the plane point ([x], [y]), or -1 in the dead zone or past the outer limit. */
    fun sliceAt(x: Double, y: Double): Int {
        val dist = sqrt(x * x + y * y)
        if (dist < deadZone || dist > outerLimit) return -1
        var deg = Math.toDegrees(atan2(x, y)) // 0 = up, clockwise
        if (deg < 0) deg += 360.0
        val step = 360.0 / count
        return ((deg + step / 2) / step).toInt() % count
    }
}
