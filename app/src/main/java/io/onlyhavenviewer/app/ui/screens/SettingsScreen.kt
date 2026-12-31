package io.onlyhavenviewer.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.onlyhavenviewer.app.data.model.AppSettings
import io.onlyhavenviewer.app.ui.theme.OhvAccentRed
import io.onlyhavenviewer.app.ui.theme.OhvBgBlack
import io.onlyhavenviewer.app.ui.theme.OhvCream
import io.onlyhavenviewer.app.ui.theme.OhvCreamMuted
import io.onlyhavenviewer.app.ui.theme.OhvSurfaceCard

@Composable
fun SettingsScreen(
    settings: AppSettings,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OhvBgBlack)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        Text(
            text = "Ajustes",
            color = OhvCream,
            fontSize = 24.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier.padding(top = 18.dp, bottom = 14.dp)
        )

        SettingToggleRow(
            title = "Comprimir videos > 500 MB",
            subtitle = "Reduce automaticamente a < 400 MB con MediaCodec",
            checked = settings.autoCompressLargeVideos,
            onCheckedChange = { checked ->
                onUpdateSettings { it.copy(autoCompressLargeVideos = checked) }
            }
        )
        Spacer(Modifier.height(10.dp))

        SettingToggleRow(
            title = "Prefijo del perfil en archivos",
            subtitle = "Antepone el nombre del creador al descargar",
            checked = settings.useProfilePrefix,
            onCheckedChange = { checked ->
                onUpdateSettings { it.copy(useProfilePrefix = checked) }
            }
        )
        Spacer(Modifier.height(10.dp))

        SettingToggleRow(
            title = "Subcarpeta por perfil",
            subtitle = "Organiza las descargas dentro de la carpeta SAF",
            checked = settings.useSubfolderPerProfile,
            onCheckedChange = { checked ->
                onUpdateSettings { it.copy(useSubfolderPerProfile = checked) }
            }
        )

        Spacer(Modifier.height(110.dp))
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(OhvSurfaceCard)
            .padding(14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, color = OhvCream, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(text = subtitle, color = OhvCreamMuted, fontSize = 12.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = OhvAccentRed
            )
        )
    }
}
