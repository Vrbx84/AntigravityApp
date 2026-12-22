package com.alam.antigravity.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alam.antigravity.ui.theme.LocalGlassPalette

private sealed interface MdBlock {
    data class TextBlock(val text: String) : MdBlock
    data class CodeBlock(val language: String, val code: String) : MdBlock
}

@Composable
fun MarkdownView(
    markdown: String,
    fontSizeSp: Float = 14f,
    modifier: Modifier = Modifier
) {
    val palette = LocalGlassPalette.current
    val clipboard = LocalClipboardManager.current
    val blocks = parseBlocks(markdown)

    SelectionContainer(modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            blocks.forEach { block ->
                when (block) {
                    is MdBlock.CodeBlock -> {
                        val shape = RoundedCornerShape(12.dp)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .background(palette.codeBg, shape)
                                .border(1.dp, palette.glassBorder, shape)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(palette.glassTop)
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = block.language.ifBlank { "code" },
                                    color = palette.textSecondary,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { clipboard.setText(AnnotatedString(block.code)) }
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    VectorIcon(IconKind.COPY, palette.textSecondary, size = 12.dp)
                                    Text("Copy", color = palette.textSecondary, fontSize = 11.sp)
                                }
                            }
                            Text(
                                text = block.code,
                                color = palette.textPrimary,
                                fontSize = (fontSizeSp - 1.5f).coerceAtLeast(11.5f).sp,
                                lineHeight = (fontSizeSp + 4f).sp,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(12.dp)
                            )
                        }
                    }

                    is MdBlock.TextBlock -> {
                        val lines = block.text.lines()
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            lines.forEach { rawLine ->
                                val line = rawLine.trimEnd()
                                when {
                                    line.isBlank() -> Unit
                                    line.startsWith("### ") -> Text(
                                        text = formatInline(line.removePrefix("### "), palette.textPrimary, palette.accent, palette.codeBg),
                                        color = palette.textPrimary,
                                        fontSize = (fontSizeSp + 1f).sp,
                                        fontWeight = FontWeight.SemiBold,
                                        lineHeight = (fontSizeSp + 7f).sp
                                    )
                                    line.startsWith("## ") -> Text(
                                        text = formatInline(line.removePrefix("## "), palette.textPrimary, palette.accent, palette.codeBg),
                                        color = palette.textPrimary,
                                        fontSize = (fontSizeSp + 2.5f).sp,
                                        fontWeight = FontWeight.Bold,
                                        lineHeight = (fontSizeSp + 8f).sp
                                    )
                                    line.startsWith("# ") -> Text(
                                        text = formatInline(line.removePrefix("# "), palette.textPrimary, palette.accent, palette.codeBg),
                                        color = palette.textPrimary,
                                        fontSize = (fontSizeSp + 4f).sp,
                                        fontWeight = FontWeight.Bold,
                                        lineHeight = (fontSizeSp + 10f).sp
                                    )
                                    line.startsWith("> ") -> Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(palette.glassBottom)
                                            .border(1.dp, palette.glassBorder, RoundedCornerShape(6.dp))
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = formatInline(line.removePrefix("> "), palette.textSecondary, palette.accent, palette.codeBg),
                                            color = palette.textSecondary,
                                            fontSize = fontSizeSp.sp,
                                            fontStyle = FontStyle.Italic,
                                            lineHeight = (fontSizeSp + 6f).sp
                                        )
                                    }
                                    line.trimStart().startsWith("- ") || line.trimStart().startsWith("* ") -> {
                                        val body = line.trimStart().drop(2)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text("•", color = palette.accent, fontSize = fontSizeSp.sp, fontWeight = FontWeight.Bold)
                                            Text(
                                                text = formatInline(body, palette.textPrimary, palette.accent, palette.codeBg),
                                                color = palette.textPrimary,
                                                fontSize = fontSizeSp.sp,
                                                lineHeight = (fontSizeSp + 6f).sp
                                            )
                                        }
                                    }
                                    else -> Text(
                                        text = formatInline(line, palette.textPrimary, palette.accent, palette.codeBg),
                                        color = palette.textPrimary,
                                        fontSize = fontSizeSp.sp,
                                        lineHeight = (fontSizeSp + 6f).sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun parseBlocks(input: String): List<MdBlock> {
    if (!input.contains("```")) return listOf(MdBlock.TextBlock(input))
    val result = mutableListOf<MdBlock>()
    val lines = input.lines()
    val textBuf = StringBuilder()
    val codeBuf = StringBuilder()
    var inCode = false
    var lang = ""

    fun flushText() {
        if (textBuf.isNotEmpty()) {
            result.add(MdBlock.TextBlock(textBuf.toString().trimEnd()))
            textBuf.clear()
        }
    }

    for (line in lines) {
        val trimmed = line.trimStart()
        if (trimmed.startsWith("```")) {
            if (!inCode) {
                flushText()
                inCode = true
                lang = trimmed.removePrefix("```").trim()
                codeBuf.clear()
            } else {
                result.add(MdBlock.CodeBlock(lang, codeBuf.toString().trimEnd()))
                inCode = false
                lang = ""
            }
        } else if (inCode) {
            codeBuf.appendLine(line)
        } else {
            textBuf.appendLine(line)
        }
    }
    if (inCode) {
        result.add(MdBlock.CodeBlock(lang, codeBuf.toString().trimEnd()))
    } else {
        flushText()
    }
    return result
}

private fun formatInline(
    raw: String,
    textColor: Color,
    accentColor: Color,
    codeBg: Color
): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < raw.length) {
        when {
            raw.startsWith("**", i) -> {
                val end = raw.indexOf("**", i + 2)
                if (end > i + 2) {
                    val startIdx = length
                    append(raw.substring(i + 2, end))
                    addStyle(SpanStyle(fontWeight = FontWeight.Bold, color = textColor), startIdx, length)
                    i = end + 2
                } else {
                    append(raw[i])
                    i++
                }
            }
            raw[i] == '`' -> {
                val end = raw.indexOf('`', i + 1)
                if (end > i + 1) {
                    val startIdx = length
                    append(raw.substring(i + 1, end))
                    addStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            color = accentColor,
                            background = codeBg
                        ),
                        startIdx,
                        length
                    )
                    i = end + 1
                } else {
                    append(raw[i])
                    i++
                }
            }
            else -> {
                append(raw[i])
                i++
            }
        }
    }
}
