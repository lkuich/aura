package net.prototux.aare.ui.car

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import net.prototux.aare.R

// Aura, 2026-12-16. Opening search and explicitly pressing GPT have separate consent paths.
internal enum class VoiceInput { Navigation, Music, YouTube, Contacts, Keypad, Messages }

@Composable
internal fun VoiceButton(description: String, modifier: Modifier = Modifier, click: () -> Unit) {
    Icon(painterResource(R.drawable.aura_chatgpt), description, modifier.size(48.dp)
        .background(Color(0xFF292A2D), CircleShape).carClickable(CircleShape, onClick = click)
        .padding(9.dp), tint = demoGold)
}

@Composable
internal fun RowScope.VoiceSearch(input: VoiceInput, hint: String, query: String, clear: () -> Unit) {
    val voice = LocalVoice.current
    Row(Modifier.weight(1f).background(demoGlass, demoCard), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).carClickable(demoCard) { voice?.input(input) },
            verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.aura_chatgpt), "$hint by voice",
                Modifier.size(48.dp).padding(9.dp), tint = demoGold)
            DemoLabel(query.ifEmpty { hint }, Modifier.padding(end = 8.dp),
                color = if (query.isEmpty()) Color.LightGray else Color.White)
        }
        if (query.isNotEmpty()) MediaAction(Icons.Rounded.Clear, "Clear search", click = clear)
    }
}
