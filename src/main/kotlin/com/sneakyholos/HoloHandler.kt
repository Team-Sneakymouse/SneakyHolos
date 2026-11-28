package com.sneakymouse.sneakyholos

import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack

/** Version-independent interface for holographic UI operations. */
interface HoloHandler {
    fun allocateEntityId(): Int

    fun spawnTextDisplay(
            viewer: Player,
            entityId: Int,
            x: Double,
            y: Double,
            z: Double,
            textJson: String,
            bgColor: Int,
            tx: Float,
            ty: Float,
            tz: Float,
            yaw: Float,
            lineWidth: Int,
            textLightBlock: Int,
            textLightSky: Int,
            pitch: Float = 0f,
            yawOffset: Float = 0f,
            scaleX: Float = 1f,
            scaleY: Float = 1f,
            playerRelative: Boolean = false
    )

    fun updateTextDisplay(
            viewer: Player,
            entityId: Int,
            textJson: String,
            bgColor: Int,
            tx: Float,
            ty: Float,
            tz: Float,
            yaw: Float,
            lineWidth: Int,
            interpolationTicks: Int,
            textLightBlock: Int,
            textLightSky: Int,
            pitch: Float = 0f,
            yawOffset: Float = 0f,
            scaleX: Float = 1f,
            scaleY: Float = 1f,
            playerRelative: Boolean = false
    )

    fun updateBackground(viewer: Player, entityId: Int, bgColor: Int)

    /**
     * @param itemModel `item_model` component id (e.g. `lom:hud_frame`), or null/blank for the item's
     *   vanilla model. Replaces the former integer `customModelData` parameter. Invalid ids are
     *   ignored (vanilla model).
     */
    fun spawnItemDisplay(
            viewer: Player,
            entityId: Int,
            x: Double,
            y: Double,
            z: Double,
            item: String,
            itemModel: String?,
            displayContext: String,
            tx: Float,
            ty: Float,
            tz: Float,
            sx: Float,
            sy: Float,
            sz: Float,
            yaw: Float,
            yawOffset: Float = 0f,
            playerRelative: Boolean = false
    )

    /**
     * @param itemModel `item_model` component id (e.g. `lom:hud_frame`), or null/blank for the item's
     *   vanilla model. Replaces the former integer `customModelData` parameter. Invalid ids are
     *   ignored (vanilla model).
     */
    fun updateItemDisplay(
            viewer: Player,
            entityId: Int,
            item: String,
            itemModel: String?,
            displayContext: String,
            tx: Float,
            ty: Float,
            tz: Float,
            sx: Float,
            sy: Float,
            sz: Float,
            yaw: Float,
            yawOffset: Float = 0f,
            interpolationTicks: Int,
            playerRelative: Boolean = false
    )

    fun spawnInteraction(
            viewer: Player,
            entityId: Int,
            x: Double,
            y: Double,
            z: Double,
            width: Float,
            height: Float,
            tx: Float,
            ty: Float,
            tz: Float,
            yaw: Float,
            yawOffset: Float = 0f,
            playerRelative: Boolean = false
    )

    fun updateInteraction(
            viewer: Player,
            entityId: Int,
            x: Double,
            y: Double,
            z: Double,
            width: Float,
            height: Float,
            tx: Float,
            ty: Float,
            tz: Float,
            yaw: Float,
            yawOffset: Float = 0f,
            playerRelative: Boolean = false
    )

    fun destroyEntities(viewer: Player, entityIds: IntArray)

    // ------------------------------------------------------------------ eye-anchored panels (HoloWheel)

    /**
     * An invisible display (an item display with no item) at [x] [y] [z] that other displays can ride
     * ([setPassengers]), so moving one entity ([moveEntity]) moves a whole panel. [teleportTicks] smooths each
     * move on the client.
     */
    fun spawnAnchor(viewer: Player, entityId: Int, x: Double, y: Double, z: Double, teleportTicks: Int)

    /** Teleports one of this viewer's virtual entities (an anchor, an interaction) to [x] [y] [z]. */
    fun moveEntity(viewer: Player, entityId: Int, x: Double, y: Double, z: Double)

    /** Makes [passengerIds] ride [vehicleId] on this viewer's client (replaces its passenger list). */
    fun setPassengers(viewer: Player, vehicleId: Int, passengerIds: IntArray)

    /**
     * An item display showing [item] as it is (its `item_model` and other components are kept), rendered with
     * [displayContext] (an `ItemDisplayContext` name such as `GUI` or `FIXED`) and placed by [pose].
     * [billboard] is a `Display.BillboardConstraints` name (`FIXED`, `CENTER`, ...); [brightness] is 0-15, or -1
     * for world light.
     */
    fun spawnItemStackDisplay(
            viewer: Player,
            entityId: Int,
            x: Double,
            y: Double,
            z: Double,
            item: ItemStack,
            displayContext: String,
            pose: HoloPose,
            billboard: String,
            brightness: Int
    )

    /** Resends an item display made by [spawnItemStackDisplay], interpolating the pose over [interpolationTicks]. */
    fun updateItemStackDisplay(
            viewer: Player,
            entityId: Int,
            item: ItemStack,
            displayContext: String,
            pose: HoloPose,
            billboard: String,
            brightness: Int,
            interpolationTicks: Int
    )

    /** A text display with [style] (background, see-through, shadow, alignment), placed by [pose]. */
    fun spawnStyledText(
            viewer: Player,
            entityId: Int,
            x: Double,
            y: Double,
            z: Double,
            textJson: String,
            style: HoloTextStyle,
            pose: HoloPose,
            billboard: String,
            brightness: Int
    )

    /** Resends a text display made by [spawnStyledText], interpolating the pose over [interpolationTicks]. */
    fun updateStyledText(
            viewer: Player,
            entityId: Int,
            textJson: String,
            style: HoloTextStyle,
            pose: HoloPose,
            billboard: String,
            brightness: Int,
            interpolationTicks: Int
    )

    fun injectPacketListener(
            player: Player,
            callback: (entityId: Int, isLeftClick: Boolean) -> Unit
    )
    fun removePacketListener(player: Player)
}
