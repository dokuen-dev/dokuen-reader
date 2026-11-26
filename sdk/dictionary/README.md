# Dokuen Dictionary Plugin SDK

[![Maven Central](https://img.shields.io/maven-central/v/io.github.dokuendev.dokuenreader/dictionary)](https://central.sonatype.com/artifact/io.github.dokuendev.dokuenreader/dictionary)

Build dictionary lookup plugins for Dokuen Reader. This SDK provides a Kotlin-first
development experience with native coroutine support, structured definition data, and
automatic lifecycle management.

## Quick Start Checklist

1. [ ] Create a new Android project in Android Studio ("No Activity" template).
2. [ ] Set `minSdk` >= 29 in your `build.gradle.kts`.
3. [ ] Make sure `mavenCentral()` is in your `settings.gradle.kts` repositories (see
   [Installation](#installation)).
4. [ ] Add the SDK dependency:
   `implementation("io.github.dokuendev.dokuenreader:dictionary:VERSION")`
5. [ ] Create your service class extending `DictionaryPluginService`.
6. [ ] Add all required metadata to your `AndroidManifest.xml`
   (see [AndroidManifest.xml](#androidmanifestxml)).
7. [ ] If your plugin is a **translator**, declare the
   `io.github.dokuendev.dokuenreader.category.TRANSLATOR` category in its intent-filter.
8. [ ] Implement `onLookup()` with your dictionary logic.
9. [ ] Declare `capabilities` with at minimum `SUPPORTED_SOURCE_LANGUAGES` and
   `SUPPORTED_TARGET_LANGUAGES`.

## Installation

The SDK is published to Maven Central. New Android Studio projects already include it, but if
yours does not, add `mavenCentral()` to your project's `settings.gradle.kts`:

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}
```

Then add the SDK dependency:

```kotlin
dependencies {
    // Replace VERSION with the latest release version (e.g. 0.8.1) shown in the badge above
    implementation("io.github.dokuendev.dokuenreader:dictionary:VERSION")
}
```

Earlier versions of the SDK were published through JitPack as
`com.github.dokuen-dev.dokuen-reader:dictionary`. To upgrade from one of those, switch to the
coordinates above and remove the JitPack repository if nothing else in your project uses it.

The SDK follows [semantic versioning](https://semver.org/):

- **Major version** (1.x.x): Breaking changes that require code updates
- **Minor version** (x.1.x): New features, backwards compatible
- **Patch version** (x.x.1): Bug fixes, backwards compatible

Your plugin's compatibility is determined by which SDK version you compile against.
The host app maintains backwards compatibility with older major versions, so plugins
built with SDK 1.x will continue to work when the host app updates to SDK 2.x.

**System Requirements:**

- `minSdk` >= 29 (Android 10)
- Kotlin 1.8+ recommended for coroutine support

## Implementation Guide

### 1. Create the Service

Extend `DictionaryPluginService` and implement `onLookup`:

```kotlin
import io.github.dokuendev.dokuenreader.dictionary.DictionaryPluginService
import io.github.dokuendev.dokuenreader.plugin.core.PluginCapabilityKeys
import io.github.dokuendev.dokuenreader.plugin.core.PluginHostConfigKeys
import android.os.Bundle

class MyDictionaryPlugin : DictionaryPluginService() {

    private lateinit var db: DictionaryDatabase
    private var targetLanguage: String = "en"
    private var isDarkMode: Boolean = false

    override val capabilities = Bundle().apply {
        putStringArray(PluginCapabilityKeys.SUPPORTED_SOURCE_LANGUAGES, arrayOf("ja"))
        putStringArray(PluginCapabilityKeys.SUPPORTED_TARGET_LANGUAGES, arrayOf("en", "es"))
        putBoolean(PluginCapabilityKeys.HANDLES_SEGMENTATION, false)
        putBoolean(PluginCapabilityKeys.REQUIRES_DICTIONARY_FORM, true)
        putBoolean(PluginCapabilityKeys.REQUIRES_INTERNET, false)
    }

    override suspend fun onInitialize(config: Bundle?): InitResult {
        if (config == null) {
            return InitResultFactory.failure("Configuration is required")
        }

        // Read host-provided configuration
        val language = config.getString(PluginHostConfigKeys.LANGUAGE, "ja")
        targetLanguage = config.getString(PluginHostConfigKeys.TARGET_LANGUAGE, "en")
        isDarkMode = config.getString(PluginHostConfigKeys.UI_THEME) == "dark"

        // Load dictionary resources
        try {
            db = DictionaryDatabase.open(applicationContext, targetLanguage)
            return InitResultFactory.success()
        } catch (e: Exception) {
            return InitResultFactory.failure("Failed to load dictionary: ${e.message}")
        }
    }

    override suspend fun onLookup(
        contextText: String,
        cursorStartIndex: Int,
        cursorEndIndex: Int
    ): DictionaryResult {
        // Extract the word of interest
        val word = contextText.substring(cursorStartIndex, cursorEndIndex)

        // Query the dictionary
        val matches = db.findDefinitions(word)

        if (matches.isEmpty()) {
            // For "not found" throw WORD_NOT_FOUND exception or return empty definitions list.
            throw DictionaryException(
                DictionaryErrorCode.WORD_NOT_FOUND,
                "No definition found for \"$word\""
            )
        }

        // Build structured entries with rich formatting
        val entries = matches.map { match ->
            DictionaryEntry(
                headword = match.headword,
                pronunciation = match.reading?.let {
                    listOf(RubySpan(0, match.headword.length, it))
                },
                body = buildStyledDefinition(match)
            )
        }

        return DictionaryResult(entries)
    }

    private fun buildStyledDefinition(match: DbEntry): StyledText {
        val text = buildString {
            append("${match.partOfSpeech}\n")
            match.senses.forEachIndexed { index, sense ->
                append("$sense\n")
            }
        }

        val styledSpans = mutableListOf<StyledSpan>()
        val blockSpans = mutableListOf<BlockSpan>()

        // Style the part-of-speech tag
        val posLength = match.partOfSpeech.length
        styledSpans.add(StyledSpan(
            startIndex = 0,
            endIndex = posLength,
            style = InlineStyle(
                bold = true,
                fontSize = 0.9f,
                foregroundColor = if (isDarkMode) 0xFF90CAF9.toInt() else 0xFF1976D2.toInt()
            )
        ))

        // Create list item blocks for each sense
        var offset = posLength + 1
        match.senses.forEachIndexed { index, sense ->
            val itemText = "$sense\n"
            blockSpans.add(BlockSpan(
                startIndex = offset,
                endIndex = offset + itemText.length - 1,
                blockType = BLOCK_TYPE_LIST_ITEM,
                indentLevel = 1,
                listMarker = "${index + 1}."
            ))
            offset += itemText.length
        }

        return StyledText(
            text = text,
            blockSpans = blockSpans.toTypedArray(),
            styledSpans = styledSpans.toTypedArray()
        )
    }

    override fun onShutdown() {
        if (::db.isInitialized) {
            db.close()
        }
    }
}
```

### 2. AndroidManifest.xml

Register your service with the required intent filter and metadata. **All five
required metadata fields must be present.**

```xml
<service android:name=".MyDictionaryPlugin" android:exported="true">
    <intent-filter>
        <action android:name="io.github.dokuendev.dokuenreader.dictionary.BIND_DICTIONARY_SERVICE" />
        <!-- Declare classification categories: Dictionary, Translator, or both -->
        <category android:name="io.github.dokuendev.dokuenreader.category.DICTIONARY" />
        <category android:name="io.github.dokuendev.dokuenreader.category.TRANSLATOR" />
    </intent-filter>

    <!-- REQUIRED: All five fields must be present. -->
    <meta-data android:name="plugin_name" android:value="My Dictionary" />
    <meta-data android:name="plugin_version" android:value="1.0.0" />
    <meta-data android:name="plugin_author" android:value="Your Name" />
    <meta-data android:name="plugin_description" android:value="Offline J-E dictionary" />
    <meta-data android:name="plugin_license" android:value="MIT" />

    <!-- Optional but recommended -->
    <meta-data android:name="plugin_website" android:value="https://example.com" />
    <meta-data android:name="plugin_support_email" android:value="support@example.com" />

    <!-- Optional inline icon -->
    <meta-data android:name="plugin_inline_icon" android:resource="@drawable/ic_my_plugin" />
    <meta-data android:name="plugin_inline_icon_monochrome" android:resource="@drawable/ic_my_plugin_monochrome" />
</service>
```

| Field                           | Required | Description                               |
|---------------------------------|----------|-------------------------------------------|
| `plugin_name`                   | Yes      | Display name shown in the plugin manager  |
| `plugin_version`                | Yes      | Version string (e.g., "1.0.0")            |
| `plugin_author`                 | Yes      | Your name or organization                 |
| `plugin_description`            | Yes      | Short description of what the plugin does |
| `plugin_license`                | Yes      | License type (e.g., "MIT", "Apache 2.0")  |
| `plugin_website`                | No       | URL for more information                  |
| `plugin_support_email`          | No       | Contact email for support                 |
| `plugin_inline_icon`            | No       | Full-color inline icon (see below)        |
| `plugin_inline_icon_monochrome` | No       | Tinted inline icon (see below)            |

### Inline icon

Dokuen can show a small icon for your plugin where it shows as selected in the app UI, such as in
the dictionaries list in the dictionary settings screen or the summary icons on the main screen.
If not specified, Dokuen shows a generic plugin icon there.

Declare it with either or both of these keys, each pointing at a drawable resource with
`android:resource` (not `android:value`):

- `plugin_inline_icon` is drawn in its own colors. It must not use theme attributes, and it must
  read well on both light and dark backgrounds.
- `plugin_inline_icon_monochrome` is tinted by Dokuen based on the user's color theme.

If both are declared, they should be the same icon geometry, differing only in the colors used.

A key whose value is not a drawable resource, or whose drawable fails to load, is ignored with a
warning in logcat. This icon is separate from the service's `android:icon`, which the plugin
manager shows.

## API Reference

### `DictionaryPluginService`

The base class you extend. Override points:

---

#### `capabilities: Bundle`

Declares what your plugin supports. Dokuen reads these after binding to configure the
lookup pipeline and settings UI.

**Required Capabilities:**

| Key                          | Type         | Description                                                                                         |
|------------------------------|--------------|-----------------------------------------------------------------------------------------------------|
| `SUPPORTED_SOURCE_LANGUAGES` | String Array | BCP-47 codes of languages you can look up. Must include `"ja"` to appear in Dokuen Japanese Reader. |
| `SUPPORTED_TARGET_LANGUAGES` | String Array | BCP-47 codes of languages you return definitions in (e.g. `["en", "es"]`).                          |

Plugins that omit either required capability will be treated as invalid and will not be
offered to the user in the plugin manager.

**Optional Capabilities:**

| Key                        | Type    | Default | Description                                                                            |
|----------------------------|---------|---------|----------------------------------------------------------------------------------------|
| `HANDLES_SEGMENTATION`     | Boolean | `false` | See [Segmentation behavior](#segmentation-behavior) below.                             |
| `REQUIRES_DICTIONARY_FORM` | Boolean | `false` | Dokuen deinflects the word before lookup (ignored when `HANDLES_SEGMENTATION = true`). |
| `REQUIRES_INTERNET`        | Boolean | `false` | Whether the plugin needs network access.                                               |

**Multi-Target Language Support:**

When `SUPPORTED_TARGET_LANGUAGES` contains more than one value, Dokuen automatically
adds a target-language selector to the plugin's settings UI. The selected language is
passed to `onInitialize()` via `PluginHostConfigKeys.TARGET_LANGUAGE`.

When `SUPPORTED_TARGET_LANGUAGES` contains exactly one value, no selector is shown, but
the single value is still passed via `TARGET_LANGUAGE` for consistency.

---

#### Dictionary vs. Translator Plugins

A plugin can be a **Dictionary**, a **Translator**, or both.

- **Dictionary**: Shown in the standard dictionary source list. Queried first when the user taps a
  word.
- **Translator**: Shown in the translator source list. Queried only when the dictionary source
  returns no results.

Classification is declared in the `AndroidManifest.xml` via intent `<category>` tags inside the
`<intent-filter>`:

```xml
<!-- Declare as Dictionary -->
<category android:name="io.github.dokuendev.dokuenreader.category.DICTIONARY" />

<!-- Declare as Translator -->
<category android:name="io.github.dokuendev.dokuenreader.category.TRANSLATOR" />
```

If neither category is declared, the plugin is classified as a Dictionary by default. A single
plugin can declare both categories to act in both roles.

**Translator plugins must set `HANDLES_SEGMENTATION = true`** in their capabilities to receive the
text context properly. Translators receive the query directly and must be capable of handling raw or
unsegmented text.

---

#### Segmentation behavior

The `HANDLES_SEGMENTATION` capability controls what `contextText` contains in `onLookup`.

---

**`HANDLES_SEGMENTATION = false` (default)**

`contextText` is the selected word only. `cursorStartIndex = 0`,
`cursorEndIndex = contextText.length`.

The selected text depends on the user's tap selection mode:

- **Word mode** (default): User taps anywhere in a word, entire word is selected
- **Character mode**: User taps a position, only that character is selected
- **Drag selection**: User drags across multiple words/characters, all selected text is concatenated

If `REQUIRES_DICTIONARY_FORM = true`, the word is deinflected to its dictionary form
before being passed.

```
User taps "食べて" in word mode
→ contextText      = "食べる"   (deinflected, REQUIRES_DICTIONARY_FORM = true)
  cursorStartIndex = 0
  cursorEndIndex   = 3

User taps "食" in character mode
→ contextText      = "食"
  cursorStartIndex = 0
  cursorEndIndex   = 1

User drags over "食べて" and "行く" in word mode
→ contextText      = "食べて行く"   (concatenated, then deinflected as one string)
  cursorStartIndex = 0
  cursorEndIndex   = 6

Note: Deinflection operates on the entire concatenated string by examining its suffix,
not on individual words separately.
```

**Important:** Drag selection can create **disjoint ranges** where non-contiguous text
is selected. For example, if the user selects "食" and "る" while skipping "べて", you
receive `contextText = "食る"`. Your plugin cannot distinguish whether the text came
from a contiguous selection or a disjoint one.

---

**`HANDLES_SEGMENTATION = true` — contiguous selection**

`contextText` is the full OCR block text. `cursorStartIndex` and `cursorEndIndex`
identify the selection within it. You receive surrounding context for
disambiguation and are responsible for your own segmentation and deinflection.

This applies to:

- Single taps (one word selected)
- Continuous drag selections over adjacent words within the same OCR block

```
User taps "食べて" in "今日ご飯食べてから出かけた"
→ contextText      = "今日ご飯食べてから出かけた"
  cursorStartIndex = 4
  cursorEndIndex   = 7

User drags over "食べてから" in the same sentence
→ contextText      = "今日ご飯食べてから出かけた"
  cursorStartIndex = 4
  cursorEndIndex   = 9
```

---

**`HANDLES_SEGMENTATION = true` — disjoint or multi-block selection**

When the user makes a disjoint selection (characters with a gap between them) or
selects across multiple OCR blocks, Dokuen cannot construct a single coherent block
text with honest cursor indices. In this case `contextText` is the concatenated
selected text, `cursorStartIndex = 0`, `cursorEndIndex = contextText.length` — the
same as `HANDLES_SEGMENTATION = false`.

```
User selects "食" and "る" while skipping "べて"
→ contextText      = "食る"    (concatenated selected characters)
  cursorStartIndex = 0
  cursorEndIndex   = 2
```

---

**The invariant that always holds:**

`contextText.substring(cursorStartIndex, cursorEndIndex)` is the primary text of
interest, regardless of `HANDLES_SEGMENTATION` setting or interaction type.

---

#### `configSchema: List<ConfigField>`

Configuration fields presented to the user in the plugin settings screen. See the
[OCR SDK documentation](../ocr/README.md#configschema-listconfigfield) for details
on `ConfigField` properties.

This property is optional. If your plugin does not require any user configuration,
simply do not override this property (it defaults to an empty list).

**Field types:**

- `ConfigFieldType.STRING` — Free-form text input
- `ConfigFieldType.BOOLEAN` — Checkbox or switch
- `ConfigFieldType.INT` — Numeric input
- `ConfigFieldType.ENUM` — Dropdown selection from predefined values (requires `enumValues`)

**Example:**

```kotlin
override val configSchema = listOf(
    ConfigField(
        key = "dictionary_source",
        displayName = "Dictionary Source",
        description = "Choose which dictionary to use",
        type = ConfigFieldType.ENUM,
        defaultValue = "jmdict",
        isRequired = false,
        enumValues = listOf("jmdict", "jmnedict", "kanjidic")
    )
)
```

#### Plugin-Hosted Configuration UI (`configActivityName` & `isConfigured`)

By default, Dokuen builds a configuration UI automatically from your `configSchema`. However, if
your plugin needs a complex configuration flow (e.g., custom OAuth flows, custom UI components, or
reading a configuration file from local storage), your plugin can host its own configuration UI.

To use a plugin-hosted configuration UI, you must:

1. **Specify your configuration Activity** by overriding `configActivityName`:
   ```kotlin
   override val configActivityName = ".MyConfigActivity"
   ```
   *Use a leading dot (e.g. `".MyConfigActivity"`) for a class relative to your plugin's package, or
   a fully-qualified class name.*

   When `configActivityName` is non-null, Dokuen ignores `configSchema` for UI-building and will
   instead launch your Activity when the user taps "Configure".

2. **Declare the Activity in your plugin's `AndroidManifest.xml`**:
   ```xml
   <activity
       android:name=".MyConfigActivity"
       android:exported="true"
       android:theme="@style/Theme.Material3.DayNight">
       <!-- Ensure the activity is launchable by the host app -->
   </activity>
   ```

3. **Report configuration readiness** by overriding `isConfigured()`:
   ```kotlin
   override fun isConfigured(): Boolean {
       // Perform your validation here (e.g., checking if SharedPreferences contain valid credentials)
       return checkCredentialsValid()
   }
   ```
   *Since your plugin manages its own configuration storage (e.g., using its own `SharedPreferences`
   or database), the host cannot verify configuration completeness automatically. Thus, you **must**
   override `isConfigured()` to report whether your plugin is ready to be activated. The default
   implementation returns `true`.*

> [!IMPORTANT]
> **Mutual Exclusivity:** The plugin-hosted configuration flow (`configActivityName` +
`isConfigured()`) and the schema-based configuration flow (`configSchema`) are mutually exclusive.
> If you specify a non-null `configActivityName`, Dokuen will ignore the `configSchema` entirely for
> UI building, and you must manage configuration storage and readiness check yourself.

---

#### `onInitialize(config: Bundle?): InitResult`

Called once when the reading session starts. Load heavy resources here: dictionary
files, network clients, caches.

The `config` Bundle contains two categories of keys:

**User configuration** — values entered by the user in the plugin settings UI, keyed
by `ConfigField.key` strings from your `configSchema`.

**Host configuration** — values provided by Dokuen (defined in `PluginHostConfigKeys`):

| Key                | Type   | Description                                                                                                                                      |
|--------------------|--------|--------------------------------------------------------------------------------------------------------------------------------------------------|
| `LANGUAGE`         | String | Active session source language (e.g. `"ja"`). Use this to select the appropriate internal configuration.                                         |
| `TARGET_LANGUAGE`  | String | User-selected target language (e.g. `"en"`). Provided for all plugins; for multi-target plugins, this is the user's choice from the settings UI. |
| `USER_LOCALE`      | String | User's UI locale (e.g. `"en-US"`) for localizing your error messages.                                                                            |
| `UI_THEME`         | String | `"dark"` or `"light"`. **Use this when choosing text colors** to ensure legibility in both themes.                                               |
| `HOST_SDK_VERSION` | String | Plugin SDK version Dokuen implements (e.g. `"0.7.0"`); absent before 0.7.0. See "Host Compatibility" in the SDK README.                          |

**UI_THEME and Color Accessibility:**

The `UI_THEME` key tells you whether the user's device is in dark or light mode at
initialization time. Use this when setting `foregroundColor` and `backgroundColor` in
`InlineStyle` to ensure your definitions remain legible in both themes.

Text runs without an explicit foreground color automatically receive Dokuen's default
contrasting color for the active theme, so you only need to set colors explicitly for
special styling (e.g., part-of-speech tags, example sentences).

**Example:**

```kotlin
override suspend fun onInitialize(config: Bundle?): InitResult {
    val language = config?.getString(PluginHostConfigKeys.LANGUAGE, "ja")
    val isDarkMode = config?.getString(PluginHostConfigKeys.UI_THEME) == "dark"
    val targetLang = config?.getString(PluginHostConfigKeys.TARGET_LANGUAGE, "en")

    // Choose theme-appropriate colors
    accentColor = if (isDarkMode) 0xFF90CAF9.toInt() else 0xFF1976D2.toInt()

    // Load dictionary for target language
    db = DictionaryDatabase.open(applicationContext, targetLang)
    return InitResultFactory.success()
}
```

Return `InitResultFactory.success()` on success, or
`InitResultFactory.failure(message)` with a user-facing error message on failure.
Dokuen will not start the reading session if initialization fails.

---

#### `onLookup(contextText, cursorStartIndex, cursorEndIndex): DictionaryResult`

Called each time the user selects a word. See [Segmentation behavior](#segmentation-behavior)
above for what `contextText` contains.

**Method Signature:**

```kotlin
suspend fun onLookup(
    contextText: String,
    cursorStartIndex: Int,
    cursorEndIndex: Int
): DictionaryResult
```

**Parameters:**

- `contextText`: The text context (full OCR block or selected text, depending on
  `HANDLES_SEGMENTATION`)
- `cursorStartIndex`: Inclusive start index of the selection in `contextText`
- `cursorEndIndex`: Exclusive end index of the selection in `contextText`

**Return Value:**
Return a `DictionaryResult` containing a list of `DictionaryEntry` objects.

**Error Handling:**

- **Recommended: Throw `DictionaryException` with `WORD_NOT_FOUND`** when no entries are found
- **Also acceptable: Return an empty `DictionaryResult`**. The host treats this the same as
  `WORD_NOT_FOUND`
- **DO throw `DictionaryException`** for genuine errors: network failures, invalid API keys,
  resource exhaustion, etc.
- The base class catches exceptions and converts them to `onFailure()` callbacks automatically
- Both `WORD_NOT_FOUND` exceptions and empty results trigger the same host behavior: showing "no
  definition found" and/or querying the translator

**Example:**

```kotlin
override suspend fun onLookup(
    contextText: String,
    cursorStartIndex: Int,
    cursorEndIndex: Int
): DictionaryResult {
    val word = contextText.substring(cursorStartIndex, cursorEndIndex)

    // Query your dictionary
    val matches = db.findDefinitions(word)

    // For "not found" throw WORD_NOT_FOUND exception or return empty definitions list.
    if (matches.isEmpty()) {
        throw DictionaryException(
            DictionaryErrorCode.WORD_NOT_FOUND,
            "No definition found for \"$word\""
        )
    }

    // Build structured entries
    val entries = matches.map { match ->
        DictionaryEntry(
            headword = match.headword,
            pronunciation = match.reading?.let {
                listOf(RubySpan(0, match.headword.length, it))
            },
            body = buildStyledDefinition(match)
        )
    }

    return DictionaryResult(entries)
}
```

---

#### `onShutdown()`

Called when the session ends. Release all resources allocated in `onInitialize`.

---

### Data Model

All data structures are AIDL parcelables that can be passed across process boundaries.
The SDK provides Kotlin convenience constructors that accept `List<T>` parameters for
better ergonomics.

#### `DictionaryEntry`

Represents a single headword and its full definition.

| Field           | Type              | Description                                                                                                                                    |
|-----------------|-------------------|------------------------------------------------------------------------------------------------------------------------------------------------|
| `headword`      | `String`          | The dictionary form of the word.                                                                                                               |
| `pronunciation` | `RubySpan[]?`     | Ruby annotations for the headword. Each `RubySpan` pairs a character range with its reading. Ignored when `FLAG_HEADWORD_STROKE_ORDER` is set. |
| `headwordSpans` | `HeadwordSpan[]?` | Link annotations for the headword. Each `HeadwordSpan` makes a character range clickable. Ranges must not overlap.                             |
| `body`          | `StyledText`      | The full definition content with optional formatting.                                                                                          |
| `displayFlags`  | `Int`             | Bitmask for entry-level presentation rules. Use `FLAG_HEADWORD_STROKE_ORDER` to request a stroke-order diagram presentation for the headword.  |

**Example:**

```kotlin
// 1. Standard Entry
DictionaryEntry(
    headword = "食べる",
    pronunciation = listOf(
        RubySpan(0, 1, "た"),   // "食" → "た"
    ),
    body = StyledText(
        text = "to eat; to consume",
        styledSpans = listOf(
            StyledSpan(0, 7, InlineStyle(bold = true))  // bold "to eat"
        )
    )
)

// 2. Compound headword with per-component lookup links
DictionaryEntry(
    headword = "日本語",
    pronunciation = listOf(RubySpan(0, 3, "にほんご")),
    headwordSpans = listOf(
        HeadwordSpan(0, 2, "lookup:日本"),  // "日本" links to its own entry
        HeadwordSpan(2, 3, "lookup:語")    // "語" links to its own entry
    ),
    body = StyledText(text = "Japanese language")
)

// 3. Kanji Entry with stroke order diagram
DictionaryEntry(
    headword = "食",
    pronunciation = null,
    body = StyledText(text = "9 strokes, radical 184..."),
    displayFlags = FLAG_HEADWORD_STROKE_ORDER
)
```

#### `StyledText`

A text string paired with optional formatting spans and ruby annotations. Think of it
as an IPC-safe equivalent of Compose `AnnotatedString`.

StyledText uses a **"Separated Span" architecture** where the flat text string is the
single source of truth, and five independent span arrays define structure and styling:

| Field              | Type                 | Description                                      |
|--------------------|----------------------|--------------------------------------------------|
| `text`             | `String`             | The plain text content.                          |
| `blockSpans`       | `BlockSpan[]?`       | Layout containers (lists, boxes, tables).        |
| `styledSpans`      | `StyledSpan[]?`      | Inline text formatting (bold, italic, colors).   |
| `rubySpans`        | `RubySpan[]?`        | Ruby text annotations (pronunciation, furigana). |
| `pitchAccentSpans` | `PitchAccentSpan[]?` | Pitch accent of runs of kana.                    |
| `tagSpans`         | `TagSpan[]?`         | Tags drawn as rounded boxes.                     |

**Architecture:**

- **BlockSpan**: Defines layout structure (where paragraphs, list items, boxes, and tables
  start/end)
- **StyledSpan**: Applies inline text formatting within those structures
- **RubySpan**: Adds pronunciation annotations
- **PitchAccentSpan**: Describes the pitch accent of a run of kana
- **TagSpan**: Marks a run of text as a tag, drawn as a rounded box

**Example:**

```kotlin
StyledText(
    text = "noun\nfood\nmeal",
    blockSpans = listOf(
        BlockSpan(5, 9, blockType = BLOCK_TYPE_LIST_ITEM, indentLevel = 1, listMarker = "1."),
        BlockSpan(10, 14, blockType = BLOCK_TYPE_LIST_ITEM, indentLevel = 1, listMarker = "2.")
    ),
    styledSpans = listOf(
        // Style the part-of-speech tag
        StyledSpan(0, 4, InlineStyle(
            bold = true,
            fontSize = 0.9f,
            foregroundColor = 0xFF1976D2.toInt()
        ))
    )
)
```

#### `BlockSpan`

A `BlockSpan` defines block-level layout for a character range. BlockSpans use **nesting
semantics** — blocks define hierarchical structure and can be nested within each other.

**BlockSpan Fields:**

| Field             | Type      | Description                                                                  |
|-------------------|-----------|------------------------------------------------------------------------------|
| `startIndex`      | `Int`     | Inclusive start position in the text string.                                 |
| `endIndex`        | `Int`     | Exclusive end position in the text string.                                   |
| `blockType`       | `Int`     | Block type: 0=Normal, 1=List Item, 2=Box, 3=Table.                           |
| `indentLevel`     | `Int`     | Indent depth (0 = no indent, 1+ = indent level, typically 16dp per level).   |
| `listMarker`      | `String?` | Optional marker string for list items (e.g., "•", "1.", "α.").               |
| `backgroundColor` | `Int`     | Background color in ARGB format. 0 = transparent. Primarily used with boxes. |

**Block Type Constants:**

```kotlin
import io.github.dokuendev.dokuenreader.dictionary.*

BLOCK_TYPE_NORMAL    // 0 - Normal paragraph (default)
BLOCK_TYPE_LIST_ITEM // 1 - List item with marker and hanging indent
BLOCK_TYPE_BOX       // 2 - Box with background color
BLOCK_TYPE_TABLE     // 3 - Table (parsed as pipe-delimited grid)
```

**Nesting Semantics:**

BlockSpans define hierarchical structure. Nested blocks inherit context from their
parent blocks. For example, a list item within a box container, or a table within
a list item.

**Example - Simple List:**

```kotlin
import io.github.dokuendev.dokuenreader.dictionary.*

val text = "First item\nSecond item\nThird item"
val blockSpans = listOf(
    BlockSpan(0, 10, BLOCK_TYPE_LIST_ITEM, indentLevel = 1, listMarker = "•"),
    BlockSpan(11, 22, BLOCK_TYPE_LIST_ITEM, indentLevel = 1, listMarker = "•"),
    BlockSpan(23, 33, BLOCK_TYPE_LIST_ITEM, indentLevel = 1, listMarker = "•")
)
```

**Example - Nested List:**

```kotlin
val text = "Parent item\nChild item\nAnother child"
val blockSpans = listOf(
    BlockSpan(0, 11, BLOCK_TYPE_LIST_ITEM, indentLevel = 1, listMarker = "1."),
    BlockSpan(12, 22, BLOCK_TYPE_LIST_ITEM, indentLevel = 2, listMarker = "•"),
    BlockSpan(23, 36, BLOCK_TYPE_LIST_ITEM, indentLevel = 2, listMarker = "•")
)
```

**Example - Box with Background:**

```kotlin
val text = "Important note: This is highlighted content."
val blockSpans = listOf(
    BlockSpan(
        startIndex = 0,
        endIndex = 44,
        blockType = BLOCK_TYPE_BOX,
        indentLevel = 0,
        backgroundColor = 0xFFFFF9C4.toInt() // Light yellow
    )
)
```

**Example - Table:**

```kotlin
val text =
    "| Expression | Reading | Meaning |\n| 食べる | たべる | to eat |\n| 飲む | のむ | to drink |"
val blockSpans = listOf(
    BlockSpan(
        startIndex = 0,
        endIndex = text.length,
        blockType = BLOCK_TYPE_TABLE,
        indentLevel = 1
    )
)
```

**Table Format:**

Tables use pipe-delimited syntax. Each line is a row, cells are separated by `|`:

- First row is treated as the header (styled with surfaceVariant background)
- Cells are separated by `|` characters
- Leading/trailing whitespace is trimmed from cell content
- Line breaks within cells can be created using `<br>` or `<br/>` tags

#### `StyledSpan` and `InlineStyle`

A `StyledSpan` pairs a character range (`startIndex` inclusive, `endIndex` exclusive)
with an `InlineStyle`. StyledSpans use **"innermost-wins" override semantics** for
scalar properties, and **additive merge** for boolean properties.

**InlineStyle Fields:**

| Field                 | Type      | Description                                                                   |
|-----------------------|-----------|-------------------------------------------------------------------------------|
| `bold`                | `Boolean` | Bold text.                                                                    |
| `italic`              | `Boolean` | Italic text.                                                                  |
| `fontSize`            | `Float`   | Relative size multiplier (1.0 = normal, 0.9 = smaller, 1.2 = larger).         |
| `foregroundColor`     | `Int`     | Text color in ARGB format. `0` = use default theme color.                     |
| `textBackgroundColor` | `Int`     | Text highlight color in ARGB format. `0` = no background (transparent).       |
| `hoverText`           | `String?` | Clicking this text range opens a pop-up displaying this additional text.      |
| `linkUrl`             | `String?` | Target URL/URI string to make the text range an underlined, styled hyperlink. |

**Span Semantics:**

StyledSpans follow **"innermost-wins" override semantics**:

- **Boolean properties** (bold, italic): Multiple spans are combined **additively**
- **Scalar properties** (fontSize, foregroundColor, textBackgroundColor): The **innermost (nested
  deepest / narrowest range)** span wins for overlapping ranges. If ranges are identical, the last
  span in the array wins.

This matches Compose `AnnotatedString` semantics and ensures predictable behavior.

**Example - Additive Boolean Properties:**

```kotlin
val text = "Bold and italic"
val spans = listOf(
    StyledSpan(0, 15, InlineStyle(bold = true)),      // Bold entire text
    StyledSpan(9, 15, InlineStyle(italic = true))     // Add italic to "italic"
)
// Result:
// [0-9):   bold only
// [9-15):  bold + italic (additive)
```

**Example - Innermost-Wins for Scalar Properties:**

```kotlin
val text = "Color change"
val spans = listOf(
    StyledSpan(0, 12, InlineStyle(foregroundColor = 0xFFFF0000.toInt())),  // Red entire text
    StyledSpan(6, 12, InlineStyle(foregroundColor = 0xFF0000FF.toInt()))   // Override with blue
)
// Result:
// [0-6):   red
// [6-12):  blue (innermost-wins override)
```

**Example - Combined Styling:**

```kotlin
val spans = listOf(
    StyledSpan(0, 10, InlineStyle(bold = true)),
    StyledSpan(5, 15, InlineStyle(italic = true)),
    StyledSpan(7, 12, InlineStyle(
        foregroundColor = 0xFFFF0000.toInt(),
        textBackgroundColor = 0xFFFFFF00.toInt()
    ))
)
// Result:
// [0-5):   bold
// [5-7):   bold + italic
// [7-10):  bold + italic + red text + yellow background
// [10-12): italic + red text + yellow background
// [12-15): italic
```

**Hover Text (`hoverText`):**

Clickable ranges of text can be created to show additional descriptive text in a pop-up when clicked
by the user.
When `hoverText` is set to a non-null string on an `InlineStyle`, the host application registers a
click handler on that character range. When clicked, it displays the specified string in a mini
hover-text overlay.

*Example Hover Text:*

```kotlin
val definitionText = "Contains sodium chloride"
val hoverSpan = StyledSpan(
    startIndex = 9,
    endIndex = 24,
    style = InlineStyle(
        hoverText = "Common salt (NaCl)"
    )
)
```

**Links (`linkUrl`):**

Hyperlinks can be added to text ranges to support external references, internal dictionary
cross-linking (such as "See also" references), or custom interactive operations (like mutating
dictionary state or making custom RPC calls).
When `linkUrl` is set to a non-null string on an `InlineStyle`, the host application automatically:

1. Styles the text range with a contrasting **blue/cyan** link accent color.
2. Applies a visual **underline** (`TextDecoration.Underline`) to denote interactiveness.

**Supported Link Schemes:**

1. **External Web Links**: Use standard URL schemes starting with `http://` or `https://` (e.g.,
   `https://example.com/definition`). These must be properly URL-encoded. When clicked, they are
   opened in the system browser using Android's default URI handler.
2. **Dictionary Lookups (`lookup:`)**: Prefix the target word with `lookup:` (e.g.,
   `lookup:食べる`). The host application extracts the target word and calls the plugin's `onLookup`
   method with that target as the query string. The target string is delivered verbatim to the
   plugin without segmentation or deinflection. Unlike with external URLs, the target string need
   not be URL-encoded. (You may choose to URL-encode it, but if you do, it will not be automatically
   decoded by the host and will be passed back as-is, encoding and all.)
3. **Custom Actions (`action:`)**: Prefix your custom payload with `action:` (e.g.,
   `action:toggle_favorite?id=123`). The host application strips the prefix and passes the remaining
   payload string directly to the plugin's `onExecuteCustomAction` method. Unlike with external
   URLs, the target string need not be URL-encoded. (You may choose to URL-encode it, but if you do,
   it will not be automatically decoded by the host and will be passed back as-is, encoding and
   all.)

**Implementing Custom Actions:**

To support custom action links (`action:`), override the optional `onExecuteCustomAction` method in
your `DictionaryPluginService` subclass. Return a **`CustomActionResult`** on success, or throw an
exception on failure:

* **`CustomActionResult.SuccessMessage(message)`**: Displays a success status message in the host's
  dictionary window UI.
* **`CustomActionResult.UpdateResult(result)`**: Dynamically updates the displayed dictionary
  entries with new result data (e.g., to modify content after toggling a state).
* **`CustomActionResult.UpdateResult(result, message)`**: Does both: updates the displayed entries
  and displays `message` as a success status message.
* **Throwing an exception**: Automatically maps to a failure state in the host UI, displaying your
  exception message.

*Custom Action Service Example:*

```kotlin
class MyDictionaryPlugin : DictionaryPluginService() {

    override suspend fun onExecuteCustomAction(actionPayload: String): CustomActionResult {
        if (actionPayload.startsWith("favorite?word=")) {
            val word = actionPayload.removePrefix("favorite?word=")
            // Toggle word favorite in your database/state
            myDb.toggleFavorite(word)

            // Fetch updated definitions to dynamically update the host popup
            val updatedResult = onLookup(word, 0, word.length)
            return CustomActionResult.UpdateResult(updatedResult)
        } else {
            throw IllegalArgumentException("Unknown custom action: $actionPayload")
        }
    }
}
```

*Example Links in StyledText:*

```kotlin
val linkText = "See also 食べる or Action Toggle"
val spans = listOf(
    // 1. External Link
    StyledSpan(
        startIndex = 0,
        endIndex = 8,
        style = InlineStyle(linkUrl = "https://en.wikipedia.org/wiki/Taberu")
    ),
    // 2. Internal Lookup Link
    StyledSpan(
        startIndex = 9,
        endIndex = 12,
        style = InlineStyle(linkUrl = "lookup:食べる")
    ),
    // 3. Custom Action Link
    StyledSpan(
        startIndex = 16,
        endIndex = 29,
        style = InlineStyle(linkUrl = "action:favorite?word=食べる")
    )
)
```

**Asking the Host for Images or Text During an Action:**

Since SDK 0.7.0, a custom action can ask Dokuen for an image while it runs (the image that was
OCR'd for the current lookup, or the image on the clipboard), or for the clipboard's text. These
are typically used by dictionary plugins with SRS integration, e.g. for embedding images in a note.

As of the current Dokuen version, images are provided only for users with Dokuen Pro. For other
users, every image request is answered with `Denied` (see below). This may change in future
versions, so always handle all possible return values generically rather than relying on that.
Clipboard text is provided to all users.

To make requests, override the two-argument `onExecuteCustomAction` instead of the one-argument
version. Its `context` is a `CustomActionContext`, valid until the method returns:

```kotlin
override suspend fun onExecuteCustomAction(
    actionPayload: String,
    context: CustomActionContext
): CustomActionResult {
    when (val image = context.requestImage(ImageRequestSource.SCREENSHOT, interactive = true)) {
        is ImageRequestResult.Image -> {
            useImage(image.bitmap)
            image.bitmap.recycle()
        }
        ImageRequestResult.NoImage -> { /* carry on without an image */ }
        ImageRequestResult.Denied -> { /* carry on without an image, perhaps notifying the user why */ }
        ImageRequestResult.Cancelled -> return CustomActionResult.SuccessMessage("Cancelled")
    }
    return CustomActionResult.SuccessMessage("Done")
}
```

`context.requestImage(source, interactive = false)` suspends until Dokuen answers, with no time
limit:

* `ImageRequestSource.SCREENSHOT` is the image that was OCR'd for the current lookup (a screenshot,
  or a camera or gallery image). With `interactive = true`, Dokuen lets the user adjust it (for
  example crop it or choose a different image), continue without an image, or cancel the action;
  with `false`, the full image is returned without user interaction.
* `ImageRequestSource.CLIPBOARD` is the first image on the system clipboard, if there is one.
  `interactive` is ignored; clipboard requests never prompt the user.

Make one request at a time; a request made while another is still waiting is answered `NoImage`
(or null, for text and readings) immediately. Sequential requests are fine. A request whose
coroutine was cancelled (for example by `withTimeout`) still counts as waiting until Dokuen
answers it, which for an interactive request may be when the user finishes with it or the action
ends.

`context` is only valid until `onExecuteCustomAction` returns. Requests made through it after that
(for example from a coroutine the action launched elsewhere) are answered `NoImage` (or null, for
text and readings).

The answer is one of:

* `ImageRequestResult.Image`: its `bitmap` is an `ARGB_8888` bitmap that belongs to you; recycle it
  when you are done with it. It may be smaller than the screen or the original file, as Dokuen may
  scale images down.
* `ImageRequestResult.NoImage`: the user chose to continue without an image, the clipboard has no
  image, Dokuen could not answer the request (for example because another request is waiting),
  or Dokuen is older than SDK 0.7.0 (see "Host Compatibility" in the SDK's top-level README).
* `ImageRequestResult.Denied`: Dokuen denied the request. In the current Dokuen version, this
  happens when the user does not have Dokuen Pro; future versions may deny requests for other
  reasons too. Dokuen shows no UI for it, so the user will not know why the image is missing
  unless your plugin tells them.
* `ImageRequestResult.Cancelled`: the action ended while the request was waiting (see below), or
  Dokuen's process went away. Stop without side effects.

Dokuen ends an action when the user cancels it from an image request or moves on (closes the
popup, looks up something else, navigates back or forward), whether or not a request is waiting.
From then on, whatever the action returns is not shown, and any further request is answered
`NoImage` (or null, for text and readings). Dokuen runs one action at a time; taps on other
action links are ignored until it ends.

`context.requestClipboardText()` returns the clipboard's text, or null if there is none. Not every
Dokuen version provides clipboard text, so always handle null. The text is plain (any styling is
dropped) and at most `CustomActionContext.MAX_CLIPBOARD_TEXT_LENGTH` (10,000) UTF-16 code units
long; longer text is cut to that length (one code unit shorter when the cut would split a
surrogate pair). Like clipboard image requests, text requests never prompt the user.

> `requestClipboardText` and `ImageRequestSource.CLIPBOARD` exist because a plugin can't read the
> clipboard directly. Since Android 10, only the app whose window has input focus (or the default
> keyboard) can read the clipboard, and a plugin is a background service with no window.

`context.requestReadings(text)` asks Dokuen how to read `text`. Dokuen splits the text into
words and gives each word the readings of the parts that need one (in Japanese, its runs of
kanji). The method returns null if Dokuen provides no readings, which happens when `text` is
empty or longer than `CustomActionContext.MAX_READINGS_TEXT_LENGTH` (500) UTF-16 code units, when
the session language has no reading format, when the request was refused, or when Dokuen is older
than SDK 0.8.0. Always handle null.

Each `WordReading` has `startIndex` and `endIndex` (the word's range in `text`) and `ruby`, the
`RubySpan`s of the word's parts that have a reading, with offsets into `text` (not into the
word). Every answer follows these rules:

* Words are sorted by `startIndex` and do not overlap. Text that no word covers (whitespace, for
  example) has no reading.
* Each ruby span lies inside its word, a word's spans are sorted and do not overlap, and every
  span has a non-empty `rubyText`.
* Every word's readings are included; the user's known-words list does not apply.
* The format depends on the session language (`PluginHostConfigKeys.LANGUAGE`). The user's
  furigana display settings never change it.

| Language | Words                                                                                                  | Ruby                                                     | Reading format |
|----------|--------------------------------------------------------------------------------------------------------|----------------------------------------------------------|----------------|
| `ja`     | The words Dokuen's tokenizer finds, merged where Dokuen's dictionary reads several of them as one word | Each run of kanji (with digits, for counters such as 1月) | Hiragana       |

Other session languages get null.

Only request what you will use. An interactive request shows UI to the user, and on Android 12
and later reading the clipboard makes the system show a "pasted from your clipboard" notice.

**Showing Progress During an Action:**

While an action runs, Dokuen shows a generic progress text in the popup. Since SDK 0.9.0, an
action can say what it is doing instead, with `context.setProgressMessage(message)`. For
example, an "Add to Anki" action can show "Adding note..." while it works:

```kotlin
override suspend fun onExecuteCustomAction(
    actionPayload: String,
    context: CustomActionContext
): CustomActionResult {
    context.setProgressMessage(getString(R.string.adding_note))
    addNote(actionPayload)
    return CustomActionResult.SuccessMessage(getString(R.string.note_added))
}
```

Call it once, at the start of the action. Actions should finish quickly, so the message only
needs to say what the action is doing, not how far along it is. It is not meant for reporting
each stage of a longer action or for updating a percentage as work proceeds.

A later call replaces the previous message, and `null` (or an empty or blank message) restores
Dokuen's default text. The message is replaced by the action's outcome when the action returns.
Localize messages like any other message (see `PluginHostConfigKeys.USER_LOCALE`).

Keep messages short. Messages longer than `CustomActionContext.MAX_PROGRESS_MESSAGE_LENGTH` (100)
UTF-16 code units are cut to that length, and Dokuen may shorten a message further when it does
not fit on screen.

`setProgressMessage` returns immediately and never fails. It does nothing after the action has
ended, or when Dokuen is older than SDK 0.9.0, in which case Dokuen keeps showing its default
text.

`CustomActionContext` is an interface, so unit tests can call the two-argument
`onExecuteCustomAction` with a fake that returns the answers you want to test.

**Color Accessibility:**

When setting `foregroundColor` or `backgroundColor`, consider the `UI_THEME` value from
`onInitialize()` to ensure legibility in both dark and light modes:

```kotlin
val isDarkMode = config?.getString(PluginHostConfigKeys.UI_THEME) == "dark"
val accentColor = if (isDarkMode) 0xFF90CAF9.toInt() else 0xFF1976D2.toInt()

StyledSpan(0, 10, InlineStyle(
    foregroundColor = accentColor
))
```

Text runs without an explicit foreground color automatically receive Dokuen's default
contrasting color for the active theme.

#### `HeadwordSpan`

Makes a character range within a headword string clickable with a link target.
`HeadwordSpan` is intentionally narrower than `StyledSpan` — headword rendering
is controlled by the host (size, font, stroke-order mode), so general inline
styling is not supported here.

| Field        | Type     | Description                                           |
|--------------|----------|-------------------------------------------------------|
| `startIndex` | `Int`    | Inclusive start of the character range in `headword`. |
| `endIndex`   | `Int`    | Exclusive end of the character range in `headword`.   |
| `linkUrl`    | `String` | The link target. Must not be null or empty.           |

Supported link formats are identical to [`InlineStyle.linkUrl`](#links-linkurl):

- `"lookup:{target}"` — triggers a new lookup for the target word
- `"action:{payload}"` — triggers `onExecuteCustomAction` with the payload
- `"https://..."` — opens an external URL in the system browser

**Constraints:**

- Ranges must not overlap. If they do, behavior is undefined.
- Out-of-bounds spans are ignored.

**Example:**

```kotlin
// "AB" where "A" and "B" are separate lookup links
DictionaryEntry(
    headword = "AB",
    headwordSpans = listOf(
        HeadwordSpan(0, 1, "lookup:A"),
        HeadwordSpan(1, 2, "lookup:B")
    ),
    body = StyledText(text = "...")
)

// Compound word — each kanji compound links to its own entry
DictionaryEntry(
    headword = "日本語",
    pronunciation = listOf(RubySpan(0, 3, "にほんご")),
    headwordSpans = listOf(
        HeadwordSpan(0, 2, "lookup:日本"),
        HeadwordSpan(2, 3, "lookup:語")
    ),
    body = StyledText(text = "Japanese language")
)
```

#### `RubySpan`

Pairs a character range in a text string with a ruby reading (furigana or bopomofo).

| Field        | Type     | Description                                         |
|--------------|----------|-----------------------------------------------------|
| `startIndex` | `Int`    | Inclusive start of the base text range.             |
| `endIndex`   | `Int`    | Exclusive end of the base text range.               |
| `rubyText`   | `String` | The ruby annotation to display above the base text. |

**Example:**

```kotlin
// For the word "乗り換え案内" (norikae annai)
val rubySpans = listOf(
    RubySpan(0, 1, "の"),       // "乗" → "の"
    RubySpan(2, 3, "か"),       // "換" → "か"
    RubySpan(4, 6, "あんない")  // "案内" → "あんない"
)
```

Ruby text is rendered above (or beside, for vertical layouts) the annotated base text
in the Dokuen UI.

#### `PitchAccentSpan`

Describes the pitch accent of a run of kana in a `StyledText`. A `PitchAccentSpan` says what the
pitch is and nothing about how to show it. A host may draw the pitch however it likes, or
ignore the span. Hosts older than SDK 0.10.0 ignore the `pitchAccentSpans` field.

Dokuen draws each span inline, in the body text, as the span's kana at the text's normal size in
a faint color, with a dot graph drawn on top of them: one dot per mora, high or low, joined by
lines, with a hollow dot before each drop and a hollow triangle in a small gap after the last mora
for the pitch of whatever follows the word. The word never breaks across lines. A devoiced mora is
circled with a dotted line. Dokuen has one fixed drawing and no setting for it, and it does not
write a downstep number such as `[3]`. A plugin that wants one writes it as ordinary text in the
body. Dokuen shows a span as plain text instead when it overlaps a `RubySpan` or a `TagSpan`,
when it crosses a block boundary, a newline, or a table cell, or when it is wider than the whole
line. In a table cell, the same happens when the span overlaps a `<br>` tag or begins or ends
with whitespace at the edge of the cell.

| Field           | Type        | Description                                                                                                                                                                                                                   |
|-----------------|-------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `startIndex`    | `Int`       | Inclusive start of the kana in `StyledText.text`.                                                                                                                                                                             |
| `endIndex`      | `Int`       | Exclusive end of the kana in `StyledText.text`.                                                                                                                                                                               |
| `moraLengths`   | `IntArray`  | The length of each mora in UTF-16 code units, in order. They add up to `endIndex - startIndex`. They are relative to the span rather than to the text, so moving a span only changes its two indices.                         |
| `pitchPattern`  | `String`    | One character per mora, `H` for high and `L` for low, followed by one more character for the pitch of whatever follows the word (such as a particle). Its length is `moraLengths.size + 1`, and it contains only `H` and `L`. |
| `nasalMorae`    | `IntArray?` | The 0-based indices of the nasal morae (bidakuon), or null for none.                                                                                                                                                          |
| `devoicedMorae` | `IntArray?` | The 0-based indices of the devoiced morae, or null for none.                                                                                                                                                                  |

**Rules:**

- The text in the range is complete and readable by itself. It must stay correct when the host
  ignores the span.
- A span describes pitch only. Other spans, such as a `StyledSpan`, may overlap it.
- Two `PitchAccentSpan`s must not overlap. If they do, the behavior is undefined.
- `pitchPattern` is always `moraLengths.size + 1` characters long and contains only `H` and
  `L`, whatever form your dictionary's data took.
- Dokuen ignores the whole span, not only the part that is wrong, when any of these is true:
    - `startIndex < 0`, `endIndex > text.length`, or `startIndex >= endIndex`.
    - `moraLengths` is null or empty, contains a length of 0 or less, or does not add up to
      `endIndex - startIndex`.
    - `pitchPattern` is null, is not `moraLengths.size + 1` characters long, or contains a
      character other than uppercase `H` and `L`.
    - `nasalMorae` or `devoicedMorae` contains an index that is negative or not less than
      `moraLengths.size`.

**Examples:**

```kotlin
// いたい (downstep after mora 2)
PitchAccentSpan(0, 3, moraLengths = intArrayOf(1, 1, 1), pitchPattern = "LHLL")

// はし (no downstep)
PitchAccentSpan(0, 2, moraLengths = intArrayOf(1, 1), pitchPattern = "LHH")

// きょう (downstep after mora 1; きょ is one mora of two code units)
PitchAccentSpan(0, 3, moraLengths = intArrayOf(2, 1), pitchPattern = "HLL")

// ばんこ゚う (downstep after mora 3, third mora nasal). The nasal kana is the base kana plus a
// combining handakuten (U+309A), which is how it appears in print. The two code units are one
// mora.
PitchAccentSpan(
    0, 5,
    moraLengths = intArrayOf(1, 1, 2, 1),
    pitchPattern = "LHHLL",
    nasalMorae = intArrayOf(2)
)

// どぼくこうじ (downstep after mora 4, third mora devoiced)
PitchAccentSpan(
    0, 6,
    moraLengths = intArrayOf(1, 1, 1, 1, 1, 1),
    pitchPattern = "LHHHLLL",
    devoicedMorae = intArrayOf(2)
)
```

#### `TagSpan`

Marks a run of a `StyledText`'s text as a "tag", such as a part-of-speech marker or similar.
Dokuen draws a tag as a small box with rounded corners behind the text, either filled with the
tag's color or outlined in it. Dokuen owns the corner radius, the padding, and the border width,
so tags look the same whichever plugin sends them. Hosts older than SDK 0.11.0 ignore the
`tagSpans` field and show the text with whatever its `StyledSpan`s give it.

| Field        | Type      | Description                                                                                                                      |
|--------------|-----------|----------------------------------------------------------------------------------------------------------------------------------|
| `startIndex` | `Int`     | Inclusive start of the tag in `StyledText.text`.                                                                                 |
| `endIndex`   | `Int`     | Exclusive end of the tag in `StyledText.text`.                                                                                   |
| `color`      | `Int`     | ARGB. The fill of a filled tag, or the border of an outlined one. `0` means Dokuen's default tag color, which follows the theme. |
| `outlined`   | `Boolean` | `false` draws a filled box, and `true` draws a border with no fill.                                                              |

**Rules:**

- A tag span draws a box and nothing else. The text keeps the size, weight, and color that its
  `StyledSpan`s give it, and hover text and links work on it as on any other text. If you fill a
  tag, give its text a `foregroundColor` that is legible on the fill.
- **Joining.** When one tag's `endIndex` equals another's `startIndex`, the two are drawn as one
  box: the corners where they meet are square, and there is no gap between them. Any number of tags
  can be chained this way. Joined tags can have different text sizes, such as a smaller label
  joined to a value in body text: the box is as tall as the largest text needs, and each smaller
  part is centered in it. Tags separated by at least one character are separate boxes, and the
  spacing between them is whatever that text is (normally a space).
- Tag spans must not overlap. Dokuen drops a span that overlaps one that starts before it, or at
  the same index earlier in the array.
- A tag is meant to sit on one line of text. Dokuen keeps a tag, and a chain of joined tags, on
  one line unless it is wider than the line.
- **Continuation.** A tag that ends up on more than one line (because it wrapped, or because it
  crosses a newline or a block boundary) is drawn as one box per piece. Only the tag's real start
  and end are rounded. An edge where the tag was cut is square, to show that the tag continues.
- Don't combine a tag with `textBackgroundColor` on the same text. The highlight is drawn over
  the box, so use one or the other.
- A `PitchAccentSpan` that overlaps a tag is shown as plain text, and the part of a tag over the
  base text of a `RubySpan` has no box.
- Dokuen ignores a span when `startIndex < 0`, `endIndex > text.length`, or
  `startIndex >= endIndex`.
- Tags are drawn only in an entry's `body`. The headword and the pronunciation have no tags.

**Example:**

```kotlin
val green = 0xFF5CB85C.toInt()
StyledText(
    // No space between the label and its value: the two tags touch, so they are joined.
    text = "JMdict1234 noun",
    styledSpans = arrayOf(
        StyledSpan(0, 6, InlineStyle(bold = true, foregroundColor = 0xFFFFFFFF.toInt()))
    ),
    tagSpans = arrayOf(
        TagSpan(0, 6, color = green),                   // filled label
        TagSpan(6, 10, color = green, outlined = true), // outlined value, joined to the label
        TagSpan(11, 15)                                 // a separate tag in the default color
    )
)
```

#### `DictionaryResult`

The complete result of a dictionary lookup, wrapping a list of `DictionaryEntry` objects.

| Field     | Type                | Description                                        |
|-----------|---------------------|----------------------------------------------------|
| `entries` | `DictionaryEntry[]` | The list of dictionary entries matching the query. |

**Example:**

```kotlin
DictionaryResult(
    entries = listOf(
        DictionaryEntry(headword = "食べる", ...),
        DictionaryEntry(headword = "食べる", ...)  // Multiple senses
    )
)

// Or for "not found":
DictionaryResult(emptyList())
```

---

## Error Codes

Use `DictionaryErrorCode` constants when throwing `DictionaryException`:

| Code                   | When to use                                                                     |
|------------------------|---------------------------------------------------------------------------------|
| `WORD_NOT_FOUND`       | No dictionary entry found (recommended approach; empty results also acceptable) |
| `INVALID_QUERY`        | Query string is malformed or unsupported                                        |
| `NETWORK_ERROR`        | Network unavailable (for cloud-based dictionaries)                              |
| `AUTHENTICATION_ERROR` | Invalid API key or credentials                                                  |
| `QUOTA_EXCEEDED`       | API rate limit or quota reached                                                 |
| `INTERNAL_ERROR`       | Unexpected error (catch-all; also used for unhandled exceptions)                |

## Security Limits and Performance Guidelines

The host enforces these limits on every `DictionaryResult`. Responses that exceed a
limit are silently truncated rather than rejected, so your plugin continues working:

| Limit                    | Value  | Applies to                                                                                                                                        |
|--------------------------|--------|---------------------------------------------------------------------------------------------------------------------------------------------------|
| `MAX_DICTIONARY_ENTRIES` | 100    | Number of `DictionaryEntry` objects per result                                                                                                    |
| `MAX_BODY_LENGTH`        | 50,000 | Characters in a single `StyledText.text`                                                                                                          |
| `MAX_SPANS_PER_ENTRY`    | 500    | Combined pronunciation `RubySpan`, `HeadwordSpan`, `BlockSpan`, `StyledSpan`, body `RubySpan`, `PitchAccentSpan`, and `TagSpan` objects per entry |

**Timeout:** Complete lookups within **30 seconds**. The host enforces a timeout and
will ignore results that arrive late. If your plugin needs network access, handle
timeouts gracefully and return an error via `DictionaryException`.

**Performance Best Practices:**

1. **Lazy Loading:** Load dictionary data in `onInitialize()`, not in the constructor
2. **Indexing:** Use proper database indices for fast lookups
3. **Async Operations:** Use coroutines for I/O operations (network, disk)
4. **Memory Management:** Release resources in `onShutdown()` to avoid memory leaks

**Network Plugins:**

If your plugin requires internet access:

- Set `REQUIRES_INTERNET = true` in capabilities
- Handle network errors gracefully with user-friendly messages
- Implement request timeouts (shorter than the 30-second host timeout)
- Test behavior when network is unavailable

---

## Color Accessibility and Theme Adaptation

Dokuen supports both dark and light themes. To ensure your definitions remain legible
in both modes, follow these guidelines:

### Using UI_THEME

The `UI_THEME` host config key tells you the current theme at initialization time:

```kotlin
override suspend fun onInitialize(config: Bundle?): InitResult {
    val isDarkMode = config?.getString(PluginHostConfigKeys.UI_THEME) == "dark"

    // Store theme-appropriate colors
    accentColor = if (isDarkMode) {
        0xFF90CAF9.toInt()  // Light blue for dark mode
    } else {
        0xFF1976D2.toInt()  // Dark blue for light mode
    }

    return InitResultFactory.success()
}
```

### Color Guidelines

**Foreground Colors:**

- **Default text:** Set `foregroundColor = 0` to use Dokuen's default text color (automatically
  contrasts with background)
- **Accent text:** Use theme-appropriate colors:
    - Dark mode: Lighter shades (e.g., light blue `0xFF90CAF9`, light green `0xFF81C784`)
    - Light mode: Darker shades (e.g., dark blue `0xFF1976D2`, dark green `0xFF388E3C`)
- **Semantic colors:**
    - Success: Dark mode `0xFF81C784`, Light mode `0xFF388E3C`
    - Warning: Dark mode `0xFFFFB74D`, Light mode `0xFFF57C00`
    - Error: Dark mode `0xFFE57373`, Light mode `0xFFD32F2F`

**Background Colors:**

- **Badges/Tags:** Use subtle backgrounds with sufficient contrast:
    - Dark mode: Darker backgrounds with lighter text
    - Light mode: Lighter backgrounds with darker text
- **Contrast ratio:** Aim for WCAG AA compliance (4.5:1 for normal text, 3:1 for large text)

**Example: Part-of-Speech Tags**

```kotlin
private fun createPosTag(pos: String, isDarkMode: Boolean): StyledSpan {
    val (fg, bg) = if (isDarkMode) {
        0xFFE3F2FD.toInt() to 0xFF1565C0.toInt()  // Light text on dark blue
    } else {
        0xFF1565C0.toInt() to 0xFFE3F2FD.toInt()  // Dark text on light blue
    }

    return StyledSpan(
        startIndex = 0,
        endIndex = pos.length,
        style = InlineStyle(
            bold = true,
            fontSize = 0.9f,
            foregroundColor = fg,
            backgroundColor = bg
        )
    )
}
```

### Testing Both Themes

Always test your plugin in both dark and light modes:

1. Enable dark mode in Android settings
2. Open Dokuen and perform lookups
3. Verify all text is legible and colors have sufficient contrast
4. Switch to light mode and repeat
5. Pay special attention to:
    - Part-of-speech tags
    - Example sentences
    - Highlighted text
    - Background colors

### Accessibility Checklist

- [ ] All text has sufficient contrast (4.5:1 minimum for normal text)
- [ ] Colors are not the only way to convey information (use bold, italic, etc.)
- [ ] Text without explicit colors uses default (theme-appropriate) colors
- [ ] Background colors have contrasting foreground colors
- [ ] Plugin tested in both dark and light modes
- [ ] Color choices work for users with color vision deficiencies

## Testing Your Plugin

### Unit Testing

```kotlin
class MyDictionaryPluginTest {
    @Test
    fun `lookup returns entry for known word`() = runTest {
        val plugin = MyDictionaryPlugin()
        val result = plugin.onLookup(
            contextText = "食べる",
            cursorStartIndex = 0,
            cursorEndIndex = 3
        )
        assertThat(result.entries).isNotEmpty()
        assertThat(result.entries.first().headword).isEqualTo("食べる")
    }

    @Test
    fun `lookup throws WORD_NOT_FOUND for unknown word`() = runTest {
        val plugin = MyDictionaryPlugin()
        val exception = assertThrows<DictionaryException> {
            plugin.onLookup("zzzunknown", 0, 10)
        }
        assertThat(exception.errorCode).isEqualTo(DictionaryErrorCode.WORD_NOT_FOUND)
    }
}
```

### Manual Testing with Dokuen

1. Build and install your plugin APK.
2. Open Dokuen and go to **Settings → Dictionary → Plugins**.
3. Enable your plugin and configure any required settings.
4. Start a reading session, tap a word, and verify the definition appears.
5. Test drag selection: sweep over several adjacent words and verify the result.
6. If your plugin has `HANDLES_SEGMENTATION = true`, also test that the surrounding
   context visible in your logs is the full block sentence, not just the selected word.
