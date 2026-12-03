package com.anki.stepbystep.ui.components

/**
 * Wraps a rendered Anki card in a responsive document for the local WebView.
 * Deck CSS is retained, while the app's readability layer is appended last so a white
 * deck stylesheet cannot turn a dark study session into a bright flash.
 */
object CardHtml {

    fun build(bodyHtml: String, deckCss: String, dark: Boolean, textScale: Int = 85): String {
        // A deck that ships its own design (colours, pills, boxes) is shown exactly as its author
        // made it, the way Anki does: the body gets class "card" and no colour is forced over it.
        if (deckCss.isNotBlank()) return designed(bodyHtml, deckCss, textScale)
        val background = if (dark) "#0F0F17" else "#FFFFFF"
        val surface = if (dark) "#17171F" else "#FFFFFF"
        val foreground = if (dark) "#F4F4FA" else "#14161F"
        val muted = if (dark) "#A9A9BE" else "#505974"
        val accent = if (dark) "#C4B5FD" else "#6D28D9"
        val border = if (dark) "#2E2E3E" else "#E2DFEE"
        return """
            <!doctype html>
            <html dir="auto">
            <head>
            <meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=3, user-scalable=yes">
            <style>
              /* Deck author styles are intentionally kept so custom cards remain recognizable. */
              $deckCss

              :root { color-scheme: ${if (dark) "dark" else "light"}; }
              html, body {
                margin: 0; padding: 0; min-height: 100%;
                background: $background !important;
                color: $foreground !important;
                font-family: -apple-system, "Noto Naskh Arabic", "Segoe UI", Roboto, sans-serif;
                font-size: 16px;
                line-height: 1.55;
                -webkit-text-size-adjust: 100%;
                word-wrap: break-word;
              }
              body { overscroll-behavior-y: contain; }
              .asbs-wrap {
                min-height: calc(100vh - 24px);
                box-sizing: border-box;
                padding: 16px 14px 22px;
                text-align: center;
                background: $surface !important;
                color: $foreground !important;
                border: 1px solid $border;
                border-radius: 20px;
              }
              .asbs-wrap, .asbs-wrap * { color: inherit; }
              .asbs-content {
                zoom: ${textScale.coerceIn(65, 125)}%;
                min-height: 100%;
              }
              .asbs-wrap a { color: $accent !important; }
              img, video, iframe {
                display: inline-block;
                max-width: 100%;
                max-height: 58vh;
                height: auto;
                border-radius: 12px;
                object-fit: contain;
              }
              img { background: transparent; }
              audio { width: 100%; margin-top: 12px; }
              table { max-width: 100%; border-collapse: collapse; margin: 0 auto; overflow: auto; }
              td, th { border: 1px solid $border; padding: 7px 10px; }
              hr { border: none; border-top: 1px solid $border; margin: 20px 0; }
              .cloze { color: $accent !important; font-weight: 800; }
              .hint summary { color: $accent !important; cursor: pointer; padding: 8px; }
              pre, code { text-align: start; direction: ltr; white-space: pre-wrap; }
              blockquote { margin: 14px 0; padding: 10px 14px; border-inline-start: 3px solid $accent; color: $muted !important; }
              input, textarea, button, select { font: inherit; max-width: 100%; }
            </style>
            </head>
            <body><div class="asbs-wrap"><div class="asbs-content">$bodyHtml</div></div></body>
            </html>
        """.trimIndent()
    }

    private fun designed(bodyHtml: String, deckCss: String, textScale: Int): String = """
            <!doctype html>
            <html dir="auto">
            <head>
            <meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=3, user-scalable=yes">
            <style>
              html, body { margin: 0; padding: 0; min-height: 100%; -webkit-text-size-adjust: 100%; word-wrap: break-word; }
              .card { min-height: 100vh; box-sizing: border-box; padding: 12px; }
              .asbs-content { zoom: ${textScale.coerceIn(65, 125)}%; }
              img, video { max-width: 100%; height: auto; }
              $deckCss
            </style>
            </head>
            <body class="card nightMode-off"><div class="asbs-content">$bodyHtml</div></body>
            </html>
        """.trimIndent()
}
