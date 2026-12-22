package com.whisk.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.whisk.domain.model.Note
import com.whisk.ui.theme.VercelMonoFontFamily

enum class EditorMode {
    EDIT, PREVIEW, SPLIT
}

class MarkdownVisualTransformation(
    private val primaryColor: Color,
    private val codeColor: Color,
    private val keywordColor: Color,
    private val headerColor: Color,
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val builder = AnnotatedString.Builder(text)
        val str = text.text
        if (str.isEmpty()) return TransformedText(text, OffsetMapping.Identity)

        val lines = str.lines()
        var inCode = false

        val keywords = setOf(
            "fun", "val", "var", "class", "import", "return", "if", "else",
            "function", "let", "const", "def", "select", "from", "where", "async", "await",
        )
        val keywordRegex = Regex("\\b(" + keywords.joinToString("|") + ")\\b", RegexOption.IGNORE_CASE)
        val linkRegex = Regex("\\[\\[(.*?)]]")
        val headerRegex = Regex("^#{1,3}\\s.*")

        for (match in linkRegex.findAll(str)) {
            val start = match.range.first.coerceIn(0, str.length)
            val end = (match.range.last + 1).coerceIn(0, str.length)
            builder.addStyle(
                SpanStyle(color = primaryColor, fontWeight = FontWeight.Bold),
                start,
                end,
            )
        }

        var charOffset = 0
        lines.forEach { line ->
            val lineEnd = (charOffset + line.length).coerceIn(0, str.length)
            val currentOffset = charOffset.coerceIn(0, str.length)

            if (line.trim().startsWith("```")) {
                inCode = !inCode
                builder.addStyle(
                    SpanStyle(fontFamily = FontFamily.Monospace, color = codeColor, fontWeight = FontWeight.Bold),
                    currentOffset,
                    lineEnd,
                )
            } else if (inCode) {
                builder.addStyle(SpanStyle(fontFamily = FontFamily.Monospace), currentOffset, lineEnd)
                for (km in keywordRegex.findAll(line)) {
                    val kStart = (currentOffset + km.range.first).coerceIn(0, str.length)
                    val kEnd = (currentOffset + km.range.last + 1).coerceIn(0, str.length)
                    builder.addStyle(
                        SpanStyle(color = keywordColor, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace),
                        kStart,
                        kEnd,
                    )
                }
            } else if (headerRegex.matches(line)) {
                builder.addStyle(
                    SpanStyle(color = headerColor, fontWeight = FontWeight.Bold),
                    currentOffset,
                    lineEnd,
                )
            }
            charOffset = lineEnd + 1
        }

        return TransformedText(builder.toAnnotatedString(), OffsetMapping.Identity)
    }
}

@Composable
fun MarkdownEditor(
    title: String,
    onTitleChange: (String) -> Unit,
    body: String,
    onBodyChange: (String) -> Unit,
    onLinkClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    allNotes: List<Note> = emptyList(),
) {
    EnhancedMarkdownEditor(
        title = title,
        onTitleChange = onTitleChange,
        body = body,
        onBodyChange = onBodyChange,
        onLinkClick = onLinkClick,
        modifier = modifier,
        allNotes = allNotes,
    )
}

