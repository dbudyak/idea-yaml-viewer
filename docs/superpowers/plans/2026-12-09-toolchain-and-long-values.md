# Toolchain Update + Long Values Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Ship YAML Viewer 0.2.0: current build toolchain, verified on IDEA 2024.1–2026.3, long values cut at the visible width with a hover tooltip showing the full text.

**Architecture:** Pure text helpers (`ValueText`) handle the cut, the line-break marker and the tooltip HTML, so they can be unit-tested. The renderer cuts values to the width left in the row and puts the full value in a client property on the value component. A `Tree` subclass (`YamlTree`) tracks the viewport width, re-measures rows when it is resized, and builds the tooltip for the component under the mouse.

**Tech Stack:** Kotlin 2.3.21 (api/language 1.9), IntelliJ Platform Gradle Plugin 2.20.1, Gradle 9.9.3, IntelliJ Platform 2024.1 (IC) as compile target, JUnit 4 + `BasePlatformTestCase`.

**Spec:** `docs/superpowers/specs/2026-12-09-toolchain-and-long-values-design.md`

## Global Constraints

- `sinceBuild = 241`, no `untilBuild`.
- Kotlin `apiVersion = languageVersion = 1.9`; `kotlin.stdlib.default.dependency=false`; JVM toolchain 17.
- Kotlin plugin `2.3.21` (newest that accepts language version 1.9, see KT-80590). Do not use 2.4+.
- IntelliJ Platform Gradle Plugin `2.20.1`; Gradle wrapper `9.9.3`.
- `verifyPlugin` covers IDEA 2024.1, 2024.3, 2025.1, 2025.2, 2025.3, 2026.1, 2026.2, 2026.3 with zero compatibility problems.
- No machine-specific paths in committed files.
- No fixed character cut in the row. Rows never wider than the viewport. No horizontal scrollbar.
- Line breaks in a row show as ` ⏎ `. Cut text ends with `…`.
- Tooltip only when the shown text differs from the value.
- Work on branch `feat/0.2.0`, never on `main`. Commits have no Co-Authored-By trailer (user's CLAUDE.md).
- Plugin version `0.2.0`.

## Review Focus

1. **Emoji / surrogate pairs at the cut point.** A cut must not split a pair (no `?` box before `…`). Test in Task 2.
2. **Panel narrower than key + badge.** Value shows as `…`, no exception, no negative widths. Test in Task 2 (`fitToWidth` with tiny width) and Task 3 (tree width 40).
3. **Huge single-line values** (base64 certs in K8s secrets, 50–100 KB). The tooltip must not fill the screen: capped at `MAX_TOOLTIP_CHARS = 5000` with a "N more characters" suffix. Test in Task 2.
4. **HTML in values** (`<b>`, `&amp;`, `<html>`). Shown as literal text in the row and the tooltip. Test in Task 2.
5. **Block scalars and CRLF.** The trailing newline of `|` is not shown as a trailing ` ⏎ `. `\r\n` gives one marker, not two. Tests in Task 2 (helpers) and Task 3 (real PSI value from `long-values.yaml`).

---

### Task 1: Toolchain update

**Files:**
- Modify: `gradle/wrapper/gradle-wrapper.properties`, `gradle/wrapper/gradle-wrapper.jar`, `gradlew`, `gradlew.bat` (via the wrapper task)
- Modify: `settings.gradle.kts`
- Modify: `build.gradle.kts`
- Modify: `gradle.properties`
- Add: `docs/superpowers/specs/2026-12-09-toolchain-and-long-values-design.md`, `docs/superpowers/plans/2026-12-09-toolchain-and-long-values.md` (already written, uncommitted)

**Interfaces:**
- Produces: a build where `./gradlew test`, `./gradlew buildPlugin` and `./gradlew verifyPlugin` pass. Later tasks rely on these commands.

- [ ] **Step 1: Create branch and commit spec + plan**

```bash
git checkout -b feat/0.2.0
git add docs/superpowers
git commit -m "docs: design and plan for 0.2.0 toolchain update and long values"
```

- [ ] **Step 2: Baseline. Run tests on the current toolchain**

Run: `./gradlew test`
Expected: BUILD SUCCESSFUL. Record the test count; later steps must keep it.

- [ ] **Step 3: Upgrade the wrapper while the old build still configures**

Run: `./gradlew wrapper --gradle-version 9.9.3 --distribution-type bin`, then `./gradlew --version`
Expected: `Gradle 9.9.3`. (It fails to configure the old IPGP 2.2.1 build under Gradle 9. That's expected. Go on to Step 4.)

- [ ] **Step 4: Update build files**

- `settings.gradle.kts`: add `plugins { id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0" }` so JDK 17 auto-provisions on any machine.
- `build.gradle.kts`:
  - `org.jetbrains.kotlin.jvm` → `2.3.21`; `org.jetbrains.intellij.platform` → `2.20.1`.
  - Platform dependency: `intellijIdea(providers.gradleProperty("platformVersion"))`. If 2.20.1 refuses to resolve `2024.1` that way, use `intellijIdeaCommunity(...)` and add a one-line comment saying why.
  - `kotlin { jvmToolchain(17); compilerOptions { apiVersion.set(KotlinVersion.KOTLIN_1_9); languageVersion.set(KotlinVersion.KOTLIN_1_9) } }`.
  - `intellijPlatform { pluginVerification { ides { ... } } }`: list the 8 IDEs from Global Constraints. 2024.1–2025.2 as `IntellijIdeaCommunity`, 2025.3+ as the unified `IntellijIdea`, using the exact `create(type, version)` / `select {}` form that 2.20.1 documents (look it up in context7 `/jetbrains/intellij-platform-gradle-plugin`).
- `gradle.properties`: delete `org.gradle.java.home=...`; add `kotlin.stdlib.default.dependency=false`. Leave `platformType`/`platformVersion` unless the build no longer reads them (then delete).

- [ ] **Step 5: Build and test**

Run: `./gradlew clean test buildPlugin`
Expected: BUILD SUCCESSFUL, same test count as Step 2, `build/distributions/idea-yamlviewer-0.1.2.zip` exists. No Kotlin warnings about language version 1.9 beyond the expected deprecation notice.

- [ ] **Step 6: Run the Plugin Verifier**

Run: `./gradlew verifyPlugin` (downloads ~8 IDEs; expect several GB in `~/.gradle`)
Expected: every IDE reports `Compatible`. Note any deprecated/experimental API usages in the commit message body. If any IDE reports compatibility problems, fix the code before committing.

- [ ] **Step 7: Commit**

```bash
git add -A gradle gradlew gradlew.bat settings.gradle.kts build.gradle.kts gradle.properties
git commit -m "build: update toolchain (Gradle 9.9.3, IPGP 2.20.1, Kotlin 2.3.21) and verify 2024.1-2026.3"
```

---

### Task 2: `ValueText` helpers

**Files:**
- Create: `src/main/kotlin/com/yamlviewer/ValueText.kt`
- Test: `src/test/kotlin/com/yamlviewer/ValueTextTest.kt` (plain JUnit 4, style of `YamlScalarTypeTest`)

**Interfaces:**
- Produces (`object ValueText`):
  - `const val ELLIPSIS = "…"`
  - `const val LINE_BREAK_MARK = " ⏎ "`
  - `const val MAX_TOOLTIP_CHARS = 5000`
  - `fun singleLine(value: String): String`: drops trailing line breaks (`\r\n`, `\r`, `\n`), then replaces each remaining line break with `LINE_BREAK_MARK`.
  - `fun fitToWidth(text: String, maxWidth: Int, measure: (String) -> Int): String`: returns `text` if `measure(text) <= maxWidth`. Otherwise the longest prefix `p` that doesn't end in a high surrogate and has `measure(p + ELLIPSIS) <= maxWidth`, plus `ELLIPSIS`. Returns `ELLIPSIS` when nothing fits. Binary search over prefix length (values can be 100 KB).
  - `fun tooltipHtml(value: String, wrapWidthPx: Int?): String`: `<html>` document. Value capped at `MAX_TOOLTIP_CHARS` with suffix `… (N more characters)`, HTML-escaped (`&`, `<`, `>`, `"`), trailing line breaks dropped, line breaks → `<br>`. When `wrapWidthPx != null` the body has `style="width: ${wrapWidthPx}px"`, otherwise no width style.

- [ ] **Step 1: Write the failing tests**

```kotlin
class ValueTextTest {
    private val tenPx: (String) -> Int = { it.length * 10 }

    @Test fun `singleLine leaves plain text alone`() = assertEquals("abc", ValueText.singleLine("abc"))
    @Test fun `singleLine marks inner line breaks`() = assertEquals("a ⏎ b ⏎ c", ValueText.singleLine("a\nb\nc"))
    @Test fun `singleLine drops trailing break from block scalar`() = assertEquals("a ⏎ b", ValueText.singleLine("a\nb\n"))
    @Test fun `singleLine treats CRLF and CR as one break`() = assertEquals("a ⏎ b ⏎ c", ValueText.singleLine("a\r\nb\rc"))
    @Test fun `singleLine of empty is empty`() = assertEquals("", ValueText.singleLine(""))

    @Test fun `fitToWidth keeps text that fits`() = assertEquals("abcdefghij", ValueText.fitToWidth("abcdefghij", 100, tenPx))
    @Test fun `fitToWidth cuts with ellipsis`() = assertEquals("abcd…", ValueText.fitToWidth("abcdefghij", 50, tenPx))
    @Test fun `fitToWidth returns ellipsis when nothing fits`() = assertEquals("…", ValueText.fitToWidth("abcdefghij", 5, tenPx))
    @Test fun `fitToWidth with zero or negative width returns ellipsis`() {
        assertEquals("…", ValueText.fitToWidth("abc", 0, tenPx))
        assertEquals("…", ValueText.fitToWidth("abc", -20, tenPx))
    }
    @Test fun `fitToWidth does not split surrogate pair`() =
        assertEquals("ab…", ValueText.fitToWidth("ab😀cd", 40, tenPx))
    @Test fun `fitToWidth handles 100k value`() {
        val big = "x".repeat(100_000)
        assertEquals("x".repeat(9) + "…", ValueText.fitToWidth(big, 100, tenPx))
    }

    @Test fun `tooltipHtml escapes html`() {
        val html = ValueText.tooltipHtml("<b>a & \"b\"</b>", null)
        assertTrue(html.contains("&lt;b&gt;a &amp; &quot;b&quot;&lt;/b&gt;"))
        assertFalse(html.contains("<b>"))
    }
    @Test fun `tooltipHtml keeps line breaks`() =
        assertTrue(ValueText.tooltipHtml("a\r\nb\n", null).contains("a<br>b</body>"))
    @Test fun `tooltipHtml width style only when wrapping`() {
        assertTrue(ValueText.tooltipHtml("a", 600).contains("width: 600px"))
        assertFalse(ValueText.tooltipHtml("a", null).contains("width"))
    }
    @Test fun `tooltipHtml caps huge values`() {
        val html = ValueText.tooltipHtml("x".repeat(5000 + 1234), null)
        assertTrue(html.contains("x".repeat(5000) + "… (1234 more characters)"))
        assertFalse(html.contains("x".repeat(5001)))
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew test --tests com.yamlviewer.ValueTextTest`
Expected: compilation failure, `Unresolved reference: ValueText`.

- [ ] **Step 3: Implement `ValueText` in `src/main/kotlin/com/yamlviewer/ValueText.kt`**

Follow the Interfaces block. Use only stdlib APIs available in Kotlin 1.9 (the compiler enforces this through `apiVersion`).

- [ ] **Step 4: Run tests to verify they pass**

Run: `./gradlew test --tests com.yamlviewer.ValueTextTest`
Expected: PASS, 15 tests.

- [ ] **Step 5: Commit**

```bash
git add src/main/kotlin/com/yamlviewer/ValueText.kt src/test/kotlin/com/yamlviewer/ValueTextTest.kt
git commit -m "feat: add text helpers for width-based cut, line-break marker and tooltip html"
```

---

### Task 3: Width-aware rows + hover tooltip

**Files:**
- Create: `src/main/kotlin/com/yamlviewer/YamlTree.kt`
- Modify: `src/main/kotlin/com/yamlviewer/YamlTreeCellRenderer.kt:84` (leaf-group value), `:117-120` (scalar value), companion object
- Modify: `src/main/kotlin/com/yamlviewer/YamlPreviewPanel.kt:44-49` (use `YamlTree`)
- Create: `src/test/resources/testdata/long-values.yaml`
- Test: `src/test/kotlin/com/yamlviewer/YamlTreeTooltipTest.kt` (`BasePlatformTestCase`), `src/test/kotlin/com/yamlviewer/YamlTreeModelBuilderTest.kt` (one new test)

**Interfaces:**
- Consumes: `ValueText.singleLine`, `ValueText.fitToWidth`, `ValueText.tooltipHtml`, `ValueText.MAX_TOOLTIP_CHARS` (Task 2).
- Produces:
  - `YamlTreeCellRenderer.FULL_VALUE_KEY: String = "yamlviewer.fullValue"`: client property set on a value `SimpleColoredComponent` **only** when its shown text differs from the full value. Property value is the full value `String`.
  - `class YamlTree(model: TreeModel) : com.intellij.ui.treeStructure.Tree(model)`:
    - `override fun getScrollableTracksViewportWidth(): Boolean = true`
    - `override fun getToolTipText(event: MouseEvent): String?`
    - Registers itself with `ToolTipManager.sharedInstance()` in `init`.
    - On a resize that changes `width`, calls `TreeUtil.invalidateCacheAndRepaint(ui)` so rows are re-measured.
  - `const val TOOLTIP_WRAP_WIDTH = 600` (unscaled px, apply `JBUI.scale`) in `YamlTree`'s companion.

**Fixture** `long-values.yaml`:

```yaml
info:
  title: Short
  description: This description is deliberately long so that it cannot fit in a narrow tree and must be cut with an ellipsis.
  summary: "<b>bold & co</b>"
notes: |
  first line
  second line
```

- [ ] **Step 1: Write the failing tests**

`YamlTreeModelBuilderTest`: add `test block scalar keeps line breaks`. Load `long-values.yaml`, find the `notes` SCALAR node, assert `value == "first line\nsecond line\n"`. Run it first. If the PSI value differs (e.g. no trailing `\n`), set the assertion to the actual value and note it. The point is to pin what `singleLine` receives.

`YamlTreeTooltipTest` (`BasePlatformTestCase`, `getTestDataPath() = "src/test/resources/testdata"`). Helper: build `YamlTree(YamlTreeModel(psi))` with `cellRenderer = YamlTreeCellRenderer()`, `isRootVisible = false`, `showsRootHandles = true`, `rowHeight = -1`, `setSize(width, 2000)`, expand all rows. Helper `tooltipAt(tree, row, entryIndex)`: mouse point at the vertical middle of entry `entryIndex` inside the row's bounds (row bounds `y` + header height + entry heights, taken from laying out the renderer component the same way `YamlTree` does) and at x = right edge − 20 px, inside the value text. Tests:

- `test cut value has tooltip with full text`: width 300. Tooltip on the `description` entry contains the full description sentence.
- `test short value has no tooltip`: width 300. Tooltip on the `title` entry is `null`.
- `test tooltip targets entry under mouse`: width 300. Tooltip on `description` does not contain `Short`.
- `test html value is escaped in tooltip`: width 120 (forces cut of `summary`). Tooltip contains `&lt;b&gt;`.
- `test multi-line scalar has tooltip even when it fits`: width 2000. Tooltip on `notes` contains `first line<br>second line`.
- `test very narrow tree does not throw`: width 40, `getToolTipText` for every row returns without exception, and rendering every row via `cellRenderer.getTreeCellRendererComponent(...)` doesn't throw.
- `test row never wider than tree`: width 300. For every row, `getRowBounds(row).maxX <= tree.width`.

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew test --tests com.yamlviewer.YamlTreeTooltipTest --tests com.yamlviewer.YamlTreeModelBuilderTest`
Expected: compilation failure, `Unresolved reference: YamlTree`.

- [ ] **Step 3: Renderer: cut to available width**

In `YamlTreeCellRenderer`:
- Available width for the cell: `tree.width - TreeUtil.getNodeRowX(tree, row) - tree.insets.right`. When `getNodeRowX` returns `< 0` or `tree.width <= 0` (layout not ready), use `Int.MAX_VALUE` (no cut). The resize invalidation in `YamlTree` re-measures once the width is known.
- Value budget = available width − (preferred widths of key label, badge, and the same component with empty text) − the `FlowLayout` gaps of its row panel − the panel border insets. Compute it from the actual components the renderer builds, not hardcoded numbers.
- Shown text = `ValueText.fitToWidth(ValueText.singleLine(value), budget) { valueLabel.getFontMetrics(valueLabel.font).stringWidth(it) }`.
- If shown text != value, `valueLabel.putClientProperty(FULL_VALUE_KEY, value)`.
- Remove both `take(60)` cuts.

- [ ] **Step 4: `YamlTree`: tooltip lookup**

`getToolTipText(event)`:
1. `row = getRowForLocation(x, y)`; `null` if `-1`.
2. Get renderer component for that row (same args as painting), `setBounds(0, 0, rowBounds.width, rowBounds.height)`, lay out recursively (`doLayout()` on each container in the hierarchy).
3. `SwingUtilities.getDeepestComponentAt(component, x - rowBounds.x, y - rowBounds.y)`, walk up to `component` looking for `FULL_VALUE_KEY`.
4. If found: `ValueText.tooltipHtml(full, wrap)`, where `wrap = JBUI.scale(TOOLTIP_WRAP_WIDTH)` if the widest line of `full` (first `MAX_TOOLTIP_CHARS` chars, measured with the tree font) is wider than that, else `null`.

Swap `Tree(treeModel)` for `YamlTree(treeModel)` in `YamlPreviewPanel`. Type of the `tree` property becomes `YamlTree`. `EditorPreviewSync` only uses `Tree` API, so check that it still compiles.

- [ ] **Step 5: Run tests to verify they pass**

Run: `./gradlew test`
Expected: PASS, all tests including the 7 new tooltip tests and the new builder test.

- [ ] **Step 6: Manual check in sandbox IDE**

Run: `./gradlew runIde`, open `src/test/resources/testdata/long-values.yaml` and a large real-world OpenAPI file in Split mode. Check:
- `description` ends with `…` at the panel's right edge (not cut short, not clipped mid-glyph), in both a leaf group and a standalone scalar.
- Dragging the split divider narrower/wider re-cuts on release. No horizontal scrollbar at any width.
- Hover shows the full text. Multi-line `notes` shows line breaks. Long text wraps at ~600 px.
- Click/caret sync and Cmd+F filter still work. Filtering for a word only in the cut part of `description` still finds it.
- Light and dark themes.

If the ellipsis lands off the edge by a constant amount, fix the width calculation. Don't add a safety margin.

- [ ] **Step 7: Commit**

```bash
git add src/main/kotlin/com/yamlviewer src/test/kotlin/com/yamlviewer src/test/resources/testdata/long-values.yaml
git commit -m "feat: cut long values at visible width and show full value on hover"
```

---

### Task 4: Release 0.2.0

**Files:**
- Modify: `gradle.properties` (`pluginVersion=0.2.0`)
- Modify: `src/main/resources/META-INF/plugin.xml` (`<version>`, `<change-notes>`)
- Modify: `README.md` (Features list, Compatibility section)

**Interfaces:**
- Consumes: everything above.

- [ ] **Step 1: Version + notes**

- `pluginVersion=0.2.0`, `<version>0.2.0</version>`.
- `<change-notes>` new `<h3>0.2.0</h3>` on top with three items: long values cut at the panel width instead of 60 characters; hover a cut or multi-line value to see the full text; verified on IntelliJ IDEA 2024.1 through 2026.3, build toolchain updated.
- README Features: add a "Full values on hover" bullet. Compatibility: "IntelliJ IDEA 2024.1 (build 241) and newer, verified up to 2026.3".

- [ ] **Step 2: Full verification**

Run: `./gradlew clean test buildPlugin verifyPlugin`
Expected: BUILD SUCCESSFUL. `build/distributions/idea-yamlviewer-0.2.0.zip` exists. Every IDE `Compatible`.

- [ ] **Step 3: Commit**

```bash
git add gradle.properties src/main/resources/META-INF/plugin.xml README.md
git commit -m "chore: release 0.2.0"
```

Publishing to the Marketplace and merging to `main` are left to the user.
