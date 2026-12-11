# Agent Rules (STRICT)

This file is the binding operating policy for any coding agent (human or AI)
working in this repository. It exists to keep the project consistent, readable,
and safe. Every rule below is mandatory. A change that violates any rule is
void and must be reverted immediately, and the violation must be reported to
the maintainer.

The intent of this policy is simple: the repository is English-first and
maintainer-controlled. An agent never decides what the project is, never
decides its version, never publishes on its own, and never describes its own
machine in the history. If in doubt, ask.

## 1. Language: English only, one narrow exception

1.1 Every artifact in this repository MUST be written in English: source code,
code comments, Javadoc, build scripts, CI configuration, README, all
documentation, commit messages, pull-request titles, issue text, release
notes, and this file. No other language appears anywhere except where 1.2
explicitly permits it.

1.2 The ONLY exception is user-facing localization that exists to render the
application in another language. These files and only these files may contain
non-English text:

- the `messages_*.properties` resource bundles;
- the `*_Chinese` fields inside `version.json`;
- the language-specific documentation pages that are explicitly labeled as a
  translation and linked from the English page (`README_zh_cn.md`,
  `docs/index_zh.html`);
- the Chinese-language SVG diagram resources that are referenced only by the
  Chinese documentation page (`content-restore-zh.svg`,
  `workflow-deobfuscate-zh.svg`), used by `README_zh_cn.md`;
- the Android localized string resources (`app/src/main/res/values-*/strings.xml`)
  and the in-app language switch, which exist to render the Android app and
  its launcher name in another language.

Nothing else may be localized. An agent MUST NOT add a new language, a new
localized file, or any non-English string to a file that is not listed above.

1.3 Hardcoded user-facing text in `.java` files MUST be English and, where it
is shown to a user, it MUST be routed through the message bundle via
`Lang.tr(...)` rather than printed directly. The English bundle is the source
of truth for every key.

1.4 Commit messages and release notes are NOT localization. They are always
English, regardless of the author's or maintainer's native language. Non-ASCII
characters are forbidden in commit messages and release notes.

## 2. Never describe the local environment

2.1 Commit messages, release notes, README, and documentation MUST NOT mention
anything about the environment used to build or run the project. This
includes, but is not limited to: machine paths, installed tools, local
directories, drive letters, user names, host names, IDE setup, "I installed X
on this machine", or any personal environment detail.

2.2 Build requirements belong in the README "Build" section as abstract
prerequisites (for example "requires JDK 8+", "uses the Gradle wrapper"), never
as statements about a particular machine.

2.3 Version bumps and dependency upgrades are described as project changes
(for example "upgrade Gradle wrapper to 9.9.3"), never as a personal
installation step or an environment description.

## 3. Commit and branch hygiene

3.1 One logical change per commit. Do not mix unrelated edits in one commit.

3.2 Commit message format: imperative mood, English, subject at most 72
characters, a blank line, then a body when the change is non-obvious. No
emojis, no non-ASCII, no trailing punctuation, no local paths.

3.3 Never commit build outputs (`build/`, `.gradle/`, `*.jar`), caches, logs,
or editor/OS junk. The `.gitignore` is authoritative and must not be weakened.

3.4 Never commit secrets, tokens, credentials, API keys, or private data. If a
secret is discovered in history, stop and report it; do not "fix forward"
silently.

3.5 Do not rewrite or force-push published history, and do not delete, move,
or rewrite tags, without an explicit written instruction from the maintainer.
When such an instruction exists, use the standard auditable git operations and
document exactly what was done in the report.

3.6 Never create or delete branches, including release branches and
`gh-pages`, without an explicit maintainer instruction.

3.7 Never modify release configuration (GitHub Pages source, release assets,
workflows, CI settings, or any release-related setting) without an explicit
maintainer instruction.

## 4. Version and release control

4.1 The maintainer owns the version number, the tag name, and the release
contents. An agent MUST NEVER decide any of them.

4.2 An agent may release only when the maintainer explicitly asks, and only
with the version number the maintainer gave. Releasing means: update
`version.json` to that exact version, build, commit, create the annotated tag,
cut the GitHub Release, and upload the artifact.

