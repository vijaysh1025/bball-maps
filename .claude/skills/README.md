# Agent skills

These skills are vendored from Google's official [android/skills](https://github.com/android/skills)
repository (Apache-2.0, see `LICENSE-android-skills.txt`) at commit `be1f788`, so Claude Code
sessions on this repo follow developer.android.com best practices for the Android side of
`mobile/`.

| Skill | When it applies here |
| --- | --- |
| `jetpack-compose-performance` | Shot chart / animated court recomposition, list and scroll jank |
| `adaptive` | Tablets, foldables, landscape layouts for the court and filters |
| `edge-to-edge` | System bars and insets around screens and bottom sheets |
| `testing-setup` | Unit, UI and screenshot test strategy |
| `r8-analyzer` | Keep rules and shrinking for release builds |
| `anr-audit-and-fix` | Main-thread work (network, parsing) and ANR traces |
| `android-permissions-security` | Manifest permissions, exported components |
| `android-intent-security` | Intent handling and deep links |
| `agp-9-upgrade` | Moving from AGP 8.9 to AGP 9 |
| `android-cli` | Using Google's `android` CLI for builds, devices and skills |
| `android-profiler` | Recording and analysing CPU, memory and frame traces |

Also included, not from android/skills:

| Skill | When it applies here |
| --- | --- |
| `android-clean-architecture` | Module layout, domain/data/presentation layers, UseCases and Repositories in `mobile/` (added by Vijay) |

Left out because they don't fit this app today: camera, cars, on-device AI, identity, ink,
XML-to-Compose and iOS-to-Android migration, media cast, Navigation 3, Play billing/engage,
Glance widgets, TV, Wear and XR.

## Updating

```sh
git clone --depth 1 https://github.com/android/skills /tmp/android-skills
# copy the same folders over .claude/skills/<name>, then bump the commit above
```

Alternatively, install the whole set as a Claude Code plugin:
`/plugin marketplace add android/skills` then `/plugin install android-skills@android-skills`.
