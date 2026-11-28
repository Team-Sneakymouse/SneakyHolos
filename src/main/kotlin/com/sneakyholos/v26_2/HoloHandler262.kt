package com.sneakymouse.sneakyholos.v26_2

import com.mojang.math.Transformation
import com.sneakymouse.sneakyholos.HoloHandler
import com.sneakymouse.sneakyholos.HoloPose
import com.sneakymouse.sneakyholos.HoloTextStyle
import io.netty.buffer.Unpooled
import io.netty.channel.ChannelDuplexHandler
import io.netty.channel.ChannelHandlerContext
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import java.util.logging.Level
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.chat.Component
import net.minecraft.network.protocol.game.*
import net.minecraft.network.syncher.EntityDataAccessor
import net.minecraft.network.syncher.EntityDataSerializers
import net.minecraft.network.syncher.SynchedEntityData
import net.minecraft.server.level.ServerPlayer
import net.minecraft.util.Brightness
import net.minecraft.world.entity.Display
import net.minecraft.world.entity.Display.ItemDisplay
import net.minecraft.world.entity.Display.TextDisplay
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.entity.Interaction
import net.minecraft.world.entity.PositionMoveRotation
import net.minecraft.world.phys.Vec3
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.craftbukkit.entity.CraftPlayer
import org.bukkit.craftbukkit.inventory.CraftItemStack
import org.bukkit.craftbukkit.util.CraftChatMessage
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack as BukkitItemStack
import org.joml.Quaternionf
import org.joml.Vector3f

/**
 * NMS/Netty code for Minecraft 26.2 lives only in this versioned package. For a new Minecraft version,
 * add a new package and select the handler by version.
 *
 * Several plugins shade their own (relocated) copy of SneakyHolos, so nothing here may be shared between copies:
 * entity ids come from the server's own counter (two copies counting from the same number would reuse ids on the
 * same client), and the click listener's Netty handler name carries [owner] (pass your plugin's name) or, without
 * one, this class's (relocated) name.
 */
class HoloHandler262 @JvmOverloads constructor(owner: String? = null) : HoloHandler {
    private var fallbackEntityId = 2000000

    /** Name of this copy's handler in each player's Netty pipeline. */
    val listenerName: String = "sneakyholos_listener/" + (owner ?: HoloHandler262::class.java.name)

    /** Logs every click packet the listener sees. */
    @Volatile var debug = false

    @Suppress("DEPRECATION")
    override fun allocateEntityId(): Int =
            try {
                Bukkit.getUnsafe().nextEntityId(Bukkit.getWorlds().first())
            } catch (e: RuntimeException) {
                fallbackEntityId++
            }

    override fun spawnTextDisplay(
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
            pitch: Float,
            yawOffset: Float,
            scaleX: Float,
            scaleY: Float,
            playerRelative: Boolean
    ) {
        val handle = (viewer as CraftPlayer).handle as ServerPlayer
        val level = handle.level()
        val connection = handle.connection

        val display =
                buildTextDisplay(
                        level,
                        textJson,
                        bgColor,
                        tx,
                        ty,
                        tz,
                        yaw,
                        lineWidth,
                        textLightBlock,
                        textLightSky,
                        pitch,
                        yawOffset,
                        scaleX,
                        scaleY
                )
        display.setPos(x, y, z)

        val spawnPacket =
                ClientboundAddEntityPacket(
                        entityId,
                        UUID.randomUUID(),
                        x,
                        y,
                        z,
                        0f,
                        0f,
                        EntityTypes.TEXT_DISPLAY,
                        0,
                        Vec3.ZERO,
                        0.0
                )
        connection.send(spawnPacket)
        connection.send(ClientboundSetEntityDataPacket(entityId, display.entityData.packAll()))
    }

    override fun updateTextDisplay(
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
            pitch: Float,
            yawOffset: Float,
            scaleX: Float,
            scaleY: Float,
            playerRelative: Boolean
    ) {
        val handle = (viewer as CraftPlayer).handle as ServerPlayer
        val connection = handle.connection

        val display =
                buildTextDisplay(
                        handle.level(),
                        textJson,
                        bgColor,
                        tx,
                        ty,
                        tz,
                        yaw,
                        lineWidth,
                        textLightBlock,
                        textLightSky,
                        pitch,
                        yawOffset,
                        scaleX,
                        scaleY
                )
        display.setTransformationInterpolationDelay(0)
        display.setTransformationInterpolationDuration(interpolationTicks)

        connection.send(ClientboundSetEntityDataPacket(entityId, display.entityData.packAll()))
    }