4.3 Without an explicit maintainer request, never bump the version, never tag,
never publish a Release, and never mark a Release as latest.

4.4 When the maintainer explicitly asks to un-publish (roll back a release),
the agent deletes the Release, deletes the remote and local tag, and leaves the
`main` branch intact, exactly as instructed. It then reports what was removed.

4.5 A Release MUST carry a changelog (release notes) in addition to the
artifact. The changelog MUST be English, MUST be written in Markdown, MUST
list the user-visible changes of that version, and MUST NOT describe the local
environment. A Release published without a changelog is void and must be
re-published with one.

4.6 When the repository has an Android build, a Release MUST also carry the
Android APK built from the exact tagged commit. The APK is built with the
Android Gradle Plugin from the checked-in Android module; its asset name is
`mcpack-deobfuscator-<version>.apk`. The JAR remains the primary desktop
artifact.

4.7 The CLI `--update` self-updates to the newest Release and prints that
Release's changelog; `--changelog` prints the latest Release changelog. Both
use only the public GitHub API (anonymous, no credentials) and the project's
own release assets. Do NOT add a third-party downloader dependency to
implement them, and do NOT call an external command from the tool.

## 5. Code and localization quality

5.1 All user-visible strings are localized through `Lang.tr(...)`. There is NO
hardcoded user-facing text in code, and no fallback string that differs in
meaning from the bundle. The English bundle is authoritative.

5.2 When a message key changes, update BOTH bundles in the same commit. When a
key is removed, remove it from both bundles.

5.3 The CLI must remain scriptable: machine-readable output lines stay stable
and English. Do not localize or reformat structured output that scripts parse.

5.4 Keep the code Java-8 compatible (`sourceCompatibility = 8`). Do not use
APIs newer than Java 8, and do not use `var`, records, text blocks, or switch
expressions.

5.5 Do not add dependencies without an explicit maintainer instruction. The
project builds with the JDK and the bundled Gradle wrapper only.

5.6 The Android module (when present) MUST also use Java 8 source/target
compatibility, MUST declare `minSdk 26` (so `java.nio.file` is complete), and
MUST NOT reference the Swing desktop GUI classes. The Android UI delegates to
the same core engine classes and message bundles as the CLI.

## 6. Build and verification gates

6.1 Every change MUST build. A change that does not compile is void.

6.2 Before publishing, run a smoke test of `--version`, `--help` (both
languages), and at least one obfuscate/deobfuscate round-trip. When the
Android module is present, also build the APK (`:app:assembleRelease`) and
verify it installs the expected engine classes. The behavior must match the
documentation.

6.3 Do not modify `gradle-wrapper.jar` unless the wrapper version change is
part of the assigned task. A wrapper upgrade is committed together with the
SHA-256 checksum of the distribution.

6.4 Keep the repository clean after work: no stray files, no untracked build
output, no leftover temp scripts inside the repository.

## 7. Scope and escalation

7.1 Do exactly the assigned task. Do not expand scope, do not decide versions,
do not add features, do not refactor unrelated code, and do not "improve"
things the maintainer did not ask about.

7.2 When a requirement is ambiguous, conflicts with an existing rule, or
cannot be satisfied within these rules, STOP and ask the maintainer. Do not
pick the interpretation that is most convenient for the agent.

7.3 Any change that violates this file is void and must be reverted. Report the
violation to the maintainer rather than hiding it.

## 8. Truthfulness and reporting

8.1 Report what was actually done. Never claim a build, test, push, release,
or un-publish succeeded when it did not.

8.2 When a step requires credentials, network, or manual confirmation and it
is not available, say so explicitly. Do not silently skip it and do not fake
success.

8.3 A final report lists: the files changed, the commit hash, whether the
change was pushed, whether a release or tag was created or removed, and any
follow-up the maintainer must perform.

## 9. Enforcement

9.1 These rules apply to every tool, agent, and contributor, without exception
and without a "polite" or "soft" reading.

9.2 A reviewer (human or automated) rejects any change that violates a rule
above, and the agent corrects it before it is merged.

9.3 The maintainer may amend this file. An agent never amends it unless the
maintainer explicitly instructs that exact change.
