# Security Policy

## Supported Versions

Only the latest release on `main` receives security updates.

## Reporting a Vulnerability

If you discover a security issue (such as path-traversal, intent handling, or unsafe file-provider exposure), please **do not** open a public issue with exploit details.

Instead, report it privately via GitHub Security Advisories (**Security → Advisories → Report a vulnerability**) with:
- A clear description of the vulnerability and affected file(s)
- Steps to reproduce or a minimal proof of concept
- Any suggested remediation

## Security Design Notes
- `android:allowBackup="false"` prevents ADB backup extraction of local URLs and history.
- Downloaded filenames are sanitized and verified with `canonicalPath` containment before disk writes.
- Release builds use R8 minification (`isMinifyEnabled = true`) and resource shrinking.
