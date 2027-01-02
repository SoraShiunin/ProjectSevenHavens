# ProjectSevenHavens: instructions for coding agents

Start with the [maintainer guide](docs/maintainer-guide.md). It covers build commands, test harnesses, configuration, issues, and PRs.

1. For a PR, confirm the intended base branch, make a focused change, and avoid unrelated rewrites. Keep upstream license notices and attribution intact.
2. Follow the build guide for Blood 0.0.30, JDK 25 and Maven 3.9.9. Keep both x64 libraries in release JARs. Use Java 25’s default native access policy for ordinary startup checks. Report the exact commands and versions used, and distinguish compilation from in-server tests. Never use a live server or real player data for regression tests.
3. Before changing settings or storage, check the [configuration and data rules](docs/maintainer-guide.md#server-configuration). Keep defaults and reload behavior consistent.
4. Redact logs, credentials, webhook URLs, private player information, and machine-specific paths. Do not copy secrets into source, fixtures, issue bodies, or PRs. Do not check out or execute PR code in the Discord notification workflow.
5. Opening a PR or issue is separate from merging, publishing a release, changing repository visibility, or deploying. Do only what the maintainer has asked for.
