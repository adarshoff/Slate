package com.slate.app.util

/**
 * A4 HTML templates for the PDF exports — a header band, meta row, sectioned
 * body and an NCERT-aligned footer. Mirrors the TeacherToolkit web app's
 * pdf-generator styling.
 */
object Templates {

    private fun esc(s: String) = s
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    /** Turn lightly-marked model output (## headings, **bold**, - bullets) into HTML. */
    private fun body(md: String): String {
        val out = StringBuilder()
        var inList = false
        for (rawLine in md.lines()) {
            val line = rawLine.trimEnd()
            when {
                line.isBlank() -> {
                    if (inList) { out.append("</ul>"); inList = false }
                    out.append("<div class=\"gap\"></div>")
                }
                line.startsWith("### ") -> { if (inList) { out.append("</ul>"); inList = false }; out.append("<h3>").append(inline(line.removePrefix("### "))).append("</h3>") }
                line.startsWith("## ") -> { if (inList) { out.append("</ul>"); inList = false }; out.append("<h2>").append(inline(line.removePrefix("## "))).append("</h2>") }
                line.startsWith("# ") -> { if (inList) { out.append("</ul>"); inList = false }; out.append("<h2>").append(inline(line.removePrefix("# "))).append("</h2>") }
                line.startsWith("- ") || line.startsWith("* ") || line.startsWith("• ") -> {
                    if (!inList) { out.append("<ul>"); inList = true }
                    out.append("<li>").append(inline(line.drop(2))).append("</li>")
                }
                Regex("^\\d+[.)] ").containsMatchIn(line) -> {
                    if (!inList) { out.append("<ul>"); inList = true }
                    out.append("<li>").append(inline(line.replaceFirst(Regex("^\\d+[.)] "), ""))).append("</li>")
                }
                else -> { if (inList) { out.append("</ul>"); inList = false }; out.append("<p>").append(inline(line)).append("</p>") }
            }
        }
        if (inList) out.append("</ul>")
        return out.toString()
    }

    private fun inline(s: String): String {
        var t = esc(s)
        t = Regex("\\*\\*(.+?)\\*\\*").replace(t) { "<strong>${it.groupValues[1]}</strong>" }
        t = Regex("\\*(.+?)\\*").replace(t) { "<em>${it.groupValues[1]}</em>" }
        return t
    }

    private const val CSS = """
      @page { size: A4; margin: 16mm; }
      * { margin: 0; padding: 0; box-sizing: border-box; }
      body { font-family: -apple-system, 'Segoe UI', Roboto, Arial, sans-serif; color: #22303f; font-size: 12px; line-height: 1.55; }
      .header { position: relative; background: linear-gradient(135deg, #3a63d0, #2947a8); color: #fff; padding: 22px 24px; border-radius: 10px; }
      .header h1 { font-size: 21px; font-weight: 700; }
      .header .qr { position: absolute; top: 14px; right: 14px; width: 74px; height: 74px; background: #fff; padding: 4px; border-radius: 6px; }
      .header .qr-cap { margin-top: 6px; font-size: 9px; opacity: .9; }
      .meta { display: flex; gap: 22px; flex-wrap: wrap; margin-top: 8px; font-size: 11px; opacity: .95; }
      .content { margin-top: 20px; }
      .content h2 { font-size: 14px; font-weight: 700; color: #22303f; background: #eef1f8; border-left: 4px solid #3a63d0; padding: 8px 12px; margin: 18px 0 8px; }
      .content h3 { font-size: 12.5px; font-weight: 700; margin: 12px 0 4px; color: #2947a8; }
      .content p { margin-bottom: 7px; }
      .content ul { margin: 4px 0 10px 18px; }
      .content li { margin-bottom: 3px; }
      .gap { height: 6px; }
      .lang { page-break-inside: avoid; margin-bottom: 14px; }
      .lang-tag { display: inline-block; font-size: 10px; font-weight: 700; text-transform: uppercase; letter-spacing: .06em; color: #0e9e77; border: 1px solid #0e9e77; border-radius: 5px; padding: 2px 7px; margin-bottom: 6px; }
      .day { border: 1px solid #dfe4ef; border-radius: 8px; margin-bottom: 12px; overflow: hidden; page-break-inside: avoid; }
      .day-h { background: #2c3a57; color: #fff; padding: 9px 13px; font-weight: 700; font-size: 12px; }
      .day-b { padding: 12px 13px; }
      .day-b .k { font-weight: 700; font-size: 10px; text-transform: uppercase; letter-spacing: .04em; color: #2c3a57; margin-top: 8px; }
      .ncert { background: #e9f6ef; border: 1px solid #0e9e77; color: #0b7a5c; border-radius: 4px; padding: 5px 9px; font-size: 10px; font-weight: 600; display: inline-block; margin-top: 4px; }
      .footer { margin-top: 26px; padding-top: 12px; border-top: 1px solid #dfe4ef; font-size: 10px; color: #7a869c; text-align: center; }
    """

