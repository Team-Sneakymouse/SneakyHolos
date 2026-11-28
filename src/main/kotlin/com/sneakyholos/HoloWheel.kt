package com.sneakymouse.sneakyholos

import com.sneakymouse.sneakyholos.util.HoloRadialLayout
import java.util.function.Consumer
import java.util.function.Predicate
import kotlin.math.cos
import kotlin.math.sin
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.entity.Player
import org.bukkit.util.Vector
import org.joml.Matrix3f
import org.joml.Quaternionf
import org.joml.Vector3f

/**
 * A ring of item buttons around the viewer's crosshair, anchored to their eyes: it opens [Style.distance] blocks in
 * front of where they look, keeps that angle, and moves along as they walk. Slot 0 is at the top, then clockwise;
 * a null slot is a gap. Looking at a slot hovers it (bigger icon and label, [Style.labelHotStyle]); the hovered slot
 * takes clicks, and [press] uses it from a key (such as F). A button without an icon is a text button: its label sits
 * on the slot. While open, [setCentre] and [setLabel] change the text, and [onTick] runs every tick.
 *
 * Packet-only and per-player: every display rides one invisible anchor ([HoloHandler.spawnAnchor]), so following
 * the eyes is one teleport per tick while the viewer moves (plus the click boxes, re-synced every
 * [Style.hitboxResync] blocks). Hover is the crosshair's angle on the ring ([HoloRadialLayout]), so it never depends
 * on the click boxes. Open it with [HoloController.openPanel]; the controller ticks it and routes clicks.
 *
 * Java-callable: SneakyMobile's quick wheel (item buttons) and SneakyHorses' trick wheel (text buttons) use it.
 */
