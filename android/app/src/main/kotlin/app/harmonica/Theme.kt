package app.harmonica

import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

/** The orange and the brown of the logo. */
private val orange = Color(0xFFF4661B)
private val brown = Color(0xFF2A1108)

/** Burnt orange on warm, near-black browns. */
private val dark = darkColorScheme(
    primary = orange,
    onPrimary = brown,
    primaryContainer = Color(0xFF8A3208),
    onPrimaryContainer = Color(0xFFFFDBCB),
    inversePrimary = Color(0xFFA83F07),
    secondary = Color(0xFFE8BDA9),
    onSecondary = Color(0xFF442A1D),
    secondaryContainer = Color(0xFF7A2E0A),
    onSecondaryContainer = Color(0xFFFFDBCB),
    tertiary = Color(0xFFE9C16C),
    onTertiary = Color(0xFF402D00),
    tertiaryContainer = Color(0xFF5C4300),
    onTertiaryContainer = Color(0xFFFFDF9F),
    background = Color(0xFF1A0F0A),
    onBackground = Color(0xFFF3DED5),
    surface = Color(0xFF1A0F0A),
    onSurface = Color(0xFFF3DED5),
    surfaceVariant = Color(0xFF55433A),
    onSurfaceVariant = Color(0xFFDBC1B5),
    surfaceTint = orange,
    inverseSurface = Color(0xFFF3DED5),
    inverseOnSurface = Color(0xFF3B2D26),
    outline = Color(0xFFA38C81),
    outlineVariant = Color(0xFF55433A),
    surfaceDim = Color(0xFF1A0F0A),
    surfaceBright = Color(0xFF44342D),
    surfaceContainerLowest = Color(0xFF140A06),
    surfaceContainerLow = Color(0xFF231610),
    surfaceContainer = Color(0xFF291A13),
    surfaceContainerHigh = Color(0xFF34241C),
    surfaceContainerHighest = Color(0xFF402E26),
)

/** The same orange, dark enough to be read on a light ground. */
private val light = lightColorScheme(
    primary = Color(0xFFA83F07),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDBCB),
    onPrimaryContainer = Color(0xFF7D2D02),
    inversePrimary = Color(0xFFFFB693),
    secondary = Color(0xFF775748),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFCDB6),
    onSecondaryContainer = Color(0xFF6B2703),
    tertiary = Color(0xFF775A0B),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDF9F),
    onTertiaryContainer = Color(0xFF5B4300),
    background = Color(0xFFFFF8F5),
    onBackground = brown,
    surface = Color(0xFFFFF8F5),
    onSurface = brown,
    surfaceVariant = Color(0xFFF5DED4),
    onSurfaceVariant = Color(0xFF55433A),
    surfaceTint = Color(0xFFA83F07),
    inverseSurface = Color(0xFF3B2D26),
    inverseOnSurface = Color(0xFFFFEDE6),
    outline = Color(0xFF887369),
    outlineVariant = Color(0xFFDBC1B5),
    surfaceDim = Color(0xFFEAD6CD),
    surfaceBright = Color(0xFFFFF8F5),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFFF1EB),
    surfaceContainer = Color(0xFFFEEAE1),
    surfaceContainerHigh = Color(0xFFF8E4DB),
    surfaceContainerHighest = Color(0xFFF2DFD6),
)

/** The colors of the logo, dark or light as the system is. */
@Composable
fun Theme(content: @Composable () -> Unit) =
    MaterialTheme(if (isSystemInDarkTheme()) dark else light, content = content)

/** The logo with the name beside it. */
@Composable
fun Logo(modifier: Modifier = Modifier) = Row(
    modifier,
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    Image(painterResource(R.drawable.ic_logo), null, Modifier.size(56.dp))
    Icon(
        painterResource(R.drawable.ic_wordmark),
        "Harmonica",
        // As wide as the letters are, or the icon would keep room at its sides.
        Modifier.size(181.dp, 28.dp),
        MaterialTheme.colorScheme.onSurface,
    )
}
