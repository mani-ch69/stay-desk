package com.example.staydesk.ui.setup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bed
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.staydesk.ui.theme.StayDeskGlass

@Composable
fun SetupFormSection(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    actionText: String? = null,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = StayDeskGlass.CardColor,
        border = StayDeskGlass.cardBorder(),
        shadowElevation = 0.dp
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(modifier = Modifier.size(36.dp), shape = RoundedCornerShape(8.dp), color = iconBg.copy(alpha = 0.85f)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, null, tint = iconTint, modifier = Modifier.size(20.dp))
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, fontWeight = FontWeight.Black, fontSize = 16.sp, color = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary)
                    Text(subtitle, fontSize = 12.sp, color = com.example.staydesk.ui.theme.StayDeskGlass.TextSecondary, fontWeight = FontWeight.SemiBold)
                }
                if (actionText != null) {
                    Text(actionText, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(Modifier.height(16.dp))
            content()
        }
    }
}

@Composable
fun SetupTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    icon: ImageVector,
    keyboardType: KeyboardType = KeyboardType.Text,
    isRequired: Boolean = true,
    readOnly: Boolean = false
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.Black,
                color = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary,
                modifier = Modifier.padding(bottom = 6.dp)
            )
            if (isRequired && !readOnly) {
                Text(
                    text = " *",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.Red,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
            }
            if (readOnly) {
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "Locked",
                    tint = com.example.staydesk.ui.theme.StayDeskGlass.TextMuted,
                    modifier = Modifier.size(13.dp)
                )
            }
        }
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            readOnly = readOnly,
            enabled = !readOnly,
            placeholder = { Text(placeholder, fontSize = 13.sp, color = com.example.staydesk.ui.theme.StayDeskGlass.TextMuted, fontWeight = FontWeight.Medium) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            textStyle = LocalTextStyle.current.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = if (readOnly) com.example.staydesk.ui.theme.StayDeskGlass.TextSecondary else com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary
            ),
            leadingIcon = { Icon(icon, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary) },
            trailingIcon = if (readOnly) {
                { Icon(Icons.Default.Lock, null, modifier = Modifier.size(16.dp), tint = com.example.staydesk.ui.theme.StayDeskGlass.TextMuted) }
            } else null,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = com.example.staydesk.ui.theme.StayDeskGlass.SubtleBorderColor,
                disabledBorderColor = com.example.staydesk.ui.theme.StayDeskGlass.SubtleBorderColor,
                disabledContainerColor = com.example.staydesk.ui.theme.StayDeskGlass.PillSurfaceColor,
                disabledTextColor = com.example.staydesk.ui.theme.StayDeskGlass.TextSecondary,
                disabledLeadingIconColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                focusedContainerColor = com.example.staydesk.ui.theme.StayDeskGlass.InputContainerColor,
                unfocusedContainerColor = com.example.staydesk.ui.theme.StayDeskGlass.InnerCardColor
            ),
            singleLine = true
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupDropdownField(
    label: String,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Text(
            text = "$label *",
            fontSize = 12.sp,
            fontWeight = FontWeight.Black,
            color = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary,
            modifier = Modifier.padding(bottom = 6.dp)
        )
        ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
            OutlinedTextField(
                value = selected,
                onValueChange = {},
                readOnly = true,
                placeholder = { Text("Select", fontSize = 13.sp, color = com.example.staydesk.ui.theme.StayDeskGlass.TextMuted) },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                leadingIcon = {
                    val icon = if (label.contains("Type")) Icons.Default.Bed else if (label.contains("Star")) Icons.Default.Star else Icons.Default.Map
                    Icon(icon, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                },
                modifier = Modifier.menuAnchor().fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                textStyle = LocalTextStyle.current.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = com.example.staydesk.ui.theme.StayDeskGlass.SubtleBorderColor,
                    focusedContainerColor = com.example.staydesk.ui.theme.StayDeskGlass.InputContainerColor,
                    unfocusedContainerColor = com.example.staydesk.ui.theme.StayDeskGlass.InnerCardColor
                ),
                singleLine = true
            )
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.background(com.example.staydesk.ui.theme.StayDeskGlass.SurfaceColor)
            ) {
                options.forEach { selectionOption ->
                    DropdownMenuItem(
                        text = { Text(selectionOption, fontWeight = FontWeight.Bold, color = com.example.staydesk.ui.theme.StayDeskGlass.TextPrimary) },
                        onClick = {
                            onSelect(selectionOption)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}
