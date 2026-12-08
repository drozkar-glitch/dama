package cz.mares.dama

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview

@Preview(
    name = "dama_Light",
    showBackground = true,
    widthDp = 412,
    heightDp = 915
)
@Composable
fun damaLightPreview() {
    App()
}

@Preview(
    name = "dama_Dark",
    showBackground = true,
    widthDp = 412,
    heightDp = 915,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
fun damaDarkPreview() {
    App()
}
