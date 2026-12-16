package com.traffic.escape.compat.dev

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.files.FileHandle
import com.badlogic.gdx.utils.GdxRuntimeException
import com.badlogic.gdx.utils.JsonReader
import com.badlogic.gdx.utils.JsonValue
import com.badlogic.gdx.utils.SerializationException
import com.traffic.escape.compat.ui.UiBounds

enum class DeveloperTextAlignment {
    LEFT,
    CENTER,
    RIGHT
}

data class UiElementLayoutConfig(
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val widthScale: Float = 1f,
    val heightScale: Float = 1f
) {
    fun apply(bounds: UiBounds): UiBounds {
        val width = bounds.width * widthScale
        val height = bounds.height * heightScale
        val centerX = bounds.left + bounds.width / 2f + offsetX
        val centerY = bounds.bottom + bounds.height / 2f + offsetY
        return UiBounds(centerX - width / 2f, centerY - height / 2f, width, height)
    }
}

data class DeveloperScreenUiConfig(
    val buttons: UiElementLayoutConfig = UiElementLayoutConfig(),
    val panels: UiElementLayoutConfig = UiElementLayoutConfig(),
    val fontScale: Float = 1f,
    val textAlignment: DeveloperTextAlignment = DeveloperTextAlignment.CENTER,
    val backgroundColor: String? = null,
    val buttonColor: String? = null,
    val panelColor: String? = null,
    val borderRadiusScale: Float = 1f,
    val spacingScale: Float = 1f
)

data class DeveloperUiConfig(
    val screens: Map<String, DeveloperScreenUiConfig> = emptyMap()
) {
    fun screen(screenName: String): DeveloperScreenUiConfig? = screens[screenName]

    companion object {
        val DEFAULT = DeveloperUiConfig()
    }
}

object DeveloperUiConfigParser {
    private const val TAG = "DeveloperUiConfigParser"
    private val screenNamePattern = Regex("^[a-z][a-z0-9-]{0,47}$")
    private val colorPattern = Regex("^#?[0-9a-fA-F]{6}$")

    fun parse(json: String): DeveloperUiConfig {
        val root = JsonReader().parse(json)
        val screensValue = root.get("screens")
        if (screensValue == null) return DeveloperUiConfig.DEFAULT
        val screenValues = screensValue.takeIf(JsonValue::isObject) ?: run {
            reportInvalid("screens", "Expected an object; using default UI configuration.")
            return DeveloperUiConfig.DEFAULT
        }
        val screens = linkedMapOf<String, DeveloperScreenUiConfig>()
        val iterator = screenValues.iterator()
        while (iterator.hasNext()) {
            val screen = iterator.next()
            val name = screen.name ?: continue
            if (!screenNamePattern.matches(name) || !screen.isObject) {
                reportInvalid("screens.$name", "Invalid screen name or value; entry ignored.")
                continue
            }
            screens[name] = parseScreen(screen)
        }
        return DeveloperUiConfig(screens)
    }

    private fun parseScreen(value: JsonValue): DeveloperScreenUiConfig {
        val alignmentJson = value.get("textAlignment")
        val alignmentValue = alignmentJson?.takeIf(JsonValue::isString)?.asString()
        if (alignmentJson != null && alignmentValue == null) {
            reportInvalid("textAlignment", "Expected a string; using center.")
        }
        val alignment = when (alignmentValue?.lowercase()) {
            "left" -> DeveloperTextAlignment.LEFT
            "right" -> DeveloperTextAlignment.RIGHT
            "center", null -> DeveloperTextAlignment.CENTER
            else -> {
                reportInvalid("textAlignment", "Expected left, center, or right; using center.")
                DeveloperTextAlignment.CENTER
            }
        }
        return DeveloperScreenUiConfig(
            buttons = value.get("buttons")?.takeIf(JsonValue::isObject)?.let(::parseLayout)
                ?: UiElementLayoutConfig(),
            panels = value.get("panels")?.takeIf(JsonValue::isObject)?.let(::parseLayout)
                ?: UiElementLayoutConfig(),
            fontScale = value.numberInRange("fontScale", 1f, 0.5f, 2f),
            textAlignment = alignment,
            backgroundColor = value.colorOrNull("backgroundColor"),
            buttonColor = value.colorOrNull("buttonColor"),
            panelColor = value.colorOrNull("panelColor"),
            borderRadiusScale = value.numberInRange("borderRadiusScale", 1f, 0.25f, 3f),
            spacingScale = value.numberInRange("spacingScale", 1f, 0.5f, 2f)
        )
    }

    private fun parseLayout(value: JsonValue) = UiElementLayoutConfig(
        offsetX = value.numberInRange("offsetX", 0f, -300f, 300f),
        offsetY = value.numberInRange("offsetY", 0f, -300f, 300f),
        widthScale = value.numberInRange("widthScale", 1f, 0.5f, 1.75f),
        heightScale = value.numberInRange("heightScale", 1f, 0.5f, 1.75f)
    )

    private fun JsonValue.numberInRange(name: String, default: Float, minimum: Float, maximum: Float): Float {
        val child = get(name) ?: return default
        if (!child.isNumber) {
            reportInvalid(name, "Expected a number in $minimum..$maximum; using $default.")
            return default
        }
        val value = child.asFloat()
        return value.takeIf { it.isFinite() && it in minimum..maximum } ?: run {
            reportInvalid(name, "Value must be finite and in $minimum..$maximum; using $default.")
            default
        }
    }

    private fun JsonValue.colorOrNull(name: String): String? {
        val value = get(name) ?: return null
        val color = value.takeIf(JsonValue::isString)?.asString()
        if (color == null || !colorPattern.matches(color)) {
            reportInvalid(name, "Expected a six-digit RGB color; ignoring the value.")
            return null
        }
        return color.removePrefix("#").uppercase()
    }

    private fun reportInvalid(field: String, message: String) {
        Gdx.app?.error(TAG, "$field: $message")
    }

}

class DeveloperUiConfigRepository(private val file: FileHandle) {
    @Volatile
    var config: DeveloperUiConfig = DeveloperUiConfig.DEFAULT
        private set

    fun reload() {
        config = if (!file.exists()) {
            DeveloperUiConfig.DEFAULT
        } else {
            try {
                DeveloperUiConfigParser.parse(file.readString("UTF-8")).also {
                    Gdx.app.log(TAG, "Loaded UI configuration from ${file.path()}.")
                }
            } catch (error: SerializationException) {
                Gdx.app.error(TAG, "Invalid UI config at ${file.path()}; using defaults.", error)
                DeveloperUiConfig.DEFAULT
            } catch (error: GdxRuntimeException) {
                Gdx.app.error(TAG, "Could not read UI config at ${file.path()}; using defaults.", error)
                DeveloperUiConfig.DEFAULT
            }
        }
        DeveloperUiConfigContext.current = config
    }

    fun reset() {
        config = DeveloperUiConfig.DEFAULT
        DeveloperUiConfigContext.current = config
        if (file.exists() && !file.delete()) {
            Gdx.app.error(TAG, "Could not remove UI config at ${file.path()}.")
        } else {
            Gdx.app.log(TAG, "UI configuration reset to defaults.")
        }
    }

    private companion object {
        const val TAG = "DeveloperUiConfig"
    }
}

object DeveloperUiConfigContext {
    @Volatile
    var current: DeveloperUiConfig? = null
}
