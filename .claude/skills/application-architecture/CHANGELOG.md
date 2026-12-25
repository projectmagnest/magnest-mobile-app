# Changelog — application-architecture

History of this skill's rules, newest first. Not linked from SKILL.md on purpose: it is read on demand.
Format: `## <YYYY-MM-DD> — <procedure>` (amend, capture, hygiene, new skill, upgrade …), then one bullet per
rule: `- <ID>: <what changed> (<why>)`.

The skill was installed from the architecture spec; the installed spec version is recorded in
`.arch-spec/state.json`.

## 2026-12-25 — amend, capture
- NET-09: override, problem details and generated payload types (the server publishes its API description)
- PRJ-NET-01: how generated endpoints are called and updated
- AUTH-07: the verdict is the server's own rule, `MagnestTokenVerdict`
