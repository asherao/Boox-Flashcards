package app.handwritingflashcards.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.ui.composed
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** E-ink palette: pure black on pure white, one dark gray for disabled states. No animation anywhere. */
object Eink {
    val Black = Color.Black
    val White = Color.White
    val Gray = Color(0xFF555555)
}

@Composable
fun EText(
    text: String,
    modifier: Modifier = Modifier,
    size: TextUnit = 18.sp,
    bold: Boolean = false,
    color: Color = Eink.Black,
    align: TextAlign = TextAlign.Unspecified,
) {
    BasicText(
        text,
        modifier,
        TextStyle(color = color, fontSize = size, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, textAlign = align),
    )
}

/** Clickable without ripple/indication: ripples cause ghosting on e-ink. */
fun Modifier.tap(enabled: Boolean = true, onClick: () -> Unit): Modifier = composed {
    clickable(enabled = enabled, interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
}

@Composable
fun EButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, filled: Boolean = false, enabled: Boolean = true) {
    val shape = RoundedCornerShape(4.dp)
    val textColor = when {
        !enabled -> Eink.Gray
        filled -> Eink.White
        else -> Eink.Black
    }
    Box(
        modifier
            .semantics { role = Role.Button; contentDescription = text.replace("\n", ", ") }
            .heightIn(min = 56.dp)
            .background(if (filled && enabled) Eink.Black else Eink.White, shape)
            .border(2.dp, if (enabled) Eink.Black else Eink.Gray, shape)
            .tap(enabled, onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) { EText(text, bold = true, color = textColor, align = TextAlign.Center) }
}

@Composable
fun EField(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = TextStyle(fontSize = 20.sp, color = Eink.Black),
        modifier = modifier.heightIn(min = 56.dp).border(2.dp, Eink.Black, RoundedCornerShape(4.dp)).padding(12.dp),
        decorationBox = { inner ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) EText(hint, size = 20.sp, color = Eink.Gray)
                inner()
            }
        },
    )
}

@Composable
fun TopBar(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    Column {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (onBack != null) EButton("Back", onBack)
            EText(title, Modifier.weight(1f), size = 24.sp, bold = true)
            actions()
        }
        Box(Modifier.fillMaxWidth().height(2.dp).background(Eink.Black))
    }
}

/** Page buttons instead of scrolling: scrolling is slow and smeary on e-ink. */
@Composable
fun <T> Paged(items: List<T>, pageSize: Int, modifier: Modifier = Modifier, row: @Composable (T) -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    val pages = maxOf(1, (items.size + pageSize - 1) / pageSize)
    val current = page.coerceIn(0, pages - 1)
    Column(modifier) {
        Column(Modifier.weight(1f)) {
            items.drop(current * pageSize).take(pageSize).forEach { item ->
                Column(Modifier.padding(vertical = 8.dp)) {
                    row(item)
                    Box(Modifier.fillMaxWidth().padding(top = 8.dp).height(1.dp).background(Eink.Gray))
                }
            }
        }
        if (pages > 1) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                EButton("Prev", { page = current - 1 }, enabled = current > 0)
                EText("${current + 1} / $pages", bold = true)
                EButton("Next", { page = current + 1 }, enabled = current < pages - 1)
            }
        }
    }
}
