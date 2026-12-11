---
name: aibd
description: >-
  Designs, validates, encodes, deploys, and visually iterates on custom Jetpack
  Ink BrushFamily (.brushfamily) brushes in the android/cahier repository using
  its AI Brush Designer (AIBD) prompt, Gradle tools, and ADB. Use when creating
  a new procedural Ink brush from a text description or reference image,
  refining an existing BrushFamily textproto from device or emulator
  screenshots, or compiling and deploying a .brushfamily file to Cahier without
  setting up a Gemini API key. Don't use for editing Cahier app UI code, running
  the standalone interactive aibd CLI with a separate API key, or generating
  brushes that require custom TextureLayer bitmaps.
---

# AI Brush Designer (AIBD)

Design, natively validate, deploy, and visually refine custom Jetpack Ink
`BrushFamily` brushes inside a local checkout of
`https://github.com/android/cahier`. The active coding agent acts as the brush
designer directly, reusing Cahier's generated AIBD system prompt and JVM
validation/deployment tools—no `GOOGLE_API_KEY` or `GEMINI_API_KEY` is required.

## Why Bypass `aibd/cli`

Do not drive the interactive CLI
(`aibd/cli/src/main/java/com/example/cahier/aibd/cli/Cli.kt`) from an agent
session:

-   It is a raw-mode JLine REPL with no non-interactive or one-shot mode.
-   Its harness requires `GOOGLE_API_KEY` or `GEMINI_API_KEY` to call the Gemini
    Developer API separately instead of using the active agent model.
-   Its deployer requires an attached ADB device before writing a `.brushfamily`
    file.

## Prerequisites

Run commands from the root of a cloned `android/cahier` repository (the AIBD
tooling is untested on Windows, per `README.md`):

-   **JDK 17** (matching `app/build.gradle.kts` and CI; `settings.gradle.kts`
    also configures `org.gradle.toolchains.foojay-resolver-convention` for the
    Gradle wrapper pinned in `gradle/wrapper/gradle-wrapper.properties`).
-   **Android SDK** matching `compileSdk` in `app/build.gradle.kts` when
    building or installing the app.
-   **For deployment and visual iteration (recommended):** `adb` on `PATH`, a
    connected Android device or running emulator (`adb devices` showing
    `device`), and Cahier (`com.example.cahier`) installed via
    `./gradlew :app:installDebug`. Prefer **Android 14 (API 34) or higher** with
    hardware acceleration: `CanvasStrokeRenderer` uses full mesh rendering
    (required for per-vertex color and opacity shifts from `BrushBehavior`
    targets) only on API 34+ when `Canvas.drawMesh` is supported, and falls back
    to path rendering on API 26–33. See `README.md` (*Connectivity* and
    *Installation*) for USB and wireless ADB setup.

If no Android device or emulator is attached, you can still run Steps 1–3 and
deliver a validated `.brushfamily` file for the user to open inside Cahier via
Brush Designer's menu → **Import**.

## Workflow

### 1. Generate the System Prompt and Build the Tools

Build the generated AIBD prompt and install the `:tools` distribution once, and
create a temporary directory outside the repository so intermediate
`.textproto`, `.brushfamily`, and `.png` files do not dirty the working tree:

```sh
chmod +x ./gradlew
./gradlew :aibd:prompt:generatePrompt :tools:installDist
WORK_DIR="$(mktemp -d)"
```

Why `:tools:installDist` instead of piping `./gradlew :tools:runValidateBrush`
and `./gradlew :tools:run`:

-   It avoids Gradle startup latency on repeated design iterations.
-   It prevents Gradle wrapper or status text from leaking onto stdout and
    corrupting the binary gzip `.brushfamily` stream written by
    `ValidateBrushKt`.
-   It executes `DeployBrushKt` from your current working directory rather than
    defaulting the working directory to `tools/`.

`:aibd:prompt:generatePrompt` writes
`aibd/prompt/build/generated/resources/prompt.md` (roughly 5,400 lines / 190
KB), combining
`aibd/prompt/src/main/java/com/example/cahier/aibd/prompt/prelude.md`, stripped
`ink-proto/src/main/proto/brush_family.proto` and
`ink-proto/src/main/proto/color.proto`, and the 13 annotated `.brushfamily`
examples decoded to textproto with PNG texture bytes omitted.

### 2. Draft the `BrushFamily` Textproto

If your agent environment supports stateful subagents, delegate reading
`aibd/prompt/build/generated/resources/prompt.md` and writing
`"$WORK_DIR/<BrushName>.textproto"` to a dedicated subagent. Keeping the prompt
isolated avoids filling the main context window, and sending follow-up messages
to the same subagent preserves multi-turn state across validation fixes and
visual refinement rounds without re-reading the prompt. Otherwise, read the
generated `prompt.md` directly.

