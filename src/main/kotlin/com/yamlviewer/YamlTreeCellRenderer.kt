package com.yamlviewer

import com.intellij.ui.JBColor
import com.intellij.ui.SimpleColoredComponent
import com.intellij.ui.SimpleTextAttributes
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.StartupUiUtil
import com.intellij.util.ui.tree.TreeUtil
import java.awt.*
import javax.swing.*
import javax.swing.tree.TreeCellRenderer

class YamlTreeCellRenderer : TreeCellRenderer {

    companion object {
        /** Client property on a value component whose shown text differs from the full value (a String). */
        const val FULL_VALUE_KEY = "yamlviewer.fullValue"

        private val KEY_ATTRIBUTES = SimpleTextAttributes(SimpleTextAttributes.STYLE_PLAIN, JBColor.namedColor("YAML.key", JBColor(0x0033B3, 0x6897BB)))
        private val VALUE_ATTRIBUTES = SimpleTextAttributes(SimpleTextAttributes.STYLE_PLAIN, JBColor.namedColor("YAML.value", JBColor(0x067D17, 0x6A8759)))
        private val BOLD_ATTRIBUTES = SimpleTextAttributes(SimpleTextAttributes.STYLE_BOLD, null)
        private val GRAY_ATTRIBUTES = SimpleTextAttributes(SimpleTextAttributes.STYLE_PLAIN, JBColor.GRAY)

        private val BADGE_COLORS = mapOf(
            YamlScalarType.STRING to JBColor(0x0033B3, 0x6897BB),
            YamlScalarType.INT to JBColor(0x7B1FA2, 0xB39DDB),
            YamlScalarType.FLOAT to JBColor(0x7B1FA2, 0xB39DDB),
            YamlScalarType.BOOL to JBColor(0x067D17, 0x6A8759),
            YamlScalarType.NULL to JBColor(0x808080, 0x808080),
        )
    }

    override fun getTreeCellRendererComponent(
        tree: JTree,
        value: Any?,
        selected: Boolean,
        expanded: Boolean,
        leaf: Boolean,
        row: Int,
        hasFocus: Boolean,
    ): Component {
        val node = value as? YamlViewerTreeNode
            ?: return defaultLabel(value.toString())

        return when (node.nodeType) {
            YamlNodeType.SECTION -> renderSection(node, expanded)
            YamlNodeType.LEAF_GROUP -> renderLeafGroup(node, availableWidth(tree, row))
            YamlNodeType.SEQUENCE -> renderSequence(node, expanded)
            YamlNodeType.SCALAR -> renderScalar(node, availableWidth(tree, row))
        }
    }

    /** Empty value component: its preferred width is the padding and border every value component adds. */
    private val emptyValue = SimpleColoredComponent()

    /** Width the cell may take without going past the tree's right edge; unbounded while the tree has no size yet. */
    private fun availableWidth(tree: JTree, row: Int): Int {
        if (tree.width <= 0 || row < 0) return Int.MAX_VALUE
        val x = TreeUtil.getNodeRowX(tree, row)
        if (x < 0) {
            (tree as? YamlTree)?.requestRemeasure()
            return Int.MAX_VALUE
        }
        return tree.width - x - tree.insets.right
    }

    /** Space left for the value in a FlowLayout [row] once its gaps, insets and [others] are placed. */
    private fun valueBudget(available: Int, row: JPanel, others: List<Component>): Int {
        if (available == Int.MAX_VALUE) return Int.MAX_VALUE
        val layout = row.layout as FlowLayout
        val insets = row.insets
        val componentCount = others.size + 1
        val fixed = insets.left + insets.right + layout.hgap * (componentCount + 1) + others.sumOf { it.preferredSize.width }
        return available - fixed
    }

