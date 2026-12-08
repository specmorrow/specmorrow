import type { OpenSpecSnapshotFileDto } from '../api/generated';
import { fenceDelimiter } from './markdown-lines';

export function headingCounts(content: string) {
  let requirements = 0;
  let scenarios = 0;
  let fence: { marker: string; length: number } | undefined;
  for (const line of content.split(/\r?\n/)) {
    const delimiter = fenceDelimiter(line);
    if (fence) {
      if (delimiter && delimiter.marker === fence.marker && delimiter.length >= fence.length && !delimiter.rest.trim()) fence = undefined;
      continue;
    }
    if (delimiter && !(delimiter.marker === '`' && delimiter.rest.includes('`'))) {
      fence = { marker: delimiter.marker, length: delimiter.length };
      continue;
    }
    const heading = /^ {0,3}#{1,6}[ \t]+(Requirement|Scenario):/i.exec(line);
    if (heading?.[1].toLowerCase() === 'requirement') requirements++;
    if (heading?.[1].toLowerCase() === 'scenario') scenarios++;
  }
  return { requirements, scenarios };
}

export function snapshotSummary(files: readonly OpenSpecSnapshotFileDto[]) {
  const baseline = files.filter(file => !file.archived && /^specs\/.+\/spec\.md$/.test(file.path))
    .map(file => ({ file, capability: file.path.slice(6, -8), name: capabilityName(file.path.slice(6, -8), file.content), ...headingCounts(file.content) }))
    .sort((a, b) => a.capability.localeCompare(b.capability));
  const changes = new Map<string, { path: string; name: string; archived: boolean; files: OpenSpecSnapshotFileDto[] }>();
  for (const file of files) {
    const match = /^(changes\/archive|archive|changes)\/([^/]+)\//.exec(file.path);
    if (!match) continue;
    const key = `${match[1]}/${match[2]}`;
    const change = changes.get(key) ?? { path: key, name: match[2], archived: file.archived, files: [] };
    change.files.push(file);
    changes.set(key, change);
  }
  const ordered = [...changes.values()].sort((a, b) => a.name.localeCompare(b.name));
  ordered.forEach(change => change.files.sort((a, b) => a.path.localeCompare(b.path)));
  return {
    baseline,
    requirements: baseline.reduce((total, item) => total + item.requirements, 0),
    scenarios: baseline.reduce((total, item) => total + item.scenarios, 0),
    active: ordered.filter(change => !change.archived),
    archived: ordered.filter(change => change.archived),
  };
}

function readableName(slug: string): string {
  return slug.replace(/[-_]/g, ' ').replace(/\b\w/g, letter => letter.toUpperCase());
}

export function groupBaseline(baseline: ReturnType<typeof snapshotSummary>['baseline']) {
  const groups = new Map<string, { code: string; name: string; items: typeof baseline; requirements: number; scenarios: number }>();
  for (const item of baseline) {
    const code = item.capability.includes('/') ? item.capability.split('/')[0] : '';
    const group = groups.get(code) ?? { code, name: code ? domainName(code, baseline) : 'General', items: [], requirements: 0, scenarios: 0 };
    group.items.push(item); group.requirements += item.requirements; group.scenarios += item.scenarios;
    groups.set(code, group);
  }
  return [...groups.values()].map(group => ({ ...group, capabilityCount: group.items.length }));
}

// A domain is named by the `domain` frontmatter of the first of its specs that declares one, otherwise by its folder.
function domainName(code: string, baseline: ReturnType<typeof snapshotSummary>['baseline']): string {
  return baseline.filter(item => item.capability.startsWith(`${code}/`))
    .map(item => frontmatterValue(item.file.content, 'domain')).find(Boolean) ?? readableName(code);
}

export function capabilityName(capability: string, content: string): string {
  return frontmatterValue(content, 'sidebar_label') ?? readableName(capability.split('/').at(-1) ?? capability);
}

function frontmatterValue(content: string, key: string): string | undefined {
  const frontmatter = /^---\r?\n([\s\S]*?)\r?\n---(?:\r?\n|$)/.exec(content)?.[1];
  const value = frontmatter && new RegExp(`^${key}:\\s*(.+)$`, 'm').exec(frontmatter)?.[1].trim();
  return value && !['|', '>'].includes(value) ? value.replace(/^(['"])(.*)\1$/, '$2') : undefined;
}
