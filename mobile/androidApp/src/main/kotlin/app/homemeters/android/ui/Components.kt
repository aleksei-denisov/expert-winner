package app.homemeters.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer

/** Labeled text field used by all forms (mirrors .field). */
@Composable
fun FormField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    dark: Boolean,
    modifier: Modifier = Modifier,
    hint: String? = null,
    placeholder: String? = null,
    decimal: Boolean = false,
    isError: Boolean = false,
) {
    Column(modifier) {
        Text(
            label,
            color = if (dark) C.dPlateInk else C.plateInk,
            fontSize = 14.sp,
            lineHeight = 19.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            placeholder = { if (placeholder != null) Text(placeholder, color = if (dark) C.dPlateMute else C.plateMute) },
            keyboardOptions = KeyboardOptions(
                keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Text,
            ),
            isError = isError,
            textStyle = TextStyle(fontSize = 18.sp, fontFeatureSettings = "tnum"),
            shape = RoundedCornerShape(6.dp),
            colors = fieldColors(dark),
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp),
        )
        if (hint != null) {
            Spacer(Modifier.height(4.dp))
            Text(
                hint,
                color = if (dark) C.dPlateMute else C.plateMute,
                fontSize = 14.sp,
                lineHeight = 19.sp,
            )
        }
    }
}

@Composable
private fun fieldColors(dark: Boolean) = OutlinedTextFieldDefaults.colors(
    focusedTextColor = if (dark) C.dPlateInk else C.plateInk,
    unfocusedTextColor = if (dark) C.dPlateInk else C.plateInk,
    cursorColor = if (dark) C.dPlateInk else C.plateInk,
    focusedBorderColor = if (dark) C.dPlateInk else C.plateInk,
    unfocusedBorderColor = if (dark) C.dPlateLine else C.plateLine,
    focusedContainerColor = Color.Transparent,
    unfocusedContainerColor = Color.Transparent,
    focusedLabelColor = if (dark) C.dPlateMute else C.plateMute,
    unfocusedLabelColor = if (dark) C.dPlateMute else C.plateMute,
    errorBorderColor = if (dark) C.dBad else C.bad,
)

/**
 * Big reading input (web .entry-reading): the number is set in display size,
 * with the unit printed at the end of the field.
 */
@Composable
fun BigNumberField(
    value: String,
    onValueChange: (String) -> Unit,
    unit: String,
    dark: Boolean,
    placeholder: String? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        placeholder = {
            if (placeholder != null) {
                Text(placeholder, color = if (dark) C.dPlateMute else C.plateMute, fontSize = 28.sp)
            }
        },
        textStyle = TextStyle(
            fontSize = 28.sp,
            lineHeight = 32.sp,
            fontFamily = Unbounded,
            fontWeight = FontWeight.Medium,
            fontFeatureSettings = "tnum",
        ),
        suffix = {
            Text(unit, color = if (dark) C.dPlateMute else C.plateMute, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        shape = RoundedCornerShape(6.dp),
        colors = fieldColors(dark),
        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 72.dp),
    )
}

/**
 * Pill chip that fills with the section colour when selected and
 * animates between the two states (quick date picks on reading entry).
 */
