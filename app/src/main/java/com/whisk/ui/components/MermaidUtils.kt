package com.whisk.ui.components

import org.json.JSONObject

object MermaidUtils {

    fun escapeHtml(text: String): String {
        return text.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;")
    }

    fun buildMermaidHtml(code: String, themeName: String, mermaidJs: String): String {
        val jsonCode = JSONObject.quote(code.trim())
        val safeTheme = if (themeName == "dark") "dark" else "default"

        return """
        <!DOCTYPE html>
        <html>
        <head>
            <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
            <style>
                * { box-sizing: border-box; }
                body {
                    margin: 0;
                    padding: 12px;
                    background-color: transparent;
                    display: flex;
                    justify-content: center;
                    align-items: center;
                    font-family: monospace;
                }
                .mermaid {
                    width: 100%;
                    display: flex;
                    justify-content: center;
                }
                svg {
                    max-width: 100% !important;
                    height: auto !important;
                }
            </style>
            <script>
            $mermaidJs
            try {
                if (window.mermaid) {
                    window.mermaid.initialize({
                        startOnLoad: false,
                        theme: '$safeTheme',
                        securityLevel: 'strict',
                        flowchart: { htmlLabels: false, curve: 'basis' }
                    });
                }
            } catch (e) {
                console.error("Mermaid initialize error", e);
            }
            </script>
            <script>
                document.addEventListener("DOMContentLoaded", function() {
                    try {
                        var container = document.getElementById("mermaid-target");
                        if (container) {
                            container.textContent = $jsonCode;
                        }
                        if (window.mermaid && typeof window.mermaid.run === 'function') {
                            window.mermaid.run();
                        } else if (window.mermaid && typeof window.mermaid.init === 'function') {
                            window.mermaid.init(undefined, ".mermaid");
                        }
                    } catch (e) {
                        console.error("Mermaid render error", e);
                    }
                });
            </script>
        </head>
        <body>
            <div class="mermaid" id="mermaid-target"></div>
        </body>
        </html>
        """.trimIndent()
    }
}