    override fun updateBackground(viewer: Player, entityId: Int, bgColor: Int) {
        val connection = (viewer as CraftPlayer).handle.connection
        val data = mutableListOf<SynchedEntityData.DataValue<*>>()
        data.add(
                SynchedEntityData.DataValue(
                        TextDisplay.DATA_BACKGROUND_COLOR_ID.id,
                        EntityDataSerializers.INT,
                        bgColor
                )
        )
        connection.send(ClientboundSetEntityDataPacket(entityId, data))
    }

    override fun spawnItemDisplay(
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
            yawOffset: Float,
            playerRelative: Boolean
    ) {
        val handle = (viewer as CraftPlayer).handle as ServerPlayer
        val level = handle.level()
        val connection = handle.connection

        val display =
                buildItemDisplay(
                        level,
                        item,
                        itemModel,
                        displayContext,
                        tx,
                        ty,
                        tz,
                        sx,
                        sy,
                        sz,
                        yaw,
                        yawOffset
                )
        display.setPos(x, y, z)

        val spawnPacket =
                ClientboundAddEntityPacket(
                        entityId,
                        UUID.randomUUID(),
                        x,
                        y,
                        z,
                        0f,
                        0f,
                        EntityTypes.ITEM_DISPLAY,
                        0,
                        Vec3.ZERO,
                        0.0
                )
        connection.send(spawnPacket)
        connection.send(ClientboundSetEntityDataPacket(entityId, display.entityData.packAll()))
    }

    override fun updateItemDisplay(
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
            yawOffset: Float,
            interpolationTicks: Int,
            playerRelative: Boolean
    ) {
        val handle = (viewer as CraftPlayer).handle as ServerPlayer
        val level = handle.level()
        val connection = handle.connection

        val display =
                buildItemDisplay(
                        level,
                        item,
                        itemModel,
                        displayContext,
                        tx,
                        ty,
                        tz,
                        sx,
                        sy,
                        sz,
                        yaw,
                        yawOffset
                )
        display.setTransformationInterpolationDelay(0)
        display.setTransformationInterpolationDuration(interpolationTicks)

        connection.send(ClientboundSetEntityDataPacket(entityId, display.entityData.packAll()))
    }

    override fun spawnInteraction(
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
            yawOffset: Float,
            playerRelative: Boolean
    ) {
        val handle = (viewer as CraftPlayer).handle as ServerPlayer
        val level = handle.level()
        val connection = handle.connection

        val inter = Interaction(EntityTypes.INTERACTION, level)
        inter.width = width
        inter.height = height

        val rotatedTranslation =
                Vector3f(tx, ty, tz).also { Quaternionf().rotationY(yaw + yawOffset).transform(it) }
        val wx = x + rotatedTranslation.x
        val wy = y + rotatedTranslation.y
        val wz = z + rotatedTranslation.z

        val spawnPacket =
                ClientboundAddEntityPacket(
                        entityId,
                        UUID.randomUUID(),
                        wx,
                        wy,
                        wz,
                        0f,
                        0f,
                        EntityTypes.INTERACTION,
                        0,
                        Vec3.ZERO,
                        0.0
                )
        connection.send(spawnPacket)
        connection.send(ClientboundSetEntityDataPacket(entityId, inter.entityData.packAll()))
    }

    override fun updateInteraction(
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
            yawOffset: Float,
            playerRelative: Boolean
    ) {
        val handle = (viewer as CraftPlayer).handle as ServerPlayer
        val connection = handle.connection

        val rotatedTranslation =
                Vector3f(tx, ty, tz).also { Quaternionf().rotationY(yaw + yawOffset).transform(it) }
        val wx = x + rotatedTranslation.x
        val wy = y + rotatedTranslation.y
        val wz = z + rotatedTranslation.z

        connection.send(
                ClientboundTeleportEntityPacket(
                        entityId,
                        PositionMoveRotation(Vec3(wx, wy, wz), Vec3.ZERO, 0f, 0f),
                        emptySet(),
                        false
                )
        )

        // Build metadata from a real Interaction so slot indices and serializers always match
        // this server version (DATA_WIDTH_ID / DATA_HEIGHT_ID are not public on Interaction).
        val interMeta = Interaction(EntityTypes.INTERACTION, handle.level())
        interMeta.setWidth(width)
        interMeta.setHeight(height)
        connection.send(
                ClientboundSetEntityDataPacket(entityId, interMeta.entityData.packAll())
        )
    }

    override fun destroyEntities(viewer: Player, entityIds: IntArray) {
        val connection = (viewer as CraftPlayer).handle.connection
        connection.send(ClientboundRemoveEntitiesPacket(*entityIds))
    }

