# marimo-pycharm

Native IntelliJ Platform plugin for opening and running marimo `.py` notebooks in PyCharm 2026.1+ and IntelliJ IDEA Ultimate 2026.1+ with the Python plugin installed.

This first implementation uses IntelliJ Platform editor, Swing, and JCEF APIs together with a direct JSON-RPC stdio bridge to `marimo-lsp`. The backing `.py` file remains the source of truth.

## Requirements

- PyCharm 2026.1+ or IntelliJ IDEA Ultimate 2026.1+ with Python plugin.
- `marimo-lsp` available through one of:
  - custom command in `Settings | Tools | marimo`
  - configured `uv` path
  - `uvx marimo-lsp` on `PATH`

## Development

```bash
./gradlew test
./gradlew runIde
./gradlew buildPlugin
./gradlew verifyPlugin
```

## Project Layout

- `src/main/kotlin`: IntelliJ plugin services, editor integration, notebook model, and settings UI.
- `src/main/resources`: plugin descriptor, icons, localized messages, and renderer assets.
- `src/test/kotlin`: unit tests for notebook detection, serialization, routing, payload handling, and URI helpers.

## Notes

The plugin code is Apache-2.0. Protocol shapes and notebook behavior are based on public behavior and documentation from `marimo-lsp`; no source code is copied.
