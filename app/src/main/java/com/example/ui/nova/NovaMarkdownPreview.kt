package com.example.ui.nova

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NovaPalette
import com.example.ui.theme.PlusJakartaSansFamily
import com.example.util.MarkdownBlock
import com.example.util.NovaEngine
import com.example.util.RichTextMarkdown

@Composable
fun NovaMarkdownPreview(
    source: String,
    palette: NovaPalette,
    modifier: Modifier = Modifier
) {
    val blocks = remember(source) { NovaEngine.parseMarkdownBlocks(source) }

    Column(
        modifier = modifier
            .background(palette.bg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (blocks.isEmpty()) {
            Text(
                text = "Nothing to preview yet.",
                color = palette.muted,
                fontFamily = PlusJakartaSansFamily,
                fontSize = 14.sp
            )
        } else {
            blocks.forEach { block ->
                RenderMarkdownBlock(block, palette)
            }
        }
    }
}

@Composable
private fun RenderMarkdownBlock(block: MarkdownBlock, palette: NovaPalette) {
    when (block) {
        is MarkdownBlock.Heading -> {
            val sizeSp = when (block.level) {
                1 -> 26.sp
                2 -> 21.sp
                3 -> 17.sp
                else -> 15.sp
            }
            val annotated = remember(block.text, palette) {
                RichTextMarkdown.toAnnotatedString(block.text, palette.accentText, palette.surface2, JetBrainsMonoFamily)
            }
            Text(
                text = annotated,
                color = palette.text,
                fontFamily = PlusJakartaSansFamily,
                fontWeight = FontWeight.Bold,
                fontSize = sizeSp,
                lineHeight = sizeSp * 1.28f,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        is MarkdownBlock.Paragraph -> {
            val annotated = remember(block.text, palette) {
                RichTextMarkdown.toAnnotatedString(block.text, palette.accentText, palette.surface2, JetBrainsMonoFamily)
            }
            Text(
                text = annotated,
                color = palette.text,
                fontFamily = PlusJakartaSansFamily,
                fontSize = 15.sp,
                lineHeight = 24.sp
            )
        }

        is MarkdownBlock.CodeBlock -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surface, RoundedCornerShape(8.dp))
                    .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp)
            ) {
                Text(
                    text = block.code,
                    color = palette.text,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 13.sp,
                    lineHeight = 20.sp
                )
            }
        }

        is MarkdownBlock.BlockQuote -> {
            val borderColor = palette.border
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        drawLine(
                            color = borderColor,
                            start = Offset(4f, 0f),
                            end = Offset(4f, size.height),
                            strokeWidth = 8f
                        )
                    }
                    .padding(start = 14.dp, top = 2.dp, bottom = 2.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                block.blocks.forEach { inner -> RenderMarkdownBlock(inner, palette) }
            }
        }

        is MarkdownBlock.ListBlock -> {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                block.items.forEachIndexed { idx, item ->
                    Row(
                        verticalAlignment = Alignment.Top,
                        modifier = Modifier.padding(start = 6.dp)
                    ) {
                        if (item.isTask) {
                            Icon(
                                imageVector = if (item.checked) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
                                contentDescription = null,
                                tint = if (item.checked) palette.accent else palette.muted,
                                modifier = Modifier
                                    .padding(top = 3.dp)
                                    .size(16.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                        } else {
                            Text(
                                text = if (block.ordered) "${idx + 1}." else "•",
                                color = palette.muted,
                                fontFamily = PlusJakartaSansFamily,
                                fontSize = 15.sp,
                                modifier = Modifier.width(22.dp)
                            )
                        }
                        val annotated = remember(item.text, palette) {
                            RichTextMarkdown.toAnnotatedString(item.text, palette.accentText, palette.surface2, JetBrainsMonoFamily)
                        }
                        Text(
                            text = annotated,
                            color = palette.text,
                            fontFamily = PlusJakartaSansFamily,
                            fontSize = 15.sp,
                            lineHeight = 22.sp
                        )
                    }
                }
            }
        }

        is MarkdownBlock.TableBlock -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .border(1.dp, palette.border, RoundedCornerShape(6.dp))
            ) {
                Row(modifier = Modifier.background(palette.surface)) {
                    block.headers.forEach { h ->
                        Text(
                            text = h,
                            color = palette.text,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            modifier = Modifier
                                .width(120.dp)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
                HorizontalDivider(color = palette.border)
                block.rows.forEach { r ->
                    Row {
                        block.headers.indices.forEach { col ->
                            Text(
                                text = r.getOrElse(col) { "" },
                                color = palette.text,
                                fontSize = 13.sp,
                                modifier = Modifier
                                    .width(120.dp)
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                    HorizontalDivider(color = palette.border.copy(alpha = 0.5f))
                }
            }
        }

        MarkdownBlock.HorizontalRule -> {
            HorizontalDivider(
                color = palette.border,
                modifier = Modifier.padding(vertical = 6.dp)
            )
        }
    }
}
