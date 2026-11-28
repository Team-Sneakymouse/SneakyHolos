package com.sneakymouse.sneakyholos

import net.kyori.adventure.text.Component
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.joml.Quaternionf
import org.joml.Vector3f

/**
 * A per-player holographic panel that isn't tied to a mannequin (for example [HoloWheel]). [HoloController] ticks
 * it, routes clicks on it and closes it ([HoloController.openPanel], [HoloController.closePanel]).
 *
 * Java-callable: no Kotlin function types in the signatures (consumers shade their own Kotlin stdlib).
 */
interface HoloPanel {
    val viewer: Player

    /** Id of the button the viewer is looking at, or null. */
    val hoverTargetId: String?

    /**
     * While open, the viewer's clicks belong to the panel: a click that hits no button is swallowed instead of
     * reaching blocks, entities or the plugin's own listeners.
     */
    val blocksClicks: Boolean

    fun spawn()

    /** Called every tick while open. Returns a reason to close the panel, or null to keep it. */
    fun tick(): HoloCloseReason?

    /**
     * A click from the viewer: on [entityId] (one of the panel's interaction entities) or, when null, on nothing
     * in particular. The hovered button wins. True when a button took it.
     */
    fun click(entityId: Int?, backwards: Boolean): Boolean

    /** Whether [entityId] is one of this panel's virtual entities. */
    fun ownsEntity(entityId: Int): Boolean

    /** Removes the panel's entities from the viewer's client. */
    fun destroy()

    /** Called once, after [destroy], when the panel closes for any reason. */
    fun onClosed(reason: HoloCloseReason)
}

/** Why a [HoloPanel] closed. */
enum class HoloCloseReason {
    /** A button was used (the plugin closed it from the button's click handler). */
    PICKED,
    /** The plugin closed it without a pick (for example F on nothing). */
    CANCELLED,
    /** The viewer started sneaking. */
    SNEAK,
    /** The viewer moved too far from where it opened. */
    DRIFT,
    /** The viewer changed world. */
    WORLD,
    /** It was open longer than its timeout. */
    TIMEOUT,
    /** The plugin's keep-open condition stopped holding. */
    CONDITION,
    /** The viewer quit. */
    QUIT,
    /** Another panel was opened for the same viewer. */
    REPLACED,
    /** The controller shut down (plugin disable). */
    SHUTDOWN
}

fun interface HoloClick {
    /** [backwards] is true for a right-click (interact), false for a left-click (attack / swing). */
    fun onClick(player: Player, backwards: Boolean)
}

fun interface HoloHover {
    fun onHover(player: Player, hovered: Boolean)
}

fun interface HoloCloseListener {
    fun onClose(player: Player, reason: HoloCloseReason)
}

/** Where a display sits relative to its entity: [translation], then [rotation], at a uniform [scale]. */
data class HoloPose(val translation: Vector3f, val rotation: Quaternionf, val scale: Float)

/** How a text display looks. [background] is ARGB; [alignment] is `CENTER`, `LEFT` or `RIGHT`. */
data class HoloTextStyle
@JvmOverloads
constructor(
        val background: Int = 0,
        val seeThrough: Boolean = false,
        val shadow: Boolean = false,
        val lineWidth: Int = 200,
        val alignment: String = "CENTER"
)

/**
 * A button drawn as an item [icon] with an optional [label] under it. [hotLabel] replaces the label while the
 * button is hovered. With no icon the button is just its label, centred where the icon would be (give it a label).
 * Sizes, colours and spacing come from the panel that shows it (see [HoloWheel.Style]).
 */
class HoloItemButton
@JvmOverloads
constructor(
        val id: String,
        val icon: ItemStack?,
        val label: Component?,
        val hotLabel: Component? = label,
        val onClick: HoloClick = HoloClick { _, _ -> },
        val onHover: HoloHover = HoloHover { _, _ -> }
)