    override fun injectPacketListener(
            player: Player,
            callback: (entityId: Int, isLeftClick: Boolean) -> Unit
    ) {
        val handle = (player as CraftPlayer).handle
        val channel = handle.connection.connection.channel
        val playerId = player.uniqueId
        val playerName = player.name
        // On the channel's own thread, after any pending removal (a reload removes then re-adds the same name).
        channel.eventLoop().execute {
            try {
                val pipeline = channel.pipeline()
                if (pipeline.get(listenerName) != null) pipeline.remove(listenerName)
                if (pipeline.get("packet_handler") == null) return@execute
                pipeline.addBefore(
                        "packet_handler",
                        listenerName,
                        object : ChannelDuplexHandler() {
                            override fun channelRead(ctx: ChannelHandlerContext, msg: Any) {
                                try {
                                    if (msg is ServerboundAttackPacket) {
                                        if (debug) {
                                            Bukkit.getLogger().info(
                                                    "[DEBUG] SneakyHolos attack: player=$playerName entity=${msg.entityId()}"
                                            )
                                        }
                                        callback(msg.entityId(), true)
                                    } else if (msg is ServerboundInteractPacket) {
                                        val now = System.currentTimeMillis()
                                        val last = lastInteract[playerId] ?: 0L
                                        if (now - last > 150) {
                                            lastInteract[playerId] = now
                                            callback(msg.entityId(), false)
                                        }
                                    }
                                } catch (e: Exception) {
                                    Bukkit.getLogger().log(Level.WARNING, "SneakyHolos click listener failed", e)
                                }
                                super.channelRead(ctx, msg)
                            }
                        }
                )
            } catch (e: Exception) {
                Bukkit.getLogger().log(Level.WARNING, "SneakyHolos couldn't listen to $playerName's clicks", e)
            }
        }
    }

    override fun removePacketListener(player: Player) {
        lastInteract.remove(player.uniqueId)
        val handle = (player as CraftPlayer).handle
        val channel = handle.connection.connection.channel
        channel.eventLoop().execute {
            try {
                if (channel.pipeline().get(listenerName) != null) {
                    channel.pipeline().remove(listenerName)
                }
            } catch (_: NoSuchElementException) {
                // already gone (channel closed)
            }
        }
    }

    // ------------------------------------------------------------------ eye-anchored panels

    override fun spawnAnchor(
            viewer: Player,
            entityId: Int,
            x: Double,
            y: Double,
            z: Double,
            teleportTicks: Int
    ) {
        val handle = (viewer as CraftPlayer).handle as ServerPlayer
        val anchor = ItemDisplay(EntityTypes.ITEM_DISPLAY, handle.level()) // no item: draws nothing
        posRotDurationId?.let { anchor.entityData.set(it, teleportTicks) }
        anchor.setViewRange(32f)
        anchor.setPos(x, y, z)
        handle.connection.send(
                ClientboundAddEntityPacket(
                        entityId,
                        UUID.randomUUID(),
                        x,
                        y,
                        z,
                        0f,
                        0f,
                        EntityTypes.ITEM_DISPLAY,
                        0,
                        Vec3.ZERO,
                        0.0
                )
        )
        handle.connection.send(ClientboundSetEntityDataPacket(entityId, anchor.entityData.packAll()))
    }

    override fun moveEntity(viewer: Player, entityId: Int, x: Double, y: Double, z: Double) {
        (viewer as CraftPlayer).handle.connection.send(
                ClientboundTeleportEntityPacket(
                        entityId,
                        PositionMoveRotation(Vec3(x, y, z), Vec3.ZERO, 0f, 0f),
                        emptySet(),
                        false
                )
        )
    }

    override fun setPassengers(viewer: Player, vehicleId: Int, passengerIds: IntArray) {
        // The packet's only public constructor takes a server entity; build it from its wire form instead.
        val buf = FriendlyByteBuf(Unpooled.buffer())
        try {
            buf.writeVarInt(vehicleId)
            buf.writeVarIntArray(passengerIds)
            val packet = ClientboundSetPassengersPacket.STREAM_CODEC.decode(buf)
            (viewer as CraftPlayer).handle.connection.send(packet)
        } finally {
            buf.release()
        }
    }