    private fun valueComponent(value: String, budget: Int): SimpleColoredComponent {
        val component = SimpleColoredComponent()
        // Plain FontMetrics rather than the component's own measuring, which goes through an IDE-wide
        // width cache keyed by text that every candidate cut would fill and evict.
        // Same font SimpleColoredComponent paints with (getBaseFont): its own, else the label font.
        val metrics = component.getFontMetrics(component.font ?: StartupUiUtil.labelFont)
        val padding = emptyValue.preferredSize.width
        val shown = ValueText.rowText(value, budget) { padding + metrics.stringWidth(it) }
        component.append(shown, VALUE_ATTRIBUTES)
        if (!ValueText.showsInFull(shown, value)) component.putClientProperty(FULL_VALUE_KEY, value)
        return component
    }

    private fun renderSection(node: YamlViewerTreeNode, expanded: Boolean): Component {
        val component = SimpleColoredComponent()
        component.append(node.key ?: "document", BOLD_ATTRIBUTES)
        if (!expanded) {
            component.append("  \u00B7 ${node.nodeChildCount} keys", GRAY_ATTRIBUTES)
        }
        component.ipad = JBUI.insetsLeft(2)
        return component
    }

    private fun renderLeafGroup(node: YamlViewerTreeNode, available: Int): Component {
        val panel = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            isOpaque = false
            border = JBUI.Borders.empty(2, 0)
        }

        if (node.key != null) {
            val header = SimpleColoredComponent()
            header.append(node.key, BOLD_ATTRIBUTES)
            header.ipad = JBUI.insetsLeft(2)
            header.alignmentX = Component.LEFT_ALIGNMENT
            panel.add(header)
        }

        for (entry in node.leafEntries) {
            val row = JPanel(FlowLayout(FlowLayout.LEFT, 4, 1)).apply {
                isOpaque = false
                alignmentX = Component.LEFT_ALIGNMENT
            }

            val keyLabel = SimpleColoredComponent()
            keyLabel.append(entry.key, KEY_ATTRIBUTES)
            val badge = createBadge(entry.scalarType)

            row.add(keyLabel)
            row.add(valueComponent(entry.value, valueBudget(available, row, listOf(keyLabel, badge))))
            row.add(badge)

            panel.add(row)
        }

        return panel
    }

    private fun renderSequence(node: YamlViewerTreeNode, expanded: Boolean): Component {
        val component = SimpleColoredComponent()
        component.append(node.key ?: "list", BOLD_ATTRIBUTES)
        if (!expanded) {
            component.append("  \u00B7 ${node.nodeChildCount} items", GRAY_ATTRIBUTES)
        }
        component.ipad = JBUI.insetsLeft(2)
        return component
    }

    private fun renderScalar(node: YamlViewerTreeNode, available: Int): Component {
        val panel = JPanel(FlowLayout(FlowLayout.LEFT, 4, 0)).apply {
            isOpaque = false
        }

        val keyLabel = node.key?.let { key -> SimpleColoredComponent().apply { append(key, KEY_ATTRIBUTES) } }
        val badge = node.scalarType?.let { createBadge(it) }

        keyLabel?.let { panel.add(it) }
        panel.add(valueComponent(node.value ?: "", valueBudget(available, panel, listOfNotNull(keyLabel, badge))))
        badge?.let { panel.add(it) }

        return panel
    }

    private fun createBadge(type: YamlScalarType): JLabel {
        val color = BADGE_COLORS[type] ?: JBColor.GRAY
        return object : JLabel(type.label) {
            init {
                font = font.deriveFont(font.size2D - 2f)
                foreground = JBColor.WHITE
                border = JBUI.Borders.empty(1, 4)
                isOpaque = false
            }

            override fun paintComponent(g: Graphics) {
                val g2 = g.create() as Graphics2D
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                g2.color = color
                g2.fillRoundRect(0, 0, width, height, 8, 8)
                g2.dispose()
                super.paintComponent(g)
            }
        }
    }

    private fun defaultLabel(text: String): JLabel = JLabel(text)
}
