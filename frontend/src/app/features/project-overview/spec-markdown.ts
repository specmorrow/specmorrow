export interface SpecBlock {
  html: string;
}

export interface SpecScenario {
  title: string;
  blocks: SpecBlock[];
}

export interface SpecRequirement {
  title: string;
  id: string;
  /** The heading text after "Requirement:", as the review API names the requirement. */
  heading: string;
  blocks: SpecBlock[];
  scenarios: SpecScenario[];
}

export interface SpecDocument {
  introduction: SpecBlock[];
  requirements: SpecRequirement[];
}

const escapeHtml = (value: string) => value.replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;').replaceAll('"', '&quot;').replaceAll("'", '&#39;');

export function inlineMarkdown(value: string): string {
  let html = escapeHtml(value);
  html = html.replace(/`([^`]+)`/g, '<code>$1</code>');
  html = html.replace(/\*\*([^*]+)\*\*/g, '<strong>$1</strong>');
  return html.replace(/\[([^\]]+)\]\(([^\s)]+)\)/g, (_match, label: string, escapedUrl: string) => {
    const url = escapedUrl.replaceAll('&amp;', '&');
    return /^(https?:\/\/|\/(?!\/)|#)/i.test(url) ? `<a href="${escapeHtml(url)}">${label}</a>` : label;
  });
}

export function markdownBlocks(markdown: string): SpecBlock[] {
  const lines = markdown.split(/\r?\n/);
  const blocks: SpecBlock[] = [];
  let paragraph: string[] = [];
  let list: string[] = [];
  let listTag = '';
  const flushParagraph = () => { if (paragraph.length) blocks.push({ html: `<p>${inlineMarkdown(paragraph.join(' '))}</p>` }); paragraph = []; };
  const flushList = () => { if (list.length) blocks.push({ html: `<${listTag}>${list.map(item => `<li>${inlineMarkdown(item)}</li>`).join('')}</${listTag}>` }); list = []; listTag = ''; };
  for (let i = 0; i < lines.length; i++) {
    const line = lines[i];
    const fence = /^ {0,3}(`{3,}|~{3,})(.*)$/.exec(line);
    if (fence) {
      flushParagraph(); flushList();
      const code: string[] = [];
      const marker = fence[1][0], length = fence[1].length;
      for (i++; i < lines.length; i++) {
        const close = /^ {0,3}(`{3,}|~{3,})\s*$/.exec(lines[i]);
        if (close && close[1][0] === marker && close[1].length >= length) break;
        code.push(lines[i]);
      }
      blocks.push({ html: `<pre><code>${escapeHtml(code.join('\n'))}</code></pre>` });
      continue;
    }
    const heading = /^ {0,3}(#{1,6})\s+(.+?)\s*#*\s*$/.exec(line);
    if (heading) {
      flushParagraph(); flushList();
      const level = Math.min(6, Number(heading[1].length) + 1);
      blocks.push({ html: `<h${level}>${inlineMarkdown(heading[2])}</h${level}>` });
      continue;
    }
    const item = /^ {0,3}([-*+]\s+|\d+[.)]\s+)(.*)$/.exec(line);
    if (item) {
      flushParagraph();
      const nextTag = /^\d/.test(item[1]) ? 'ol' : 'ul';
      if (listTag && listTag !== nextTag) flushList();
      listTag = nextTag; list.push(item[2]);
      continue;
    }
    if (!line.trim()) { flushParagraph(); flushList(); continue; }
    if (list.length) flushList();
    paragraph.push(line.trim());
  }
  flushParagraph(); flushList();
  return blocks;
}

export function scenarioBlocks(markdown: string): SpecBlock[] {
  const steps = markdown.replace(/^ {0,3}[-*+]\s+(?:\*\*)?(GIVEN|WHEN|THEN|AND)\b(?:\*\*)?/gm, '\n\n$1');
  return markdownBlocks(steps).map(block => ({ html: block.html.replace(/^<p>(GIVEN|WHEN|THEN|AND)\b/, '<p><strong class="scenario-label">$1</strong>') }));
}

/** Scenario steps as HTML, with GIVEN/WHEN/THEN/AND as labels. */
export const scenarioHtml = (markdown: string) => scenarioBlocks(markdown).map(block => block.html).join('');

function headingLines(lines: readonly string[], pattern: RegExp): number[] {
  const result: number[] = [];
  let fence: { marker: string; length: number } | undefined;
  lines.forEach((line, index) => {
    const delimiter = /^ {0,3}(`{3,}|~{3,})(.*)$/.exec(line);
    if (fence) {
      if (delimiter && delimiter[1][0] === fence.marker && delimiter[1].length >= fence.length && !delimiter[2].trim()) fence = undefined;
      return;
    }
    if (delimiter && !(delimiter[1][0] === '`' && delimiter[2].includes('`'))) { fence = { marker: delimiter[1][0], length: delimiter[1].length }; return; }
    if (pattern.test(line)) result.push(index);
  });
  return result;
}

/** A leading requirement ID of any registered prefix (`SP-RV-0007`, `PB-PC-0007`), optionally in backticks. */
const requirementId = /^`?([A-Z][A-Z0-9]*(?:-[A-Z][A-Z0-9]*)*-\d{4})`?\s+/;

export function specDocument(markdown: string): SpecDocument {
  const content = markdown.replace(/^---\r?\n[\s\S]*?\r?\n---\s*(?:\r?\n|$)/, '');
  const lines = content.split(/\r?\n/);
  const requirementStart = /^ {0,3}#{1,6}\s+Requirement:\s*(.*)$/i;
  const scenarioStart = /^ {0,3}#{1,6}\s+Scenario:\s*(.*)$/i;
  const starts = headingLines(lines, requirementStart);
  const introductionLines = lines.slice(0, starts[0] ?? lines.length).filter(line => !/^ {0,3}#{1,6}\s+Requirements\s*#*\s*$/i.test(line));
  const titleLine = introductionLines.findIndex(line => line.trim());
  if (titleLine >= 0 && /^ {0,3}#\s+/.test(introductionLines[titleLine])) introductionLines.splice(titleLine, 1);
  const introduction = introductionLines.join('\n');
  const requirements = starts.map((start, index) => {
    const end = starts[index + 1] ?? lines.length;
    const match = requirementStart.exec(lines[start])!;
    const title = match[1].trim();
    const body = lines.slice(start + 1, end);
    const scenarioStarts = headingLines(body, scenarioStart);
    const scenarioPosition = scenarioStarts[0] ?? body.length;
    const blocks = markdownBlocks(body.slice(0, scenarioPosition).filter(line => !/^ {0,3}#{1,6}\s+Requirements\s*#*\s*$/i.test(line)).join('\n'));
    const scenarios = scenarioStarts.map((scenario, scenarioIndex) => {
      const afterHeading = scenario + 1;
      const scenarioEnd = scenarioStarts[scenarioIndex + 1] ?? body.length;
      return { title: scenarioStart.exec(body[scenario])![1].trim(), blocks: scenarioBlocks(body.slice(afterHeading, scenarioEnd).join('\n')) };
    });
    const id = requirementId.exec(title)?.[1] ?? '';
    return { title: title.replace(requirementId, ''), id, heading: title, blocks, scenarios };
  });
  return { introduction: markdownBlocks(introduction), requirements };
}
