# Toolchain update + full display of long values — design

Date: 2026-12-09
Target release: 0.2.0

## Why

1. Marketplace review (plugin 31130, ~1000 downloads, 4.3 rating): long values such as
   `description:` are cut after 60 characters, so the user has to go back to the source to read them.
   The reviewer asked for a configurable limit or a hover popup.
2. The build toolchain is from early 2024. Latest IntelliJ IDEA is 2026.3.1 (build 263.8311.190).
   Nothing has verified that the plugin works on 2025.x/2026.x.

## Goals

- Full text of any scalar value can be read inside the viewer, line breaks included.
- The plugin builds with a current toolchain and passes Plugin Verifier on every major
  release from 2024.1 to 2026.3.
- Users on 2024.1+ keep getting updates.

## Non-goals

- Settings page / configurable character limit (decided against: it only moves the cut).
- Copy-value context action, detail pane, keyboard access to the popup.
- New features beyond the two items above.

## Anti-goals

- Bundling the Kotlin stdlib or using Kotlin APIs newer than the stdlib in 2024.1. Breaks at runtime on old IDEs.
- Horizontal scrolling, or rows wider than the panel.
- Any regression in caret/tree sync (`EditorPreviewSync`) or filtering.

## Current state (verified)

- 60-char hard cut: `YamlTreeCellRenderer.kt:84` (leaf-group rows), `YamlTreeCellRenderer.kt:119` (scalar nodes).
- A LEAF_GROUP is rendered as one tree cell (a `JPanel` with one `FlowLayout` row per entry), so a
  standard tree tooltip can't tell entries apart.
- No tooltip is registered on the tree (`YamlPreviewPanel.kt:44-49`).
- Filtering already matches the full value (`YamlPreviewPanel.kt:216-225`). No change needed.
- Toolchain: Gradle 8.5, IntelliJ Platform Gradle Plugin 2.2.1, Kotlin 1.9.22, `intellijIdeaCommunity("2024.1")`,
  `sinceBuild = 241`, no `untilBuild`, JVM toolchain 17.
- `gradle.properties` hardcodes `org.gradle.java.home` to a path on the author's machine.

## Approaches considered

### Floor (oldest IDE supported)

| Option | Trade-off |
|---|---|
| **A. Keep 2024.1 (241). Chosen.** | Keeps all users. Pins Kotlin to 2.3.x (see constraints). |
| B. Raise to 2025.3 (253) | Cleaner build on the single IDEA distribution, latest Kotlin. Drops users on 2024.1–2025.2. |

### Long values

| Option | Trade-off |
|---|---|
| **A. Cut at visible width + per-entry hover popup. Chosen.** | Full text always reachable; no setting. Needs custom hit-testing in leaf groups. |
| B. Configurable character limit | Reviewer's first idea. Text is still cut. Adds a settings page. |
| C. A + B | More surface for little gain. |

## Constraints (verified)

- IDEA 2024.1 bundles Kotlin stdlib 1.9.22 (IntelliJ SDK docs, "Using Kotlin" → bundled stdlib table).
  Plugin must compile with `apiVersion = languageVersion = 1.9` and `kotlin.stdlib.default.dependency=false`.
- Kotlin 2.4 removed `-language-version=1.9` (KT-80590). Kotlin 2.5 supports versions back to 2.2 only.
  **The newest usable Kotlin is 2.3.21.**
- IntelliJ Platform Gradle Plugin 2.20.1 is latest. It requires Gradle ≥ 9.0.0 (`Constants.kt` `MINIMAL_GRADLE_VERSION`).
  Since 2.9.0 `intellijIdeaCommunity` is deprecated in favour of `intellijIdea(...)`.
- Gradle latest: 9.9.3.

## Design

### 1. Toolchain

- Gradle wrapper 8.5 → 9.9.3.
- IntelliJ Platform Gradle Plugin 2.2.1 → 2.20.1.
- Kotlin plugin 1.9.22 → 2.3.21 with `apiVersion`/`languageVersion` 1.9, JVM target 17.
- Platform dependency: `intellijIdea("2024.1")` if 2.20.1 resolves it to IC for pre-253 builds,
  otherwise keep the deprecated `intellijIdeaCommunity("2024.1")` and note why. (Builder verifies.)
- `sinceBuild = 241`, no `untilBuild` (unchanged).
- Add `pluginVerification { ides { ... } }` covering 2024.1, 2024.3, 2025.1, 2025.2, 2025.3, 2026.1, 2026.2, 2026.3.
  `verifyPlugin` must pass with zero compatibility problems.
- Remove the machine-specific `org.gradle.java.home` from `gradle.properties` (my call: it breaks the build on any other machine).
- `./gradlew test` and `./gradlew buildPlugin` stay green.

### 2. Long values in rows

- Drop the fixed 60-char cut. Each value shows on one line, cut to the space left in the visible
  tree width with a trailing `…`. Row never wider than the viewport.
- Multi-line values (block scalars): the row shows the text with line breaks replaced by `⏎`
  (my call: makes it clear there's more than one line), then cut to width as above.
- Same rule for leaf-group entries and scalar nodes.

### 3. Hover popup

- Hovering a value that was cut, or that has line breaks, shows a tooltip with the full value.
- Line breaks kept; long lines wrap at a fixed max width; text HTML-escaped.
- In a leaf group, the tooltip is for the entry under the mouse, not the whole group.
- No tooltip on values that show in full.

### 4. Release

- Version 0.1.2 → 0.2.0. Change notes in `plugin.xml`. README compatibility line checked.
- Commits on a feature branch, not `main`.

## Left to the builder

- How to work out the available width inside the renderer without recursing into `getPathBounds`.
- How to hit-test entries inside a leaf-group cell (e.g. lay out the renderer component at the row bounds
  and find the child under the point).
- Exact tooltip max width and whether the tooltip comes from `Tree.getToolTipText(MouseEvent)` or an IntelliJ tooltip API.
- Tests: unit tests for the cut/escape/line-break helpers. UI behaviour checked by hand in `runIde`.
