package com.devwithzachary.mineserve.desktop.ui.tabs

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.devwithzachary.mineserve.designsystem.components.CodeSyntaxHighlighter
import com.devwithzachary.mineserve.designsystem.theme.LocalMineServeColors
import com.devwithzachary.mineserve.designsystem.theme.LocalMineServeMonoFontFamily

@Composable
fun DesktopCodeEditor(
    filePath: String,
    content: String,
    onContentChange: (String) -> Unit,
    onSave: () -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val extended = LocalMineServeColors.current
    val monoFont = LocalMineServeMonoFontFamily.current
    val density = LocalDensity.current

    val extension = remember(filePath) { filePath.substringAfterLast('.', "") }
    val langLabel = remember(extension) { CodeSyntaxHighlighter.languageLabel(extension) }
    val lineCount = remember(content) { content.count { it == '\n' } + 1 }

    var isFindOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var currentMatchIndex by remember { mutableIntStateOf(0) }

    val verticalScrollState = rememberScrollState()
    val horizontalScrollState = rememberScrollState()

    val matches = remember(content, searchQuery) {
        CodeSyntaxHighlighter.findMatches(content, searchQuery)
    }
    if (matches.isNotEmpty() && currentMatchIndex >= matches.size) {
        currentMatchIndex = 0
    } else if (matches.isEmpty() && currentMatchIndex != 0) {
        currentMatchIndex = 0
    }

    LaunchedEffect(filePath) {
        searchQuery = ""
        replaceQuery = ""
        currentMatchIndex = 0
        verticalScrollState.scrollTo(0)
    }

    LaunchedEffect(currentMatchIndex, matches) {
        if (matches.isNotEmpty() && currentMatchIndex in matches.indices) {
            val offset = matches[currentMatchIndex].first.coerceIn(0, content.length)
            val line = content.take(offset).count { it == '\n' }
            val lineHeightPx = with(density) { 18.sp.toPx() }
            val viewportH = verticalScrollState.viewportSize
            if (viewportH > 0) {
                val target = (line * lineHeightPx - viewportH / 3f)
                    .coerceIn(0f, verticalScrollState.maxValue.toFloat())
                    .toInt()
                verticalScrollState.animateScrollTo(target)
            }
        }
    }

    val visualTransformation = remember(extension, searchQuery, currentMatchIndex) {
        VisualTransformation { original ->
            val annotated = CodeSyntaxHighlighter.highlightWithSearch(
                text = original.text,
                extension = extension,
                searchQuery = searchQuery,
                currentMatchIndex = currentMatchIndex
            )
            TransformedText(annotated, OffsetMapping.Identity)
        }
    }

    Column(
        modifier = modifier.onPreviewKeyEvent { event ->
            if (event.type == KeyEventType.KeyDown) {
                val mod = event.isCtrlPressed || event.isMetaPressed
                when {
                    mod && event.key == Key.F -> {
                        isFindOpen = !isFindOpen
                        true
                    }
                    mod && event.key == Key.S -> {
                        onSave()
                        true
                    }
                    event.key == Key.Escape && isFindOpen -> {
                        isFindOpen = false
                        true
                    }
                    else -> false
                }
            } else {
                false
            }
        },
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Description,
                    contentDescription = null,
                    tint = colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = filePath,
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = monoFont),
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Surface(
                    shape = ShapeDefaults.Small,
                    color = colorScheme.surfaceContainerHigh,
                    border = null
                ) {
                    Text(
                        text = "$langLabel - $lineCount lines",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = monoFont),
                        color = colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { isFindOpen = !isFindOpen },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FindReplace,
                        contentDescription = "Find and Replace",
                        tint = if (isFindOpen) colorScheme.primary else colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Button(
                    onClick = onSave,
                    shape = ShapeDefaults.Medium
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save File")
                }
            }
        }

        if (isFindOpen) {
            Surface(
                shape = ShapeDefaults.Medium,
                color = colorScheme.surfaceContainerHigh,
                border = null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = {
                                searchQuery = it
                                currentMatchIndex = 0
                            },
                            placeholder = { Text("Find...", style = MaterialTheme.typography.bodySmall) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = monoFont),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${if (matches.isEmpty()) 0 else currentMatchIndex + 1}/${matches.size}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = monoFont),
                            color = colorScheme.onSurfaceVariant
                        )
                        IconButton(
                            onClick = {
                                if (matches.isNotEmpty()) {
                                    currentMatchIndex = (currentMatchIndex - 1 + matches.size) % matches.size
                                }
                            },
                            enabled = matches.isNotEmpty(),
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Previous match", modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = {
                                if (matches.isNotEmpty()) {
                                    currentMatchIndex = (currentMatchIndex + 1) % matches.size
                                }
                            },
                            enabled = matches.isNotEmpty(),
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Next match", modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = { isFindOpen = false },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close find", modifier = Modifier.size(16.dp))
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = replaceQuery,
                            onValueChange = { replaceQuery = it },
                            placeholder = { Text("Replace with...", style = MaterialTheme.typography.bodySmall) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = monoFont),
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            onClick = {
                                if (matches.isNotEmpty() && currentMatchIndex in matches.indices) {
                                    onContentChange(CodeSyntaxHighlighter.replaceMatch(content, matches[currentMatchIndex], replaceQuery))
                                }
                            },
                            enabled = matches.isNotEmpty(),
                            shape = ShapeDefaults.Small,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Text("Replace", style = MaterialTheme.typography.labelMedium)
                        }
                        FilledTonalButton(
                            onClick = {
                                val (updated, count) = CodeSyntaxHighlighter.replaceAll(content, searchQuery, replaceQuery)
                                if (count > 0) {
                                    onContentChange(updated)
                                    onNotify("Replaced $count occurrence(s)")
                                }
                            },
                            enabled = matches.isNotEmpty(),
                            shape = ShapeDefaults.Small,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Text("Replace All", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        Surface(
            shape = ShapeDefaults.Medium,
            color = extended.terminalSurface,
            contentColor = extended.terminalOnSurface,
            border = null,
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(verticalScrollState)
                    .padding(vertical = 10.dp)
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(min = 42.dp)
                        .padding(start = 10.dp, end = 8.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    for (lineNum in 1..lineCount) {
                        Text(
                            text = lineNum.toString(),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = monoFont,
                                fontSize = 12.sp,
                                lineHeight = 18.sp
                            ),
                            color = colorScheme.outline,
                            textAlign = TextAlign.End
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(horizontalScrollState)
                        .padding(end = 12.dp)
                ) {
                    BasicTextField(
                        value = content,
                        onValueChange = onContentChange,
                        textStyle = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = monoFont,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            color = extended.terminalOnSurface
                        ),
                        cursorBrush = SolidColor(colorScheme.primary),
                        visualTransformation = visualTransformation,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}
