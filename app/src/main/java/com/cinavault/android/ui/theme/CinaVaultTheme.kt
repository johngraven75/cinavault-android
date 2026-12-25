package com.cinavault.android.ui.theme

import android.content.Context
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/**
 * CinaVault Premium skin system (Phase 7 port, paired with Windows
 * v2.1.7 Beta 7 Build 219).
 *
 * Three skins share one token set and one motion/shape language:
 *  - [CinaVaultSkin.AurumNoir] is the DEFAULT skin (champagne gold on
 *    charcoal-black) and also backs the legacy top-level color values
 *    below, so existing screens keep compiling and render the default
 *    skin even where they reference a token directly.
 *  - [CinaVaultSkin.NeonDynasty] and [CinaVaultSkin.AuroraRoyale] are
 *    selectable in Settings (Experience Control -> Appearance) and are
 *    persisted by [CinaVaultSkinStore].
 *
 * Palette provenance: the token values are the approved Phase 7 demo
 * palettes. Values marked "derived" are solid approximations of the
 * demo's translucent glass/gradient stops, chosen inside the same
 * color family; every other value is the demo value verbatim.
 */
enum class CinaVaultSkin(val displayName: String, val tagline: String) {
    AurumNoir("Aurum Noir", "Gold luxury"),
    NeonDynasty("Neon Dynasty", "Cyber high-tech"),
    AuroraRoyale("Aurora Royale", "Iridescent emerald"),
}

/** The eleven color tokens every skin provides. */
data class CinaVaultPalette(
    val ink: Color,
    val panel: Color,
    val panelElevated: Color,
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val magenta: Color,
    val solar: Color,
    val emerald: Color,
    val text: Color,
    val muted: Color,
)

private fun paletteOf(ink: Long, panel: Long, panelElevated: Long, primary: Long, secondary: Long, tertiary: Long, magenta: Long, solar: Long, emerald: Long, text: Long, muted: Long) = CinaVaultPalette(Color(ink), Color(panel), Color(panelElevated), Color(primary), Color(secondary), Color(tertiary), Color(magenta), Color(solar), Color(emerald), Color(text), Color(muted))

// Panel tones derived from the demo glass rgba(30,24,10,0.55); magenta is a derived gold-family accent; emerald is the demo spark color.
val AurumNoirPalette = paletteOf(
    ink = 0xFF0B0910,
    panel = 0xFF1E180A,
    panelElevated = 0xFF2A2110,
    primary = 0xFFF5C86B,
    secondary = 0xFFC9932B,
    tertiary = 0xFFFFF0C2,
    magenta = 0xFFE3A82B,
    solar = 0xFFF5C86B,
    emerald = 0xFFFFE9A8,
    text = 0xFFFDF6E3,
    muted = 0xFFB8AB8D,
)

// Panel tones derived from the demo glass rgba(24,16,54,0.55); solar is the demo spark color.
val NeonDynastyPalette = paletteOf(
    ink = 0xFF08071A,
    panel = 0xFF181036,
    panelElevated = 0xFF241457,
    primary = 0xFFE879F9,
    secondary = 0xFF67E8F9,
    tertiary = 0xFFA78BFA,
    magenta = 0xFFE879F9,
    solar = 0xFFF0ABFC,
    emerald = 0xFF67E8F9,
    text = 0xFFF4F0FF,
    muted = 0xFFA99FD6,
)

// Panel tones derived from the demo glass rgba(6,32,24,0.55).
val AuroraRoyalePalette = paletteOf(
    ink = 0xFF04120E,
    panel = 0xFF062018,
    panelElevated = 0xFF0A2E22,
    primary = 0xFF5EEAD4,
    secondary = 0xFF7DD3FC,
    tertiary = 0xFFC4B5FD,
    magenta = 0xFFC4B5FD,
    solar = 0xFFA7F3D0,
    emerald = 0xFF5EEAD4,
    text = 0xFFECFDF5,
    muted = 0xFF93B8A8,
)

