#!/usr/bin/env bash
# Bumps the version in gradle.properties and stamps the CHANGELOG.md section for one pull request.
# Usage: scripts/bump-version.sh "<conventional pull request title>" [base-ref, default origin/main]
# The next version is the top version of the base ref's CHANGELOG.md plus the title's bump:
# `type!:` or `BREAKING CHANGE` = major, feat = minor, anything else = patch.
# The entries are the ones the author wrote under `## Unreleased`; they move under `## <next version> - <date>` and
# `## Unreleased` is left empty again, like the Gradle `patchChangelog` task does at release. A pull request without
# entries gets one line made from its title, marked so a rerun replaces it. A pull request that was stamped before gets
# its new entries added to the section it has, and a title edit renames that section.
# Idempotent: run it again after a title edit or a new entry.
set -euo pipefail
cd "$(dirname "$0")/.."

title=${1:?usage: bump-version.sh "<pull request title>" [base-ref]}
base=${2:-origin/main}

re='^([a-z]+)(\([^)]*\))?(!)?: (.+)$'
[[ $title =~ $re ]] || { echo "not a Conventional Commits title: $title" >&2; exit 1; }
type=${BASH_REMATCH[1]} breaking=${BASH_REMATCH[3]} text=${BASH_REMATCH[4]}

base_changelog=$(git show "$base:CHANGELOG.md")
current=$(sed -n 's/^## \([0-9][0-9.]*\) - .*/\1/p' <<<"$base_changelog" | head -1)
[[ -n $current ]] || { echo "no released version in $base:CHANGELOG.md" >&2; exit 1; }
IFS=. read -r major minor patch <<<"$current"
if [[ -n $breaking ]]; then major=$((major + 1)) minor=0 patch=0
elif [[ $type == feat ]]; then minor=$((minor + 1)) patch=0
else patch=$((patch + 1)); fi
next=$major.$minor.$patch

case $type in feat) group=Added ;; fix) group=Fixed ;; *) group=Changed ;; esac
text="$(tr '[:lower:]' '[:upper:]' <<<"${text:0:1}")${text:1}"
[[ $text == *. ]] || text+=.

released=$(sed -n 's/^## \([0-9][0-9.]*\) - .*/\1/p' <<<"$base_changelog")
RELEASED=$released NEXT=$next TODAY=$(date -u +%F) GROUP=$group TEXT=$text python3 - <<'PY'
import os, re

MARK = "<!-- from the pull request title -->"
released = set(os.environ["RELEASED"].split())
sections = re.split(r"(?m)^(?=## )", open("CHANGELOG.md").read())
preamble, sections = sections[0], sections[1:]

entries, date, kept, unreleased = [], os.environ["TODAY"], [], False
for section in sections:
    heading, _, body = section.partition("\n")
    stamped = re.fullmatch(r"## (\d[\d.]*) - (.+)", heading)
    if heading.strip() == "## Unreleased":
        unreleased = True
        entries.append(body)
    elif stamped and stamped.group(1) not in released:
        # A section of this pull request from an earlier run: keep its date and its entries.
        if stamped.group(1) == os.environ["NEXT"]:
            date = stamped.group(2)
        entries.append(body)
    else:
        kept.append(section if section.endswith("\n") else section + "\n")
if not unreleased:
    raise SystemExit("CHANGELOG.md has no '## Unreleased' section")

# Entries by `### group`, in order of first appearance: a heading both runs wrote is one heading, and one left without entries goes.
groups = {}
group = None
for line in "\n".join(entries).splitlines():
    if MARK in line or not line.strip():
        continue
    if line.startswith("### "):
        group = line.strip()
    else:
        groups.setdefault(group, []).append(line)
    groups.setdefault(group, groups.get(group, []))
body = "\n\n".join((f"{name}\n\n" if name else "") + "\n".join(lines) for name, lines in groups.items() if lines)
if not body:
    body = f"### {os.environ['GROUP']}\n\n- {os.environ['TEXT']} {MARK}"
out = f"{preamble}## Unreleased\n\n## {os.environ['NEXT']} - {date}\n\n{body}\n\n" + "\n".join(kept)
open("CHANGELOG.md", "w").write(out.rstrip("\n") + "\n")
PY
sed -i.bak "s/^version=.*/version=$next/" gradle.properties && rm gradle.properties.bak
echo "$next"
