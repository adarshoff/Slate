package com.slate.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.slate.app.util.Json
import com.slate.app.util.Json.objects

/** A parsed labelled diagram. x/y (0..1) are kept only for the printable PDF template. */
data class Diagram(
    val title: String,
    val nodes: List<Node>,
    val edges: List<Edge>,
    val notes: List<String>,
) {
    data class Node(val id: String, val label: String, val x: Float, val y: Float, val shape: String)
    data class Edge(val from: String, val to: String, val label: String)

    /** true when the last node flows back to the first — draw a "repeats" hint. */
    val isCycle: Boolean
        get() = nodes.size >= 3 && edges.any { it.from == nodes.last().id && it.to == nodes.first().id }

    /** The edge label between two consecutive flow nodes, if any. */
    fun edgeLabel(fromId: String, toId: String): String =
        edges.firstOrNull { it.from == fromId && it.to == toId }?.label?.takeIf { it.isNotBlank() } ?: ""

    companion object {
        fun parse(raw: String): Diagram? {
            val o = Json.obj(raw) ?: return null
            val nodes = o.optJSONArray("nodes")?.objects()?.mapNotNull {
                val label = it.optString("label").trim().let { l -> if (l.length > 90) l.take(87) + "…" else l }
                Node(
                    it.optString("id").ifBlank { label },
                    label,
                    it.optDouble("x", 0.5).toFloat().coerceIn(0.05f, 0.95f),
                    it.optDouble("y", 0.5).toFloat().coerceIn(0.05f, 0.95f),
                    it.optString("shape", "box"),
                ).takeIf { n -> n.label.isNotBlank() }
            }?.distinctBy { it.label.lowercase() } ?: return null
            if (nodes.isEmpty()) return null
            val ids = nodes.map { it.id }.toSet()
            val edges = o.optJSONArray("edges")?.objects()?.mapNotNull {
                val f = it.optString("from"); val t = it.optString("to")
                if (f in ids && t in ids && f != t) Edge(f, t, it.optString("label").trim()) else null
            } ?: emptyList()
            val notes = o.optJSONArray("notes")?.let { a -> (0 until a.length()).map { a.getString(it).trim() } }
                ?.filter { it.isNotBlank() && it.lowercase() !in EXAMPLE_ECHOES } ?: emptyList()
            return Diagram(o.optString("title").trim(), order(nodes, edges), edges, notes)
        }

        /** Phrases lifted verbatim from the prompt's example — a small model sometimes echoes them. */
        private val EXAMPLE_ECHOES = setOf(
            "draw arrows in a loop so students see it never stops",
            "one thing to point out", "a tip for the teacher",
        )

        /** Order nodes along the edge chain from the node with no incoming edge, so the flow reads top-to-bottom. */
        private fun order(nodes: List<Node>, edges: List<Edge>): List<Node> {
            if (edges.isEmpty()) return nodes
            val byId = nodes.associateBy { it.id }
            val next = edges.groupBy({ it.from }, { it.to })
            val incoming = edges.map { it.to }.toSet()
            val start = nodes.firstOrNull { it.id !in incoming } ?: nodes.first()
            val out = ArrayList<Node>(nodes.size)
            val seen = HashSet<String>()
            var cur: String? = start.id
            while (cur != null && seen.add(cur)) {
                byId[cur]?.let(out::add)
                cur = next[cur]?.firstOrNull { it !in seen }
            }
            nodes.forEach { if (seen.add(it.id)) out.add(it) }
            return out
        }
    }
}

/**
 * Blackboard-style flowchart: each step is a full-width card, connected top-to-bottom
 * by a labelled arrow. Full-width cards wrap long text cleanly, which a small model
 * tends to produce, and the vertical flow is what a teacher copies onto the board.
 */
@Composable
fun DiagramView(diagram: Diagram, accent: Color, modifier: Modifier = Modifier) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        diagram.nodes.forEachIndexed { i, node ->
            NodeCard(node, accent, onSurface)
            if (i < diagram.nodes.lastIndex) {
                Connector(diagram.edgeLabel(node.id, diagram.nodes[i + 1].id), accent, onSurface)
            }
        }
        if (diagram.isCycle) {
            Connector("", accent, onSurface)
            Text(
                "↻  the cycle repeats",
                color = accent,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun NodeCard(node: Diagram.Node, accent: Color, textColor: Color) {
    val shape = when (node.shape) {
        "ellipse", "circle" -> RoundedCornerShape(50)
        "diamond" -> RoundedCornerShape(14.dp)
        else -> RoundedCornerShape(10.dp)
    }
    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(accent.copy(alpha = 0.16f))
            .border(1.5.dp, accent.copy(alpha = 0.8f), shape)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            node.label,
            color = textColor,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun Connector(label: String, accent: Color, textColor: Color) {
    Column(
        Modifier.padding(vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("↓", color = accent, style = MaterialTheme.typography.titleMedium)
        if (label.isNotBlank()) {
            Text(
                label,
                color = textColor.copy(alpha = 0.7f),
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
            )
        }
    }
}