    override fun spawnItemStackDisplay(
            viewer: Player,
            entityId: Int,
            x: Double,
            y: Double,
            z: Double,
            item: BukkitItemStack,
            displayContext: String,
            pose: HoloPose,
            billboard: String,
            brightness: Int
    ) {
        val handle = (viewer as CraftPlayer).handle as ServerPlayer
        val display = buildStackDisplay(handle.level(), item, displayContext, pose, billboard, brightness)
        display.setPos(x, y, z)
        handle.connection.send(
                ClientboundAddEntityPacket(
                        entityId,
                        UUID.randomUUID(),
                        x,
                        y,
                        z,
                        0f,
                        0f,
                        EntityTypes.ITEM_DISPLAY,
                        0,
                        Vec3.ZERO,
                        0.0
                )
        )
        handle.connection.send(ClientboundSetEntityDataPacket(entityId, display.entityData.packAll()))
    }

    override fun updateItemStackDisplay(
            viewer: Player,
            entityId: Int,
            item: BukkitItemStack,
            displayContext: String,
            pose: HoloPose,
            billboard: String,
            brightness: Int,
            interpolationTicks: Int
    ) {
        val handle = (viewer as CraftPlayer).handle as ServerPlayer
        val display = buildStackDisplay(handle.level(), item, displayContext, pose, billboard, brightness)
        display.setTransformationInterpolationDelay(0)
        display.setTransformationInterpolationDuration(interpolationTicks)
        handle.connection.send(ClientboundSetEntityDataPacket(entityId, display.entityData.packAll()))
    }

    override fun spawnStyledText(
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
    ) {
        val handle = (viewer as CraftPlayer).handle as ServerPlayer
        val display = buildStyledText(handle.level(), textJson, style, pose, billboard, brightness)
        display.setPos(x, y, z)
        handle.connection.send(
                ClientboundAddEntityPacket(
                        entityId,
                        UUID.randomUUID(),
                        x,
                        y,
                        z,
                        0f,
                        0f,
                        EntityTypes.TEXT_DISPLAY,
                        0,
                        Vec3.ZERO,
                        0.0
                )
        )
        handle.connection.send(ClientboundSetEntityDataPacket(entityId, display.entityData.packAll()))
    }

    override fun updateStyledText(
            viewer: Player,
            entityId: Int,
            textJson: String,
            style: HoloTextStyle,
            pose: HoloPose,
            billboard: String,
            brightness: Int,
            interpolationTicks: Int
    ) {
        val handle = (viewer as CraftPlayer).handle as ServerPlayer
        val display = buildStyledText(handle.level(), textJson, style, pose, billboard, brightness)
        display.setTransformationInterpolationDelay(0)
        display.setTransformationInterpolationDuration(interpolationTicks)
        handle.connection.send(ClientboundSetEntityDataPacket(entityId, display.entityData.packAll()))
    }

    private fun applyLook(display: Display, pose: HoloPose, billboard: String, brightness: Int) {
        display.setBillboardConstraints(
                try {
                    Display.BillboardConstraints.valueOf(billboard.uppercase(Locale.ROOT))
                } catch (_: IllegalArgumentException) {
                    Display.BillboardConstraints.FIXED
                }
        )
        display.setShadowRadius(0f)
        display.setShadowStrength(0f)
        display.setViewRange(32f)
        if (brightness >= 0) {
            val b = brightness.coerceIn(0, 15)
            display.setBrightnessOverride(Brightness(b, b))
        }
        display.setTransformation(
                Transformation(
                        Vector3f(pose.translation),
                        Quaternionf(pose.rotation),
                        Vector3f(pose.scale, pose.scale, pose.scale),
                        Quaternionf()
                )
        )
    }

    private fun buildStackDisplay(
            level: net.minecraft.server.level.ServerLevel,
            item: BukkitItemStack,
            displayContext: String,
            pose: HoloPose,
            billboard: String,
            brightness: Int
    ): ItemDisplay {
        val display = ItemDisplay(EntityTypes.ITEM_DISPLAY, level)
        applyLook(display, pose, billboard, brightness)
        display.setItemStack(CraftItemStack.asNMSCopy(item))
        display.setItemTransform(
                try {
                    net.minecraft.world.item.ItemDisplayContext.valueOf(displayContext.uppercase(Locale.ROOT))
                } catch (_: IllegalArgumentException) {
                    net.minecraft.world.item.ItemDisplayContext.GUI
                }
        )
        return display
    }

