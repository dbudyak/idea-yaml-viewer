package com.yamlviewer

import com.intellij.ui.treeStructure.Tree
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.tree.TreeUtil
import java.awt.Component
import java.awt.Container
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.MouseEvent
import javax.swing.JComponent
import javax.swing.SwingUtilities
import javax.swing.ToolTipManager
import javax.swing.tree.TreeModel

/**
 * Tree that is always as wide as its viewport, so the renderer can cut values at the visible edge,
 * and that shows the full value of a cut or multi-line entry under the mouse as a tooltip.
 */
class YamlTree(model: TreeModel) : Tree(model) {

    companion object {
        /** Tooltip text wraps at this width (unscaled px) when a line is longer. */
        const val TOOLTIP_WRAP_WIDTH = 600
    }

    private var measuredWidth = -1
    private var remeasurePending = false
    private var remeasuring = false

    init {
        ToolTipManager.sharedInstance().registerComponent(this)
        addComponentListener(object : ComponentAdapter() {
            override fun componentResized(e: ComponentEvent) {
                if (width != measuredWidth) {
                    measuredWidth = width
                    // Row sizes depend on the width (values are cut to fit), so re-measure every row.
                    remeasure()
                }
            }
        })
    }

    /**
     * Called by the renderer when it measured a row whose x position was not known yet (rows are measured
     * while being inserted, before they have a row index), so the cached size may be too wide.
     * Coalesced into one re-measure of all rows once the current event is done.
     */
    fun requestRemeasure() {
        if (remeasurePending || remeasuring) return
        remeasurePending = true
        SwingUtilities.invokeLater {
            remeasurePending = false
            remeasure()
        }
    }

    private fun remeasure() {
        remeasuring = true
        try {
            TreeUtil.invalidateCacheAndRepaint(getUI())
            // Measure every row now, while requests from the renderer are ignored, so this cannot loop.
            getUI()?.getPreferredSize(this)
        } finally {
            remeasuring = false
        }
    }

    override fun getScrollableTracksViewportWidth(): Boolean = true

    override fun getToolTipText(event: MouseEvent): String? {
        val row = getRowForLocation(event.x, event.y)
        if (row < 0) return null
        val bounds = getRowBounds(row) ?: return null
        val node = getPathForRow(row)?.lastPathComponent ?: return null

        val component = cellRenderer.getTreeCellRendererComponent(
            this, node, isRowSelected(row), isExpanded(row), model.isLeaf(node), row, false,
        )
        component.setBounds(0, 0, bounds.width, bounds.height)
        layoutRecursively(component)

        var current: Component? = SwingUtilities.getDeepestComponentAt(component, event.x - bounds.x, event.y - bounds.y)
        while (current != null) {
            val full = (current as? JComponent)?.getClientProperty(YamlTreeCellRenderer.FULL_VALUE_KEY) as? String
            if (full != null) return ValueText.tooltipHtml(full, wrapWidth(full))
            if (current === component) break
            current = current.parent
        }
        return null
    }

    private fun wrapWidth(value: String): Int? {
        val limit = JBUI.scale(TOOLTIP_WRAP_WIDTH)
        val metrics = getFontMetrics(font)
        val widest = value.take(ValueText.MAX_TOOLTIP_CHARS).lineSequence().maxOfOrNull { metrics.stringWidth(it) } ?: 0
        return if (widest > limit) limit else null
    }

    private fun layoutRecursively(component: Component) {
        if (component is Container) {
            component.doLayout()
            component.components.forEach { layoutRecursively(it) }
        }
    }
}