@Composable
fun RenderMarkdownPreview(
    body: String,
    onLinkClick: (String) -> Unit,
    onBodyChange: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    if (body.isBlank()) {
        Text(
            text = "No content to display",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = modifier.padding(vertical = 12.dp),
        )
        return
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    val codeBgColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current

    val lines = body.lines()
    var i = 0
    val totalLines = lines.size

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        while (i < totalLines) {
            val line = lines[i]
            val trimmed = line.trim()

            // Code Fence block parsing
            if (trimmed.startsWith("```")) {
                val lang = trimmed.removePrefix("```").trim()
                val codeBuilder = StringBuilder()
                i++
                while (i < totalLines && !lines[i].trim().startsWith("```")) {
                    codeBuilder.append(lines[i]).append("\n")
                    i++
                }
                val codeContent = codeBuilder.toString().trimEnd()

                if (lang.equals("mermaid", ignoreCase = true)) {
                    MermaidDiagramView(code = codeContent, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
                } else {
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        CodeBlockView(code = codeContent, language = lang.ifBlank { "text" })
                    }
                }
                i++
                continue
            }

            // Callout note parsing
            if (trimmed.startsWith("> [!")) {
                val type = trimmed.substringAfter("> [!").substringBefore("]").uppercase()
                val calloutTitle = trimmed.substringAfter("]", "").trim()
                val calloutBody = StringBuilder()
                if (calloutTitle.isNotBlank()) calloutBody.append(calloutTitle).append("\n")
                i++
                while (i < totalLines && lines[i].trim().startsWith(">")) {
                    calloutBody.append(lines[i].trim().removePrefix(">").trim()).append("\n")
                    i++
                }
                val (calloutColor, iconVector) = when (type) {
                    "WARNING" -> Color(0xFFEF4444) to Icons.Default.Warning
                    "IMPORTANT" -> Color(0xFF8B5CF6) to Icons.Default.Info
                    "TIP" -> Color(0xFF10B981) to Icons.Default.AutoAwesome
                    else -> primaryColor to Icons.Default.Info
                }
                Card(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = calloutColor.copy(alpha = 0.1f)),
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                        Icon(imageVector = iconVector, contentDescription = null, tint = calloutColor, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(text = type, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = calloutColor)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = calloutBody.toString().trim(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
                continue
            }

            // Blockquote parsing > (not callouts)
            if (trimmed.startsWith(">")) {
                val quoteLines = mutableListOf<String>()
                while (i < totalLines && lines[i].trim().startsWith(">") && !lines[i].trim().startsWith("> [!")) {
                    quoteLines.add(lines[i].trim().removePrefix(">").trim())
                    i++
                }
                val quoteContent = quoteLines.joinToString("\n")
                if (quoteContent.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .background(primaryColor.copy(alpha = 0.05f), shape = RoundedCornerShape(6.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(24.dp)
                                .background(primaryColor, shape = RoundedCornerShape(2.dp)),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        val annotatedText = MarkdownParser.parseInlineMarkdown(quoteContent, primaryColor, onSurfaceColor, codeBgColor)
                        ClickableText(
                            text = annotatedText,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontStyle = FontStyle.Italic,
                            ),
                            onClick = { offset ->
                                annotatedText.getStringAnnotations(start = offset, end = offset).firstOrNull()?.let { annotation ->
                                    when (annotation.tag) {
                                        "NOTE_LINK" -> onLinkClick(annotation.item)
                                        "URL_LINK" -> {
                                            try { uriHandler.openUri(annotation.item) } catch (_: Exception) {}
                                        }
                                    }
                                }
                            },
                        )
                    }
                }
                continue
            }

            // Markdown Table parsing (lines with '|')
            if (trimmed.startsWith("|") && trimmed.endsWith("|") && trimmed.count { it == '|' } >= 2) {
                val tableLines = mutableListOf<String>()
                while (i < totalLines && lines[i].trim().startsWith("|") && lines[i].trim().endsWith("|")) {
                    tableLines.add(lines[i].trim())
                    i++
                }
                if (tableLines.isNotEmpty()) {
                    val rows = tableLines.filterNot { it.contains("---") }.map { rowStr ->
                        rowStr.split("|").drop(1).dropLast(1).map { it.trim() }
                    }
                    if (rows.isNotEmpty()) {
                        val headerRow = rows.first()
                        val dataRows = rows.drop(1)
                        Card(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            shape = RoundedCornerShape(8.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                // Header Row
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(primaryColor.copy(alpha = 0.12f), RoundedCornerShape(4.dp))
                                        .padding(8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    headerRow.forEach { cellText ->
                                        Text(
                                            text = cellText,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = primaryColor,
                                            modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                                        )
                                    }
                                }
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                                // Data Rows
                                dataRows.forEach { row ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp, horizontal = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        row.forEach { cellText ->
                                            val annotatedCell = MarkdownParser.parseInlineMarkdown(cellText, primaryColor, onSurfaceColor, codeBgColor)
                                            Text(
                                                text = annotatedCell,
                                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = VercelMonoFontFamily),
                                                color = onSurfaceColor,
                                                modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                continue
            }

            // Headings
            when {
                trimmed.startsWith("# ") -> {
                    Text(
                        text = trimmed.removePrefix("# ").trim(),
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                    )
                }
                trimmed.startsWith("## ") -> {
                    Text(
                        text = trimmed.removePrefix("## ").trim(),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
                    )
                }
                trimmed.startsWith("### ") -> {
                    Text(
                        text = trimmed.removePrefix("### ").trim(),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                    )
                }
                trimmed == "---" || trimmed == "***" -> {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f), thickness = 1.dp, modifier = Modifier.padding(vertical = 8.dp))
                }
                trimmed.startsWith("- [ ] ") || trimmed.startsWith("- [x] ") -> {
                    val isChecked = trimmed.startsWith("- [x] ")
                    val taskText = trimmed.removePrefix(if (isChecked) "- [x] " else "- [ ] ").trim()
                    val leadingSpaces = line.takeWhile { it == ' ' || it == '\t' }
                    val indentDp = (leadingSpaces.length / 2 * 12).dp
                    val lineIdx = i
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp)
                            .padding(start = indentDp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = isChecked,
                            onCheckedChange = { checked ->
                                if (onBodyChange != null) {
                                    val newLines = lines.toMutableList()
                                    val prefix = if (checked) "- [x] " else "- [ ] "
                                    newLines[lineIdx] = leadingSpaces + prefix + taskText
                                    onBodyChange(newLines.joinToString("\n"))
                                }
                            },
                            colors = CheckboxDefaults.colors(checkedColor = primaryColor),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        val annotatedTask = MarkdownParser.parseInlineMarkdown(taskText, primaryColor, onSurfaceColor, codeBgColor)
                        ClickableText(
                            text = annotatedTask,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                color = if (isChecked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                textDecoration = if (isChecked) TextDecoration.LineThrough else TextDecoration.None,
                            ),
                            onClick = { offset ->
                                annotatedTask.getStringAnnotations(start = offset, end = offset).firstOrNull()?.let { annotation ->
                                    when (annotation.tag) {
                                        "NOTE_LINK" -> onLinkClick(annotation.item)
                                        "URL_LINK" -> {
                                            try { uriHandler.openUri(annotation.item) } catch (_: Exception) {}
                                        }
                                    }
                                }
                            },
                        )
                    }
                }
                // Numbered list parsing (e.g. "1. ", "2. ")
                Regex("^(\\s*)(\\d+)\\.\\s+(.*)$").matches(line) -> {
                    val matchResult = Regex("^(\\s*)(\\d+)\\.\\s+(.*)$").find(line)!!
                    val leadingSpaces = matchResult.groupValues[1]
                    val num = matchResult.groupValues[2]
                    val itemText = matchResult.groupValues[3]
                    val indentDp = (leadingSpaces.length / 2 * 12).dp
                    Row(
                        modifier = Modifier
                            .padding(vertical = 2.dp)
                            .padding(start = 4.dp + indentDp, end = 4.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            text = "$num.",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Bold,
                            color = primaryColor,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        val annotatedText = MarkdownParser.parseInlineMarkdown(itemText, primaryColor, onSurfaceColor, codeBgColor)
                        ClickableText(
                            text = annotatedText,
                            style = MaterialTheme.typography.bodyLarge.copy(color = onSurfaceColor),
                            onClick = { offset ->
                                annotatedText.getStringAnnotations(start = offset, end = offset).firstOrNull()?.let { annotation ->
                                    when (annotation.tag) {
                                        "NOTE_LINK" -> onLinkClick(annotation.item)
                                        "URL_LINK" -> {
                                            try { uriHandler.openUri(annotation.item) } catch (_: Exception) {}
                                        }
                                    }
                                }
                            },
                        )
                    }
                }
                trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                    val bulletText = trimmed.removePrefix("- ").removePrefix("* ").trim()
                    val leadingSpaces = line.takeWhile { it == ' ' || it == '\t' }
                    val indentDp = (leadingSpaces.length / 2 * 12).dp
                    Row(
                        modifier = Modifier
                            .padding(vertical = 2.dp)
                            .padding(start = 4.dp + indentDp, end = 4.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(text = "•", style = MaterialTheme.typography.bodyLarge, color = primaryColor)
                        Spacer(modifier = Modifier.width(8.dp))
                        val annotatedText = MarkdownParser.parseInlineMarkdown(bulletText, primaryColor, onSurfaceColor, codeBgColor)
                        ClickableText(
                            text = annotatedText,
                            style = MaterialTheme.typography.bodyLarge.copy(color = onSurfaceColor),
                            onClick = { offset ->
                                annotatedText.getStringAnnotations(start = offset, end = offset).firstOrNull()?.let { annotation ->
                                    when (annotation.tag) {
                                        "NOTE_LINK" -> onLinkClick(annotation.item)
                                        "URL_LINK" -> {
                                            try {
                                                uriHandler.openUri(annotation.item)
                                            } catch (_: Exception) {}
                                        }
                                    }
                                }
                            },
                        )
                    }
                }
                trimmed.isNotBlank() -> {
                    val annotatedText = MarkdownParser.parseInlineMarkdown(trimmed, primaryColor, onSurfaceColor, codeBgColor)
                    ClickableText(
                        text = annotatedText,
                        style = MaterialTheme.typography.bodyLarge.copy(color = onSurfaceColor),
                        onClick = { offset ->
                            annotatedText.getStringAnnotations(start = offset, end = offset).firstOrNull()?.let { annotation ->
                                when (annotation.tag) {
                                    "NOTE_LINK" -> onLinkClick(annotation.item)
                                    "URL_LINK" -> {
                                        try {
                                            uriHandler.openUri(annotation.item)
                                        } catch (_: Exception) {}
                                    }
                                }
                            }
                        },
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                }
            }
            i++
        }
    }
}
