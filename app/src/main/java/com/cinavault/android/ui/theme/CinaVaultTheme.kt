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

val AurumNoirPalette = CinaVaultPalette(
    ink = Color(0xFF0B0910),
    panel = Color(0xFF1E180A), // derived: demo glass rgba(30,24,10,0.55) as a solid
    panelElevated = Color(0xFF2A2110), // derived, same family
    primary = Color(0xFFF5C86B),
    secondary = Color(0xFFC9932B),
    tertiary = Color(0xFFFFF0C2),
    magenta = Color(0xFFE3A82B), // derived gold-family feature accent
    solar = Color(0xFFF5C86B),
    emerald = Color(0xFFFFE9A8), // demo spark color
    text = Color(0xFFFDF6E3),
    muted = Color(0xFFB8AB8D),
)

val NeonDynastyPalette = CinaVaultPalette(
    ink = Color(0xFF08071A),
    panel = Color(0xFF181036), // derived: demo glass rgba(24,16,54,0.55) as a solid
    panelElevated = Color(0xFF241457), // derived, same family
    primary = Color(0xFFE879F9),
    secondary = Color(0xFF67E8F9),
    tertiary = Color(0xFFA78BFA),
    magenta = Color(0xFFE879F9),
    solar = Color(0xFFF0ABFC), // demo spark color
    emerald = Color(0xFF67E8F9),
    text = Color(0xFFF4F0FF),
    muted = Color(0xFFA99FD6),
)

val AuroraRoyalePalette = CinaVaultPalette(
    ink = Color(0xFF04120E),
    panel = Color(0xFF062018), // derived: demo glass rgba(6,32,24,0.55) as a solid
    panelElevated = Color(0xFF0A2E22), // derived, same family
    primary = Color(0xFF5EEAD4),
    secondary = Color(0xFF7DD3FC),
    tertiary = Color(0xFFC4B5FD),
    magenta = Color(0xFFC4B5FD),
    solar = Color(0xFFA7F3D0),
    emerald = Color(0xFF5EEAD4),
    text = Color(0xFFECFDF5),
    muted = Color(0xFF93B8A8),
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