Before writing the brush:

1.  Read the `# Overview` section, the full `# Proto Schemas`, and relevant
    entries from `# Annotated Examples` (`Calligraphy`, `Flag Banner`,
    `Graffiti`, `Groovy`, `Holiday Lights`, `Jelly Wobble`, `Lace`, `Music`,
    `Pressure Wave`, `Shading Pencil`, `Shadow`, `Twisted Yarn`, `Wet Paint`).
2.  Save a single raw `BrushFamily` textproto (no Markdown code fences) to
    `"$WORK_DIR/<BrushName>.textproto"`, using a PascalCase filename without
    spaces (for example, `MyBrush.textproto`).

Follow every rule in `prelude.md` along with these practical constraints:

-   Set `client_brush_family_id` to a concise 3–5 word title, updating it as the
    design evolves.
-   Set the top-level `developer_comment` on `BrushFamily` to a 3–5 sentence
    summary of what was created or changed and why, and populate
    `developer_comment` on each `BrushBehavior`.
-   Use at most 10 `coats`, never use `TextureLayer`, and never use deprecated
    fields.
-   Keep every start/end range pair finite and distinct (use a `ConstantNode`
    instead of a zero-width range; if `0` yields awkward geometry, try a small
    offset such as `0.01` or smooth with a `DampingNode`).
-   When a behavior fades opacity to `0`, also reduce size to `0` where opacity
    reaches `0` to prune invisible mesh geometry.
-   Never combine `SELF_OVERLAP_DISCARD` with a `BrushBehavior` targeting color
    (hue, chroma, lightness) or opacity on the same `BrushCoat`.
-   Verify postfix (RPN) stack balance in every `BrushBehavior.nodes` list.
-   Unless the user requests a stylus-only brush, make the core visual work with
    touch or mouse input (where pressure, tilt, and orientation are unset) by
    driving primary geometry from inputs such as distance traveled or speed.
-   When synchronizing discrete stamped coats (`particle_gap_distance_scale`)
    with periodic waves or pruning cycles, prefer exact binary fractions (such
    as multiples of `1/16`) so float32 rounding does not cause spacing drift
    along long strokes.
-   `ink-proto/src/main/proto/` can occasionally contain newly added fields
    ahead of the `androidx.ink` release pinned in `gradle/libs.versions.toml`.
    If decoding rejects a brand-new field, replace it with fields supported by
    the pinned release.

### 3. Validate and Encode to `.brushfamily`

Parse the textproto with Protobuf `TextFormat`, gzip it, and run native JVM
`BrushFamily.decode` validation using the classpath installed in Step 1:

```sh
java -cp "tools/build/install/tools/lib/*" \
  com.example.cahier.tools.ValidateBrushKt \
  < "$WORK_DIR/<BrushName>.textproto" \
  > "$WORK_DIR/<BrushName>.brushfamily" \
  && test -s "$WORK_DIR/<BrushName>.brushfamily" \
  && gzip -t "$WORK_DIR/<BrushName>.brushfamily"
```

`ValidateBrushKt` writes status messages to stderr and the gzipped binary
`BrushFamily` proto to stdout.

**Diagnostic note:** `ValidateBrushKt.main`
(`tools/src/main/java/com/example/cahier/tools/ValidateBrush.kt`) currently
prints only the top-level wrapper message (`Failed to read or parse textproto`
or `Validation failed during decoding`) to stderr without its underlying
`cause`. If the failing line or invariant is not clear from inspecting the
textproto, run a temporary single-file Java helper inside `$WORK_DIR` with the
same `-cp "tools/build/install/tools/lib/*"` that reads the file, calls
`com.example.cahier.tools.ValidateBrushKt.validateAndCompressBrushFamily(text)`,
and prints the full stack trace with cause chain.

Fix any parse or decode errors before deploying.

### 4. Deploy to Cahier and Capture a Screenshot

Verify that an Android device or emulator is connected and has Cahier installed:

```sh
adb devices
adb shell pm path com.example.cahier
```

If `com.example.cahier` is missing, install it with
`./gradlew :app:installDebug`. Secondary Android user profiles (user ID other
than `0`) require a debuggable build because `DesktopDeployer` copies the staged
brush through `run-as`.

If no device or emulator is available, skip to Step 6: `android/cahier` does not
currently ship a standalone headless brush renderer or a Roborazzi test for
rendering arbitrary `.brushfamily` files
(`app/src/test/java/com/example/cahier/ScreenshotTest.kt` only snapshots
`HomePane`).

Deploy the validated brush (add `-d <serial>` when multiple devices are
connected):

```sh
./tools/build/install/tools/bin/tools \
  --input="$WORK_DIR/<BrushName>.brushfamily" \
  --input_format=brushfamily \
  --app=cahier
```