    private fun page(
        title: String,
        meta: List<Pair<String, String>>,
        inner: String,
        qr: String = "",
        qrCaption: String = "",
    ) = """
      <!doctype html><html><head><meta charset="utf-8"><style>$CSS</style></head><body>
        <div class="header">
          ${if (qr.isBlank()) "" else "<img class=\"qr\" src=\"$qr\" alt=\"QR\"/>"}
          <h1>${esc(title)}</h1>
          <div class="meta">${meta.joinToString("") { "<span>${esc(it.first)}: <b>${esc(it.second)}</b></span>" }}</div>
          ${if (qrCaption.isBlank()) "" else "<div class=\"qr-cap\">${esc(qrCaption)}</div>"}
        </div>
        <div class="content">$inner</div>
        <div class="footer">Generated by Slate · aligned to the NCERT curriculum · on-device AI</div>
      </body></html>
    """.trimIndent()

    /** Hyper-local content — one section per language. */
    fun content(
        title: String,
        grades: String,
        source: String,
        model: String,
        perLanguage: List<Pair<String, String>>,
    ): String {
        val inner = perLanguage.joinToString("") { (lang, text) ->
            "<div class=\"lang\"><span class=\"lang-tag\">$lang</span>${body(text)}</div>"
        }
        return page(
            title.ifBlank { "Educational content" },
            listOf("Grades" to grades, "Source" to source, "Model" to model),
            inner,
        )
    }

    /** Differentiated worksheet / any single-body doc. Optional [qr] (a data: URI) + [qrCaption]. */
    fun doc(
        title: String,
        meta: List<Pair<String, String>>,
        markdown: String,
        qr: String = "",
        qrCaption: String = "",
    ): String = page(title, meta, body(markdown), qr, qrCaption)

    /** Weekly lesson plan from the planner JSON. */
    fun lessonPlan(
        title: String,
        grade: String,
        subject: String,
        objectives: List<String>,
        days: List<Day>,
    ): String {
        val obj = if (objectives.isEmpty()) "" else
            "<h2>Learning objectives</h2><ul>${objectives.joinToString("") { "<li>${esc(it)}</li>" }}</ul>"
        val sched = days.joinToString("") { d ->
            """
            <div class="day">
              <div class="day-h">${esc(d.day)} · ${d.minutes} min</div>
              <div class="day-b">
                <div>${esc(d.focus)}</div>
                ${if (d.ncert.isNotBlank()) "<div class=\"k\">NCERT</div><div class=\"ncert\">${esc(d.ncert)}</div>" else ""}
              </div>
            </div>
            """.trimIndent()
        }
        return page(
            title.ifBlank { "Weekly lesson plan" },
            listOf("Grade" to grade, "Subject" to subject),
            "$obj<h2>Daily schedule</h2>$sched",
        )
    }

    data class Day(val day: String, val minutes: Int, val focus: String, val ncert: String)

    /** Labelled diagram → printable vertical flowchart (nodes come pre-ordered along the flow). */
    fun diagram(
        title: String,
        nodes: List<DiagNode>,
        edges: List<DiagEdge>,
        notes: List<String>,
    ): String {
        fun edgeLabel(from: String, to: String) =
            edges.firstOrNull { it.from == from && it.to == to }?.label?.takeIf { it.isNotBlank() }

        val flow = StringBuilder("<div class=\"flow\">")
        nodes.forEachIndexed { i, n ->
            val cls = when (n.shape) { "ellipse", "circle" -> "node round"; "diamond" -> "node dia"; else -> "node" }
            flow.append("<div class=\"$cls\">${esc(n.label)}</div>")
            if (i < nodes.lastIndex) {
                val lbl = edgeLabel(n.id, nodes[i + 1].id)
                flow.append("<div class=\"arrow\">↓${if (lbl != null) "<span>${esc(lbl)}</span>" else ""}</div>")
            }
        }
        val cycle = nodes.size >= 3 && edges.any { it.from == nodes.last().id && it.to == nodes.first().id }
        if (cycle) flow.append("<div class=\"arrow\">↓</div><div class=\"repeat\">↻ the cycle repeats</div>")
        flow.append("</div>")

        val notesHtml = if (notes.isEmpty()) "" else
            "<h2>Notes for the teacher</h2><ul>${notes.joinToString("") { "<li>${esc(it)}</li>" }}</ul>"
        val extraCss = """
          <style>
            .flow { margin: 8px 0 4px; }
            .node { border: 2px solid #3a63d0; background: #eef1f8; color: #182031; border-radius: 8px;
                    padding: 11px 16px; text-align: center; font-weight: 600; font-size: 12.5px;
                    max-width: 420px; margin: 0 auto; page-break-inside: avoid; }
            .node.round { border-radius: 999px; }
            .node.dia { border-radius: 14px; transform: none; }
            .arrow { text-align: center; color: #3a63d0; font-size: 16px; line-height: 1.2; padding: 3px 0; }
            .arrow span { display: block; color: #5a6580; font-size: 10px; font-weight: 600; }
            .repeat { text-align: center; color: #3a63d0; font-weight: 700; font-size: 11px; margin-top: 2px; }
          </style>
        """.trimIndent()
        return page(title.ifBlank { "Diagram" }, emptyList(), "$extraCss$flow$notesHtml")
    }

    data class DiagNode(val id: String, val label: String, val x: Float, val y: Float, val shape: String)
    data class DiagEdge(val from: String, val to: String, val label: String)
}