@Composable
fun SelectChip(
    label: String,
    selected: Boolean,
    fill: Color,
    onFill: Color,
    dark: Boolean,
    onClick: () -> Unit,
) {
    val bg by animateColorAsState(if (selected) fill else Color.Transparent, label = "chipBg")
    val fg by animateColorAsState(if (selected) onFill else if (dark) C.dPlateInk else C.plateInk, label = "chipFg")
    Box(
        Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .border(
                1.5.dp,
                if (selected) Color.Transparent else (if (dark) C.dPlateLine else C.plateLine),
                RoundedCornerShape(999.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Primary pill button (web .btn). */
@Composable
fun PrimaryButton(
    text: String,
    dark: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, label = "pressPrimary")
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = src,
        shape = RoundedCornerShape(999.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (dark) C.dPlateInk else C.plateInk,
            contentColor = if (dark) C.dPlate else C.plate,
            disabledContainerColor = (if (dark) C.dPlateInk else C.plateInk).copy(alpha = 0.6f),
        ),
        modifier = modifier.height(56.dp).graphicsLayer { scaleX = scale; scaleY = scale },
    ) {
        Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Ghost outline button (web .btn.ghost). */
@Composable
fun GhostButton(text: String, dark: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, label = "pressGhost")
    OutlinedButton(
        onClick = onClick,
        interactionSource = src,
        shape = RoundedCornerShape(999.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = if (dark) C.dPlateInk else C.plateInk,
        ),
        modifier = modifier.height(48.dp).graphicsLayer { scaleX = scale; scaleY = scale },
    ) {
        Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Two-tap delete button ("x" then "Удалить?"), mirrors the web confirm flow. */
@Composable
fun ConfirmDelete(dark: Boolean, onConfirm: () -> Unit) {
    var armed by remember { mutableStateOf(false) }
    val bad = if (dark) C.dBad else C.bad
    Box(
        Modifier
            .height(40.dp)
            .clickable {
                if (armed) {
                    armed = false
                    onConfirm()
                } else {
                    armed = true
                }
            }
            .padding(horizontal = 8.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (armed) {
            Text("Удалить?", color = bad, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        } else {
            Text("✕", color = if (dark) C.dPlateInk else C.plateInk, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Rent / Nebenkosten two-way switch (web .switch). */
@Composable
fun PaySwitch(current: Section, onSelect: (Section) -> Unit, dark: Boolean, on: Color) {
    Row(
        Modifier
            .background(
                if (dark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.08f),
                RoundedCornerShape(999.dp),
            )
            .padding(4.dp),
    ) {
        SwitchTab("Аренда", Section.RENT, current, onSelect, on)
        SwitchTab("Nebenkosten", Section.NK, current, onSelect, on)
    }
}

@Composable
private fun SwitchTab(label: String, section: Section, current: Section, onSelect: (Section) -> Unit, on: Color) {
    val selected = section == current
    Box(
        Modifier
            .background(if (selected) on else Color.Transparent, RoundedCornerShape(999.dp))
            .clickable { onSelect(section) }
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Text(
            label,
            color = if (selected) {
                // text sits on the `on` fill; use the hero color for contrast
                Color(0xFF26282A)
            } else {
                on
            },
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/** Simple data table on a plate (web .tbl). */
@Composable
fun DataTable(
    headers: List<String>,
    rows: List<List<TableCell>>,
    dark: Boolean,
    emptyText: String? = null,
) {
    val ink = if (dark) C.dPlateInk else C.plateInk
    val mute = if (dark) C.dPlateMute else C.plateMute
    val line = if (dark) C.dPlateLine else C.plateLine
    if (rows.isEmpty() && emptyText != null) {
        Text(emptyText, color = mute, fontSize = 15.sp)
        return
    }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            headers.forEachIndexed { i, h ->
                Text(
                    h,
                    color = mute,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(if (i == 0) 1.4f else 1f),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        rows.forEachIndexed { rIdx, row ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                row.forEachIndexed { i, cell ->
                    Box(Modifier.weight(if (i == 0) 1.4f else 1f)) {
                        when (cell) {
                            is TableCell.Text -> Text(
                                cell.text,
                                color = cell.color ?: ink,
                                fontSize = if (cell.small) 14.sp else 15.sp,
                                fontWeight = if (cell.bold) FontWeight.SemiBold else FontWeight.Normal,
                                lineHeight = 19.sp,
                            )
                            is TableCell.Custom -> cell.content()
                        }
                    }
                }
            }
            if (rIdx < rows.lastIndex) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(line))
            }
        }
    }
}

sealed interface TableCell {
    data class Text(
        val text: String,
        val bold: Boolean = false,
        val small: Boolean = false,
        val color: Color? = null,
    ) : TableCell

    data class Custom(val content: @Composable () -> Unit) : TableCell
}

/** Month strip for payments (web .strip). */
@Composable
fun MonthStrip(
    labels: List<String>,
    paid: List<Boolean>,
    before: List<Boolean>,
    nowIndex: Int,
    onColor: Color,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        labels.forEachIndexed { i, label ->
            Column(
                Modifier
                    .weight(1f)
                    .background(
                        if (paid[i]) onColor.copy(alpha = 0.16f) else Color.Transparent,
                        RoundedCornerShape(8.dp),
                    )
                    .border(
                        width = if (i == nowIndex && !paid[i]) 2.dp else 1.5.dp,
                        color = if (paid[i]) Color.Transparent else onColor.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(8.dp),
                    )
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    Modifier
                        .size(30.dp)
                        .background(if (paid[i]) onColor else Color.Transparent, CircleShape)
                        .border(
                            1.5.dp,
                            if (paid[i] || before[i]) Color.Transparent else onColor,
                            CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (paid[i]) {
                        Text("✓", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Text(label, color = onColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
