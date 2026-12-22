package com.whisk.ui.components

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MermaidSecurityTest {

    @Test
    fun testScriptInjectionIsHtmlEncoded() {
        val maliciousCode = "graph TD\n  A[Start] --> B[End]\n</div><script>alert('XSS')</script>"
        val htmlEncodedCode = MermaidUtils.escapeHtml(maliciousCode)

        assertFalse("Encoded output must not contain raw script tags", htmlEncodedCode.contains("<script>"))
        assertTrue("Encoded output must convert < to &lt;", htmlEncodedCode.contains("&lt;script&gt;"))
        assertTrue("Encoded output must convert > to &gt;", htmlEncodedCode.contains("&gt;"))
    }

    @Test
    fun testBuildMermaidHtmlUsesStrictSecurityAndQuoting() {
        val maliciousCode = "graph TD\n  A[Start] --> B[End]\n<img src=x onerror=alert(1)>"
        val html = MermaidUtils.buildMermaidHtml(maliciousCode, "dark", "// fake JS")

        assertTrue("HTML must set strict security level", html.contains("securityLevel: 'strict'"))
        assertFalse("Raw script/HTML tag must not be unquoted in body", html.contains("<div class=\"mermaid\" id=\"mermaid-target\"><img"))
        assertTrue("HTML must contain target container for textContent assignment", html.contains("<div class=\"mermaid\" id=\"mermaid-target\"></div>"))
    }
}