This pushes the file into Cahier's app storage, launches
`com.example.cahier.MainActivity` with
`com.example.cahier.intent.action.IMPORT_BRUSH` straight into Brush Designer,
waits one second, and fails if `logcat` logs any `*:E` entry matching
`BrushGraph` or `MainActivity`.

Brush Designer opens with the **Test Canvas** expanded at the bottom,
**Auto-update** enabled, and an initial brush size of `10`. Capture an initial
screenshot to confirm the import succeeded without an error banner and to locate
the test canvas bounds:

```sh
adb exec-out screencap -p > "$WORK_DIR/<BrushName>_screen.png"
```

Render sample strokes using one of these approaches:

-   **Ask the user to draw (recommended for curves, pressure, tilt, and feel):**
    Ask the user to bump up the test canvas brush size if the brush has fine
    multi-coat detail and draw a few test strokes (for example, a long wave, a
    tight loop, and a short dash, optionally switching colors or toggling
    **Invert** to inspect contrast). With **Auto-update** checked, later deploys
    automatically re-render those strokes in place.
-   **Send synthetic touch input over ADB:** Pick coordinates clearly inside the
    test canvas from `"$WORK_DIR/<BrushName>_screen.png"` (below the canvas drag
    handle and outside the node graph above it). Use
    `adb shell input touchscreen swipe <x1> <y1> <x2> <y2> <duration_ms>` for a
    quick straight stroke, or a sequence of `adb shell input motionevent`
    `DOWN`, `MOVE`, and `UP` calls for a curved path. Synthetic `swipe` events
    are constant-velocity straight touch lines with no stylus pressure or tilt.
    For animated wet-stroke behaviors driven by `TIME_SINCE_INPUT_IN_SECONDS`,
    draw a fresh stroke rather than relying on **Auto-update**, which reuses the
    original stroke input timeline.

Capture the rendered result:

```sh
adb exec-out screencap -p > "$WORK_DIR/<BrushName>_v1.png"
```

### 5. Visually Inspect and Iterate

Open `"$WORK_DIR/<BrushName>_v<n>.png"` with your image-reading tool; a zero
exit code does not catch blank output, clipped tips, unwanted connector streaks,
spacing drift, weak contrast, or muddy color shifts. Also check the top bar of
the test canvas for warning or error badges (tap the top-right notification icon
to inspect details from Brush Designer's validator).

Remember that Android 13 (API 33) and earlier use the path-rendering fallback,
so verify color- or opacity-shifting behaviors on an API 34+ device or emulator.

Feed concrete adjustments (spacing ratios, tip aspect/rotation, opacity/size
ranges, hue/chroma/lightness offsets) into the next revision of
`"$WORK_DIR/<BrushName>.textproto"` (reusing the same designer subagent when
applicable) and repeat Steps 3–5 until the strokes match the brief (typically
1–3 rounds).

### 6. Deliver Artifacts and Clean Up

-   Copy `"$WORK_DIR/<BrushName>.brushfamily"` (and
    `"$WORK_DIR/<BrushName>.textproto"` if requested) to the user's preferred
    destination outside the repository, keeping the `android/cahier` checkout
    clean.
-   Summarize the brush from its `client_brush_family_id` and top-level
    `developer_comment`, and state whether it was visually verified on an API
    34+ device/emulator, on an older API level, or validated offline only.
-   Mention that once deployed into Cahier's Brush Designer, the user can keep
    editing the graph directly, store it via **Save**, or export a copy from the
    menu → **Export**.
-   Remove `"$WORK_DIR"` when no further refinement rounds are needed.

## References

-   `README.md` — ADB connectivity, installation, Brush Designer UI guide, and
    the standalone interactive AIBD CLI.
-   `aibd/prompt/src/main/java/com/example/cahier/aibd/prompt/prelude.md` — Core
    brush design prompt rules and tips.
-   `aibd/prompt/src/main/java/com/example/cahier/aibd/prompt/Prompt.kt` —
    System prompt generator invoked by `:aibd:prompt:generatePrompt`.
-   `aibd/prompt/src/main/java/com/example/cahier/aibd/prompt/examples/` —
    Annotated `.brushfamily` examples compiled into `prompt.md`.
-   `ink-proto/src/main/proto/brush_family.proto` and
    `ink-proto/src/main/proto/color.proto` — Protobuf schemas embedded in
    `prompt.md`.
-   `tools/src/main/java/com/example/cahier/tools/ValidateBrush.kt` — Textproto
    parser, gzip encoder, and JVM `BrushFamily.decode` validator.
-   `tools/src/main/java/com/example/cahier/tools/DeployBrush.kt` — ADB deployer
    and `IMPORT_BRUSH` intent launcher packaged by `:tools:installDist`.