fun CinaVaultSkin.palette(): CinaVaultPalette = when (this) {
    CinaVaultSkin.AurumNoir -> AurumNoirPalette
    CinaVaultSkin.NeonDynasty -> NeonDynastyPalette
    CinaVaultSkin.AuroraRoyale -> AuroraRoyalePalette
}

// Legacy token values, kept for existing screens. They are the DEFAULT
// skin (Aurum Noir) by design; screens that read LocalCinaVaultPalette
// follow the selected skin instead.
val CinaVaultInk = AurumNoirPalette.ink
val CinaVaultPanel = AurumNoirPalette.panel
val CinaVaultPanelElevated = AurumNoirPalette.panelElevated
val CinaVaultCyan = AurumNoirPalette.primary
val CinaVaultBlue = AurumNoirPalette.secondary
val CinaVaultOrchid = AurumNoirPalette.tertiary
val CinaVaultMagenta = AurumNoirPalette.magenta
val CinaVaultSolar = AurumNoirPalette.solar
val CinaVaultEmerald = AurumNoirPalette.emerald
val CinaVaultText = AurumNoirPalette.text
val CinaVaultMuted = AurumNoirPalette.muted

private fun CinaVaultPalette.toColorScheme(): ColorScheme = darkColorScheme(
    primary = primary,
    onPrimary = ink,
    primaryContainer = secondary.copy(alpha = 0.28f),
    onPrimaryContainer = text,
    secondary = tertiary,
    onSecondary = text,
    secondaryContainer = tertiary.copy(alpha = 0.25f),
    onSecondaryContainer = text,
    tertiary = magenta,
    onTertiary = text,
    background = ink,
    onBackground = text,
    surface = panel,
    onSurface = text,
    surfaceVariant = panelElevated,
    onSurfaceVariant = muted,
    outline = primary.copy(alpha = 0.28f),
    error = Color(0xFFFF6D88),
)

/** Deep rounded corners, shared by every skin (Phase 7 shape language). */
val CinaVaultShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

val LocalCinaVaultSkin = staticCompositionLocalOf { CinaVaultSkin.AurumNoir }
val LocalCinaVaultPalette = staticCompositionLocalOf { AurumNoirPalette }
val LocalCinaVaultSkinController = staticCompositionLocalOf<CinaVaultSkinController?> { null }

class CinaVaultSkinController internal constructor(
    private val onSelect: (CinaVaultSkin) -> Unit,
) {
    fun select(skin: CinaVaultSkin) = onSelect(skin)
}

/**
 * Persists the selected skin. This is a plain, non-sensitive UI
 * preference in its own SharedPreferences file; it is deliberately NOT
 * part of the Keystore-encrypted session store.
 */
object CinaVaultSkinStore {
    private const val PREFS = "cinavault_appearance"
    private const val KEY_SKIN = "skin"

    fun load(context: Context): CinaVaultSkin {
        val name = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_SKIN, null)
        return CinaVaultSkin.values().firstOrNull { it.name == name }
            ?: CinaVaultSkin.AurumNoir
    }

    fun save(context: Context, skin: CinaVaultSkin) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SKIN, skin.name)
            .apply()
    }
}

@Composable
fun CinaVaultTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    var skin by remember { mutableStateOf(CinaVaultSkinStore.load(context)) }
    val controller = remember {
        CinaVaultSkinController { selected ->
            skin = selected
            CinaVaultSkinStore.save(context, selected)
        }
    }
    val palette = skin.palette()
    CompositionLocalProvider(
        LocalCinaVaultSkin provides skin,
        LocalCinaVaultPalette provides palette,
        LocalCinaVaultSkinController provides controller,
    ) {
        MaterialTheme(
            colorScheme = palette.toColorScheme(),
            typography = Typography(),
            shapes = CinaVaultShapes,
            content = content,
        )
    }
}