    private fun buildStyledText(
            level: net.minecraft.server.level.ServerLevel,
            textJson: String,
            style: HoloTextStyle,
            pose: HoloPose,
            billboard: String,
            brightness: Int
    ): TextDisplay {
        val display = TextDisplay(EntityTypes.TEXT_DISPLAY, level)
        applyLook(display, pose, billboard, brightness)
        val nmsText =
                try {
                    CraftChatMessage.fromJSON(textJson)
                } catch (_: Exception) {
                    null
                } ?: Component.literal("?")
        display.setText(nmsText)
        display.setTextOpacity((-1).toByte())
        display.entityData.set(TextDisplay.DATA_LINE_WIDTH_ID, style.lineWidth)
        display.entityData.set(TextDisplay.DATA_BACKGROUND_COLOR_ID, style.background)
        // TextDisplay style flags: 1 shadow, 2 see-through, 8 align left, 16 align right (centre is neither)
        var flags = 0
        if (style.shadow) flags = flags or 1
        if (style.seeThrough) flags = flags or 2
        when (style.alignment.uppercase(Locale.ROOT)) {
            "LEFT" -> flags = flags or 8
            "RIGHT" -> flags = flags or 16
        }
        display.setFlags(flags.toByte())
        return display
    }

    private val lastInteract = ConcurrentHashMap<UUID, Long>()

    /**
     * The display's teleport smoothing (`teleport_duration`). Its setter and accessor are private in
     * [Display], so the accessor is read by reflection (Mojang names at runtime); without it, anchor moves just
     * aren't smoothed.
     */
    @Suppress("UNCHECKED_CAST")
    private val posRotDurationId: EntityDataAccessor<Int>? =
            try {
                Display::class.java.getDeclaredField("DATA_POS_ROT_INTERPOLATION_DURATION_ID")
                        .apply { isAccessible = true }
                        .get(null) as EntityDataAccessor<Int>
            } catch (_: ReflectiveOperationException) {
                null
            } catch (_: RuntimeException) {
                null
            }

    private fun buildTextDisplay(
            level: net.minecraft.server.level.ServerLevel,
            textJson: String,
            bgColor: Int,
            tx: Float,
            ty: Float,
            tz: Float,
            yaw: Float,
            lineWidth: Int,
            textLightBlock: Int,
            textLightSky: Int,
            pitch: Float,
            yawOffset: Float,
            scaleX: Float,
            scaleY: Float
    ): TextDisplay {
        val display = TextDisplay(EntityTypes.TEXT_DISPLAY, level)
        display.setBillboardConstraints(Display.BillboardConstraints.FIXED)
        display.setShadowRadius(0f)
        display.setShadowStrength(0f)
        display.setViewRange(32f)
        display.setBrightnessOverride(
                Brightness(
                        textLightBlock.coerceIn(0, 15),
                        textLightSky.coerceIn(0, 15)
                )
        )

        val nmsText =
                try {
                    CraftChatMessage.fromJSON(textJson)
                } catch (_: Exception) {
                    null
                } ?: Component.literal("?")
        display.setText(nmsText)
        display.setTextOpacity((-1).toByte())
        display.entityData.set(TextDisplay.DATA_LINE_WIDTH_ID, lineWidth)
        display.entityData.set(TextDisplay.DATA_BACKGROUND_COLOR_ID, bgColor)

        val yawQ = Quaternionf().rotationY(yaw + yawOffset)
        val rotQ = if (pitch != 0f) Quaternionf(yawQ).rotateX(pitch) else yawQ
        val rotatedTranslation = Vector3f(tx, ty, tz).also { yawQ.transform(it) }

        display.setTransformation(
                Transformation(
                        rotatedTranslation,
                        rotQ,
                        Vector3f(scaleX, scaleY, 1f),
                        Quaternionf()
                )
        )
        return display
    }

    private fun buildItemDisplay(
            level: net.minecraft.server.level.ServerLevel,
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
            yawOffset: Float
    ): ItemDisplay {
        val display = ItemDisplay(EntityTypes.ITEM_DISPLAY, level)
        display.setBillboardConstraints(Display.BillboardConstraints.FIXED)
        display.setShadowRadius(0f)
        display.setShadowStrength(0f)
        display.setViewRange(32f)

        val material = Material.matchMaterial(item) ?: Material.GLASS_PANE
        val bukkitStack = BukkitItemStack(material)
        val modelKey = itemModel?.trim()?.takeIf { it.isNotEmpty() }?.let(NamespacedKey::fromString)
        if (modelKey != null) {
            val meta = bukkitStack.itemMeta
            if (meta != null) {
                meta.itemModel = modelKey
                bukkitStack.itemMeta = meta
            }
        }
        display.setItemStack(CraftItemStack.asNMSCopy(bukkitStack))
        display.setItemTransform(
                net.minecraft.world.item.ItemDisplayContext.valueOf(displayContext)
        )

        val yawQ = Quaternionf().rotationY(yaw + yawOffset)
        val rotatedTranslation = Vector3f(tx, ty, tz).also { yawQ.transform(it) }

        display.setTransformation(
                Transformation(rotatedTranslation, yawQ, Vector3f(sx, sy, sz), Quaternionf())
        )
        return display
    }
}