class HoloWheel
@JvmOverloads
constructor(
        override val viewer: Player,
        private val handler: HoloHandler,
        slots: List<HoloItemButton?>,
        centre: Component? = null,
        private val style: Style = Style(),
        private val onClose: HoloCloseListener = HoloCloseListener { _, _ -> }
) : HoloPanel {

    /** Sizes, colours and close rules. Defaults are the SneakyMobile quick wheel's. */
    class Style {
        /** Blocks from the eyes to the ring's centre. */
        @JvmField var distance = 2.4
        /** Ring radius in blocks. */
        @JvmField var radius = 1.05
        /** No slot is hovered within this distance of the centre. */
        @JvmField var deadZone = 0.3
        /** No slot is hovered past radius times this. */
        @JvmField var outerFactor = 1.8
        /** No slot is hovered when the look direction is further than this (cosine) from where it opened. */
        @JvmField var minFacing = 0.3
        /** `ItemDisplayContext` name the icons render with. */
        @JvmField var iconContext = "GUI"
        @JvmField var iconScale = 0.32f
        @JvmField var iconHotScale = 0.46f
        @JvmField var labelScale = 0.4f
        @JvmField var labelHotScale = 0.55f
        /** How far under its icon a label sits, in blocks (a button without an icon has its label on the slot). */
        @JvmField var labelDrop = 0.2
        @JvmField var labelStyle = HoloTextStyle(0, true, true)
        @JvmField var labelHotStyle = HoloTextStyle(argb(190, 40, 120, 200), true, true)
        @JvmField var centreScale = 0.5f
        @JvmField var centreStyle = HoloTextStyle(argb(150, 10, 20, 40), true, true)
        /** Ticks the hover grow/shrink takes. */
        @JvmField var interpolationTicks = 3
        /** Ticks each follow teleport is smoothed over on the client. */
        @JvmField var teleportTicks = 1
        /** Width and height of each slot's click box (axis-aligned, centred on the slot). */
        @JvmField var hitboxSize = 0.5f
        /** The click boxes are moved after the eyes have moved this far (hover doesn't use them). */
        @JvmField var hitboxResync = 0.1
        /** Closes ([HoloCloseReason.DRIFT]) when the eyes are further than this from where it opened; 0 = never. */
        @JvmField var maxDrift = 4.0
        /** Closes ([HoloCloseReason.TIMEOUT]) this many ticks after opening; 0 = never. */
        @JvmField var timeoutTicks = 300
        /** Closes ([HoloCloseReason.SNEAK]) when the viewer starts sneaking. */
        @JvmField var closeOnSneak = true
        /** See [HoloPanel.blocksClicks]. */
        @JvmField var blocksClicks = true
        /** Block and sky light for every display, 0-15. */
        @JvmField var brightness = 15

        companion object {
            @JvmStatic
            fun argb(a: Int, r: Int, g: Int, b: Int): Int =
                    (a and 0xFF shl 24) or (r and 0xFF shl 16) or (g and 0xFF shl 8) or (b and 0xFF)
        }
    }

    /** Closes the wheel ([HoloCloseReason.CONDITION]) as soon as this stops holding (checked every tick). */
    var keepOpen: Predicate<Player>? = null

    /** Runs every tick while the wheel is open, after the hover update (for live text: [setCentre], [setLabel]). */
    var onTick: Consumer<HoloWheel>? = null

    private val slots: List<HoloItemButton?> = ArrayList(slots)
    private val count = this.slots.size
    private val layout =
            HoloRadialLayout(
                    count.coerceAtLeast(1),
                    style.radius,
                    style.deadZone,
                    style.radius * style.outerFactor
            )

    private lateinit var world: World
    private lateinit var openEye: Vector
    private lateinit var forward: Vector
    private lateinit var right: Vector
    private lateinit var up: Vector
    private lateinit var lastAnchorEye: Vector
    private lateinit var lastHitEye: Vector

    private var anchorId = -1
    private var centreId = -1
    private val iconIds = IntArray(count) { -1 }
    private val labelIds = IntArray(count) { -1 }
    private val hitIds = IntArray(count) { -1 }
    /** Each slot's centre, from the eyes (the click box sits on it). */
    private val slotOffsets = arrayOfNulls<Vector3f>(count)
    private val iconPoses = arrayOfNulls<Pair<Vector3f, Quaternionf>>(count)
    private val labelPoses = arrayOfNulls<Pair<Vector3f, Quaternionf>>(count)
    private var centrePose: Pair<Vector3f, Quaternionf>? = null
    private var centreText: Component? = centre
    /** The labels shown now: the buttons' own until [setLabel] changes them. */
    private val labels = Array(count) { this.slots[it]?.label }
    private val hotLabels = Array(count) { this.slots[it]?.let { b -> b.hotLabel ?: b.label } }

    private var hovered = -1
    private var ticks = 0
    private var wasSneaking = false
    private var spawned = false
    private var destroyed = false

    override val hoverTargetId: String?
        get() = if (hovered >= 0) slots[hovered]?.id else null

    override val blocksClicks: Boolean
        get() = style.blocksClicks

    /** The button the viewer is looking at, or null. */
    val hoveredButton: HoloItemButton?
        get() = if (hovered >= 0) slots[hovered] else null

    override fun spawn() {
        if (spawned) return
        spawned = true

        val eye = viewer.eyeLocation
        world = eye.world
        openEye = eye.toVector()
        lastAnchorEye = openEye.clone()
        lastHitEye = openEye.clone()
        wasSneaking = viewer.isSneaking

        val f = eye.direction.normalize()
        var r = f.clone().crossProduct(Vector(0, 1, 0))
        if (r.lengthSquared() < 1e-4) { // looking straight up or down: right from the yaw
            val yaw = Math.toRadians(eye.yaw.toDouble())
            r = Vector(-cos(yaw), 0.0, -sin(yaw))
        }
        r.normalize()
        forward = f
        right = r
        up = r.clone().crossProduct(f).normalize()

        anchorId = handler.allocateEntityId()
        handler.spawnAnchor(viewer, anchorId, eye.x, eye.y, eye.z, style.teleportTicks)
        val riders = ArrayList<Int>()

        val centreNow = centreText
        if (centreNow != null) {
            centreId = handler.allocateEntityId()
            val off = toF(forward.clone().multiply(style.distance))
            centrePose = off to facing(off)
            handler.spawnStyledText(
                    viewer,
                    centreId,
                    eye.x,
                    eye.y,
                    eye.z,
                    json(centreNow),
                    style.centreStyle,
                    HoloPose(off, facing(off), style.centreScale),
                    BILLBOARD,
                    style.brightness
            )
            riders.add(centreId)
        }

        val half = style.hitboxSize / 2.0
        for (i in 0 until count) {
            val b = slots[i] ?: continue
            val offV =
                    forward.clone()
                            .multiply(style.distance)
                            .add(right.clone().multiply(layout.x(i)))
                            .add(up.clone().multiply(layout.y(i)))
            val slotOff = toF(offV)
            slotOffsets[i] = slotOff
            val icon = b.icon
            if (icon != null) {
                val iconPose = slotOff to facing(slotOff)
                iconPoses[i] = iconPose
                iconIds[i] = handler.allocateEntityId()
                handler.spawnItemStackDisplay(
                        viewer,
                        iconIds[i],
                        eye.x,
                        eye.y,
                        eye.z,
                        icon,
                        style.iconContext,
                        HoloPose(iconPose.first, iconPose.second, style.iconScale),
                        BILLBOARD,
                        style.brightness
                )
                riders.add(iconIds[i])
            }

            val label = labels[i]
            if (label != null) {
                // under the icon, or on the slot for a text button
                val labelOff =
                        if (icon == null) slotOff
                        else toF(offV.clone().add(up.clone().multiply(-style.labelDrop)))
                val labelPose = labelOff to facing(labelOff)
                labelPoses[i] = labelPose
                labelIds[i] = handler.allocateEntityId()
                handler.spawnStyledText(
                        viewer,
                        labelIds[i],
                        eye.x,
                        eye.y,
                        eye.z,
                        json(label),
                        style.labelStyle,
                        HoloPose(labelPose.first, labelPose.second, style.labelScale),
                        BILLBOARD,
                        style.brightness
                )
                riders.add(labelIds[i])
            }

            hitIds[i] = handler.allocateEntityId()
            handler.spawnInteraction(
                    viewer,
                    hitIds[i],
                    eye.x + offV.x,
                    eye.y + offV.y - half,
                    eye.z + offV.z,
                    style.hitboxSize,
                    style.hitboxSize,
                    0f,
                    0f,
                    0f,
                    0f
            )
        }

        handler.setPassengers(viewer, anchorId, riders.toIntArray())
    }

    override fun tick(): HoloCloseReason? {
        if (!spawned || destroyed) return null
        if (!viewer.isOnline) return HoloCloseReason.QUIT
        if (viewer.world != world) return HoloCloseReason.WORLD
        ticks++
        if (style.timeoutTicks > 0 && ticks > style.timeoutTicks) return HoloCloseReason.TIMEOUT

        val eye = viewer.eyeLocation
        val e = eye.toVector()
        if (style.maxDrift > 0 && e.distanceSquared(openEye) > style.maxDrift * style.maxDrift)
                return HoloCloseReason.DRIFT

        val sneaking = viewer.isSneaking
        if (style.closeOnSneak && sneaking && !wasSneaking) return HoloCloseReason.SNEAK
        wasSneaking = sneaking

        val keep = keepOpen
        if (keep != null && !keep.test(viewer)) return HoloCloseReason.CONDITION

        follow(eye, e)
        setHover(aimed(eye))
        onTick?.accept(this)
        return null
    }

    /**
     * Changes the centre text. Only a wheel opened with a centre has one to change; on any other this does nothing.
     * Sends nothing when [text] is what it shows already.
     */
    fun setCentre(text: Component) {
        if (centreText == null || text == centreText) return
        centreText = text
        if (!spawned || destroyed) return
        val pose = centrePose ?: return
        handler.updateStyledText(
                viewer,
                centreId,
                json(text),
                style.centreStyle,
                HoloPose(pose.first, pose.second, style.centreScale),
                BILLBOARD,
                style.brightness,
                0
        )
    }

    /**
     * Changes [slot]'s label, and the label it shows while hovered ([hotLabel], the label by default). Only a
     * button that was given a label has one to change; on any other (or a gap) this does nothing. Sends nothing
     * when both are what it has already.
     */
    @JvmOverloads
    fun setLabel(slot: Int, label: Component, hotLabel: Component = label) {
        if (slot !in 0 until count || labels[slot] == null) return
        if (labels[slot] == label && hotLabels[slot] == hotLabel) return
        labels[slot] = label
        hotLabels[slot] = hotLabel
        if (!spawned || destroyed) return
        restyleLabel(slot, slot == hovered, 0)
    }

    /**
     * Uses the button the viewer is looking at right now (for a key such as F, which [HoloController] doesn't see).
     * False when they're looking at nothing.
     */
    fun press(backwards: Boolean): Boolean {
        if (!spawned || destroyed) return false
        setHover(aimed(viewer.eyeLocation))
        return click(null, backwards)
    }

    override fun click(entityId: Int?, backwards: Boolean): Boolean {
        if (!spawned || destroyed) return false
        var i = hovered
        if (i < 0 && entityId != null) i = hitIds.indexOf(entityId)
        if (i < 0) return false
        val b = slots[i] ?: return false
        b.onClick.onClick(viewer, backwards)
        return true
    }

    override fun ownsEntity(entityId: Int): Boolean =
            entityId >= 0 &&
                    (entityId == anchorId ||
                            entityId == centreId ||
                            entityId in iconIds ||
                            entityId in labelIds ||
                            entityId in hitIds)

    override fun destroy() {
        if (destroyed) return
        destroyed = true
        if (!spawned) return
        val ids = ArrayList<Int>()
        if (anchorId >= 0) ids.add(anchorId)
        if (centreId >= 0) ids.add(centreId)
        for (arr in arrayOf(iconIds, labelIds, hitIds)) arr.filterTo(ids) { it >= 0 }
        if (ids.isNotEmpty() && viewer.isOnline) handler.destroyEntities(viewer, ids.toIntArray())
    }

    override fun onClosed(reason: HoloCloseReason) {
        onClose.onClose(viewer, reason)
    }

    // ------------------------------------------------------------------ internals

    /** Moves the anchor (and every display riding it) with the eyes; the click boxes follow in coarser steps. */
    private fun follow(eye: Location, e: Vector) {
        if (e.distanceSquared(lastAnchorEye) > 1e-4) {
            handler.moveEntity(viewer, anchorId, eye.x, eye.y, eye.z)
            lastAnchorEye = e
        }
        val moved = e.distanceSquared(lastHitEye)
        val step = style.hitboxResync
        if (moved > step * step || (moved > 1e-4 && ticks % 10 == 0)) {
            val half = style.hitboxSize / 2.0
            for (i in 0 until count) {
                val id = hitIds[i]
                val o = slotOffsets[i] ?: continue
                if (id < 0) continue
                handler.moveEntity(viewer, id, eye.x + o.x, eye.y + o.y - half, eye.z + o.z)
            }
            lastHitEye = e
        }
    }

    /** The slot under the crosshair, or -1 (centre, a gap, outside the ring, or looking away). */
    private fun aimed(eye: Location): Int {
        if (count == 0) return -1
        val d = eye.direction.normalize()
        val denom = d.dot(forward)
        if (denom < style.minFacing) return -1
        val o = d.multiply(style.distance / denom).subtract(forward.clone().multiply(style.distance))
        val i = layout.sliceAt(o.dot(right), o.dot(up))
        return if (i >= 0 && slots[i] != null) i else -1
    }

    private fun setHover(i: Int) {
        if (i == hovered) return
        val old = hovered
        hovered = i
        if (old >= 0) {
            restyle(old, false)
            slots[old]?.onHover?.onHover(viewer, false)
        }
        if (i >= 0) {
            restyle(i, true)
            slots[i]?.onHover?.onHover(viewer, true)
        }
    }

    private fun restyle(i: Int, hot: Boolean) {
        val b = slots[i] ?: return
        val interp = style.interpolationTicks
        val icon = b.icon
        val iconPose = iconPoses[i]
        if (icon != null && iconPose != null) {
            handler.updateItemStackDisplay(
                    viewer,
                    iconIds[i],
                    icon,
                    style.iconContext,
                    HoloPose(iconPose.first, iconPose.second, if (hot) style.iconHotScale else style.iconScale),
                    BILLBOARD,
                    style.brightness,
                    interp
            )
        }
        restyleLabel(i, hot, interp)
    }

    private fun restyleLabel(i: Int, hot: Boolean, interp: Int) {
        val labelPose = labelPoses[i] ?: return
        if (labelIds[i] < 0) return
        val text = (if (hot) hotLabels[i] else labels[i]) ?: labels[i] ?: return
        handler.updateStyledText(
                viewer,
                labelIds[i],
                json(text),
                if (hot) style.labelHotStyle else style.labelStyle,
                HoloPose(
                        labelPose.first,
                        labelPose.second,
                        if (hot) style.labelHotScale else style.labelScale
                ),
                BILLBOARD,
                style.brightness,
                interp
        )
    }

    /**
     * Turns a display at [off] (from the eyes) to face the eyes, upright along the wheel's up. A display's front is
     * its local +Z, so +Z points back at the eyes, +Y along [up], +X to the viewer's right.
     */
    private fun facing(off: Vector3f): Quaternionf {
        val z = Vector3f(off).negate().normalize()
        val u = toF(up)
        val y = Vector3f(u).sub(Vector3f(z).mul(u.dot(z))).normalize()
        val x = Vector3f(y).cross(z)
        return Quaternionf().setFromNormalized(Matrix3f(x, y, z))
    }

    private companion object {
        const val BILLBOARD = "FIXED"
        val GSON: GsonComponentSerializer = GsonComponentSerializer.gson()

        fun json(c: Component): String = GSON.serialize(c)

        fun toF(v: Vector) = Vector3f(v.x.toFloat(), v.y.toFloat(), v.z.toFloat())
    }
}
