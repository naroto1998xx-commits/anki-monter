package com.anki.stepbystep.ui.components

/**
 * Wraps a rendered Anki card in a responsive document for the local WebView.
 * Deck CSS is retained, while the app's readability layer is appended last so a white
 * deck stylesheet cannot turn a dark study session into a bright flash.
 */
object CardHtml {

    fun build(bodyHtml: String, deckCss: String, dark: Boolean, textScale: Int = 85): String {
        val background = if (dark) "#0C1222" else "#FFFFFF"
        val surface = if (dark) "#151F35" else "#FFFFFF"
        val foreground = if (dark) "#F5F7FF" else "#14161F"
        val muted = if (dark) "#B7C2DE" else "#505974"
        val accent = if (dark) "#AAB3FF" else "#3448D0"
        val border = if (dark) "#2A3A5E" else "#DDE0F0"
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
}
