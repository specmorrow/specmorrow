export type DeltaOperation = 'ADDED' | 'MODIFIED' | 'REMOVED' | 'RENAMED';
export type ScenarioStatus = 'ADDED' | 'CHANGED' | 'REMOVED' | 'UNCHANGED';

export interface RequirementSection {
  heading: string;
  operation: DeltaOperation | null;
  body: string;
  scenarios: { title: string; text: string }[];
}

export interface DeltaRequirement {
  heading: string;
  operation: DeltaOperation;
  from?: string;
  section?: RequirementSection;
}

export { diffRows, lineDiff, paragraphDiff, type DiffLine, type DiffRow } from '@shared/ui/text-diff/diff';

const fenceLine = /^ {0,3}(`{3,}|~{3,})(.*)$/;
const sectionLine = /^ {0,3}##\s+(ADDED|MODIFIED|REMOVED|RENAMED)\b/i;
const requirementLine = /^ {0,3}###\s+Requirement:\s*(.+?)\s*$/i;
const scenarioLine = /^ {0,3}####\s+Scenario:\s*(.+?)\s*$/i;

const lines = (content: string) => content.replace(/\r\n?/g, '\n').split('\n');
const trimBlank = (value: string[]) => value.join('\n').replace(/^\n+/, '').trimEnd();

// Requirement sections end at the next level-2 or level-3 heading outside fences, matching RequirementAnchors on the server.
export function requirementSections(content: string): RequirementSection[] {
  const sections: RequirementSection[] = [];
  let operation: DeltaOperation | null = null;
  let fence: { marker: string; length: number } | undefined;
  let current: { heading: string; operation: DeltaOperation | null; lines: string[] } | undefined;
  const save = () => { if (current) sections.push(parseSection(current.heading, current.operation, current.lines)); current = undefined; };
  for (const line of lines(content)) {
    const delimiter = fenceLine.exec(line);
    if (fence) {
      current?.lines.push(line);
      if (delimiter && delimiter[1][0] === fence.marker && delimiter[1].length >= fence.length && !delimiter[2].trim()) fence = undefined;
      continue;
    }
    if (delimiter && !(delimiter[1][0] === '`' && delimiter[2].includes('`'))) {
      fence = { marker: delimiter[1][0], length: delimiter[1].length };
    } else if (/^ {0,3}##\s+/.test(line)) {
      save(); operation = (sectionLine.exec(line)?.[1].toUpperCase() as DeltaOperation | undefined) ?? null;
      continue;
    } else if (/^ {0,3}###\s+/.test(line)) {
      save();
      const heading = requirementLine.exec(line)?.[1];
      if (heading) current = { heading, operation, lines: [] };
      continue;
    }
    current?.lines.push(line);
  }
  save();
  return sections;
}

function parseSection(heading: string, operation: DeltaOperation | null, body: string[]): RequirementSection {
  const starts = body.flatMap((line, index) => scenarioLine.test(line) ? [index] : []);
  const scenarios = starts.map((start, index) => ({ title: scenarioLine.exec(body[start])![1], text: trimBlank(body.slice(start + 1, starts[index + 1] ?? body.length)) }));
  return { heading, operation, body: trimBlank(body.slice(0, starts[0] ?? body.length)), scenarios };
}

export function deltaRequirements(content: string): DeltaRequirement[] {
  const result: DeltaRequirement[] = requirementSections(content)
    .filter(section => section.operation && section.operation !== 'RENAMED')
    .map(section => ({ heading: section.heading, operation: section.operation!, section }));
  let operation: string | undefined;
  let from: string | undefined;
  for (const line of lines(content)) {
    if (/^ {0,3}##\s+/.test(line)) operation = sectionLine.exec(line)?.[1].toUpperCase();
    if (operation !== 'RENAMED') continue;
    const rename = /^\s*[-*]\s+(FROM|TO):\s*`?\s*(?:###\s+)?Requirement:\s*(.+?)\s*`?\s*$/i.exec(line);
    if (rename?.[1].toUpperCase() === 'FROM') from = rename[2];
    else if (rename && from) {
      // A renamed requirement that is also MODIFIED keeps its operation but must be looked up by its old name.
      const existing = result.find(item => item.heading === rename[2]);
      if (existing) existing.from = from;
      else result.push({ heading: rename[2], operation: 'RENAMED', from });
      from = undefined;
    }
  }
  return result;
}

export function scenarioChanges(before: RequirementSection | undefined, after: RequirementSection | undefined) {
  const titles = [...new Set([...(after?.scenarios ?? []), ...(before?.scenarios ?? [])].map(item => item.title))];
  return titles.map(title => {
    const old = before?.scenarios.find(item => item.title === title);
    const next = after?.scenarios.find(item => item.title === title);
    const status: ScenarioStatus = !old ? 'ADDED' : !next ? 'REMOVED' : old.text === next.text ? 'UNCHANGED' : 'CHANGED';
    return { title, text: (next ?? old)!.text, status };
  });
}

// Walks earlier delta specs (newest first) to rebuild the text a requirement had before an archived change; undefined means unknown.
export function priorVersion(earlierSpecs: readonly string[], heading: string): { section?: RequirementSection; absent?: true } | undefined {
  let current = heading;
  for (const content of earlierSpecs) {
    const match = deltaRequirements(content).find(item => item.heading === current);
    if (!match) continue;
    if (match.operation === 'REMOVED') return { absent: true };
    if (match.operation === 'RENAMED') { current = match.from!; continue; }
    return { section: match.section };
  }
  return undefined;
}

const sameText = (a?: RequirementSection, b?: RequirementSection) =>
  !!a && !!b && a.body === b.body && a.scenarios.length === b.scenarios.length && a.scenarios.every((scenario, index) => scenario.title === b.scenarios[index].title && scenario.text === b.scenarios[index].text);

/**
 * Orders the deltas several same-day archives made to one heading, using only what their content proves: ADDED comes first,
 * and the one matching the current baseline came last (when no later-dated archive touched the heading). Returns the text
 * before `own`, `{ first: true }` when no same-day delta precedes it, or undefined when the order is not proven.
 */
export function sameDayPrior(own: DeltaRequirement, others: readonly DeltaRequirement[], baseline: RequirementSection | undefined,
    laterTouched: boolean): { section?: RequirementSection; first?: true } | undefined {
  if (!others.length) return { first: true };
  const group = [own, ...others];
  if (group.some(item => item.operation === 'RENAMED')) return undefined;
  const added = group.filter(item => item.operation === 'ADDED');
  if (added.length > 1) return undefined;
  const matchesBaseline = laterTouched ? [] : group.filter(item => item.operation === 'REMOVED' ? !baseline : sameText(item.section, baseline));
  const last = matchesBaseline.length === 1 && matchesBaseline[0] !== added[0] ? matchesBaseline[0] : undefined;
  const middle = group.filter(item => item !== added[0] && item !== last);
  if (middle.length > 1) return undefined;
  const order = [added[0], ...middle, last].filter((item): item is DeltaRequirement => !!item);
  const index = order.indexOf(own);
  if (index === 0) return { first: true };
  const previous = order[index - 1];
  return previous.operation === 'REMOVED' ? {} : { section: previous.section };
}
