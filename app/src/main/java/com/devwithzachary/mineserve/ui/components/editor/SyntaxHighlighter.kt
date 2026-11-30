package com.devwithzachary.mineserve.ui.components.editor

import androidx.compose.ui.text.AnnotatedString
import com.devwithzachary.mineserve.designsystem.components.CodeSyntaxHighlighter

object SyntaxHighlighter {
    val ColorKey = CodeSyntaxHighlighter.ColorKey
    val ColorString = CodeSyntaxHighlighter.ColorString
    val ColorNumberBool = CodeSyntaxHighlighter.ColorNumberBool
    val ColorComment = CodeSyntaxHighlighter.ColorComment
    val ColorHeader = CodeSyntaxHighlighter.ColorHeader
    val ColorDelimiter = CodeSyntaxHighlighter.ColorDelimiter
    val ColorDefault = CodeSyntaxHighlighter.ColorDefault

    fun highlight(text: String, extension: String): AnnotatedString =
        CodeSyntaxHighlighter.highlight(text, extension)
}
