package com.yamlviewer

import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.ui.SimpleColoredComponent
import java.awt.Component
import java.awt.Container
import java.awt.Point
import java.awt.event.MouseEvent
import javax.swing.SwingUtilities

class YamlTreeTooltipTest : BasePlatformTestCase() {

    override fun getTestDataPath(): String = "src/test/resources/testdata"

    private fun buildTree(width: Int): YamlTree {
        val psi = myFixture.configureByFile("long-values.yaml")
        val tree = YamlTree(YamlTreeModel(psi)).apply {
            cellRenderer = YamlTreeCellRenderer()
            isRootVisible = false
            showsRootHandles = true
            rowHeight = -1
        }
        tree.setSize(width, 2000)
        var row = 0
        while (row < tree.rowCount) {
            tree.expandRow(row)
            row++
        }
        // Rows measured during insertion are re-measured on the next event; let that happen.
        PlatformTestUtil.dispatchAllInvocationEventsInIdeEventQueue()
        return tree
    }

    /** Row whose node has the given key (or the leaf group that contains it). */
    private fun rowOf(tree: YamlTree, key: String): Int {
        for (row in 0 until tree.rowCount) {
            val node = tree.getPathForRow(row).lastPathComponent as? YamlViewerTreeNode ?: continue
            if (node.key == key || node.leafEntries.any { it.key == key }) return row
        }
        error("no row for $key")
    }

    /** Tree coordinates of the centre of the value shown next to [key]. */
    private fun valuePoint(tree: YamlTree, key: String): Point {
        val row = rowOf(tree, key)
        val bounds = tree.getRowBounds(row)
        val path = tree.getPathForRow(row)
        val component = tree.cellRenderer.getTreeCellRendererComponent(
            tree, path.lastPathComponent, false, tree.isExpanded(row), tree.model.isLeaf(path.lastPathComponent), row, false,
        )
        component.setBounds(0, 0, bounds.width, bounds.height)
        layoutAll(component)
        val keyLabel = findKeyLabel(component, key) ?: error("no key label $key")
        val rowPanel = keyLabel.parent
        val value = rowPanel.getComponent(rowPanel.components.indexOf(keyLabel) + 1)
        val centre = SwingUtilities.convertPoint(rowPanel, value.x + value.width / 2, value.y + value.height / 2, component)
        return Point(bounds.x + centre.x, bounds.y + centre.y)
    }

    private fun layoutAll(c: Component) {
        if (c is Container) {
            c.doLayout()
            c.components.forEach { layoutAll(it) }
        }
    }

    private fun findKeyLabel(c: Component, key: String): SimpleColoredComponent? {
        if (c is SimpleColoredComponent && c.getCharSequence(false).toString() == key) return c
        if (c is Container) c.components.forEach { child -> findKeyLabel(child, key)?.let { return it } }
        return null
    }

    /** Tooltip text with the HTML spacing and wrapping undone, for content assertions. */
    private fun plain(html: String): String = html.replace("&nbsp;", " ").replace("<br>", " ")

    private fun tooltipAt(tree: YamlTree, p: Point): String? =
        tree.getToolTipText(MouseEvent(tree, MouseEvent.MOUSE_MOVED, 0L, 0, p.x, p.y, 0, false))

    fun `test cut value has tooltip with full text`() {
        val tree = buildTree(300)
        val tip = tooltipAt(tree, valuePoint(tree, "description"))
        assertNotNull(tip)
        assertTrue(tip!!, plain(tip).contains("must be cut with an ellipsis."))
    }

    fun `test short value has no tooltip`() {
        val tree = buildTree(300)
        assertNull(tooltipAt(tree, valuePoint(tree, "title")))
    }

    fun `test tooltip targets entry under mouse`() {
        val tree = buildTree(300)
        val tip = tooltipAt(tree, valuePoint(tree, "description"))
        assertNotNull(tip)
        assertFalse(tip!!, tip.contains("Short"))
        assertFalse(tip, tip.contains("bold"))
    }

    fun `test html value is escaped in tooltip`() {
        val tree = buildTree(120)
        val tip = tooltipAt(tree, valuePoint(tree, "summary"))
        assertNotNull(tip)
        assertTrue(tip!!, plain(tip).contains("&lt;b&gt;bold &amp; co&lt;/b&gt;"))
    }

    fun `test multi-line scalar has tooltip even when it fits`() {
        val tree = buildTree(2000)
        val tip = tooltipAt(tree, valuePoint(tree, "notes"))
        assertNotNull(tip)
        assertTrue(tip!!, tip.contains("first&nbsp;line<br>second&nbsp;line"))
    }

    fun `test very narrow tree does not throw`() {
        val tree = buildTree(40)
        for (row in 0 until tree.rowCount) {
            val bounds = tree.getRowBounds(row)
            tooltipAt(tree, Point(bounds.x + bounds.width / 2, bounds.y + bounds.height / 2))
            val path = tree.getPathForRow(row)
            tree.cellRenderer.getTreeCellRendererComponent(
                tree, path.lastPathComponent, false, true, false, row, false,
            )
        }
    }

    fun `test row never wider than tree`() {
        for (width in listOf(260, 300, 333, 420)) {
            val tree = buildTree(width)
            for (row in 0 until tree.rowCount) {
                val bounds = tree.getRowBounds(row)
                assertTrue("width $width: row $row ends at ${bounds.maxX}", bounds.maxX <= tree.width)
            }
        }
    }

    fun `test single-line folded scalar has no tooltip`() {
        val tree = buildTree(2000)
        assertNull(tooltipAt(tree, valuePoint(tree, "folded")))
    }
}
