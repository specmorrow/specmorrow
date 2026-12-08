import { atxHeading, fenceDelimiter, headingLabel, listItem, withoutClosingHashes } from '@core/openspec/markdown-lines';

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
  return html.replace(/\[([^\]]{1,500})\]\(([^\s)]{1,2000})\)/g, (_match, label: string, escapedUrl: string) => {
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
  let i = 0;
  while (i < lines.length) {
    const line = lines[i++];
    const fence = fenceDelimiter(line);
    if (fence) {
      flushParagraph(); flushList();
      const code: string[] = [];
      for (; i < lines.length; i++) {
        const close = fenceDelimiter(lines[i]);
        if (close && !close.rest.trim() && close.marker === fence.marker && close.length >= fence.length) break;
        code.push(lines[i]);
      }
      i++;
      blocks.push({ html: `<pre><code>${escapeHtml(code.join('\n'))}</code></pre>` });
      continue;
    }
    const heading = atxHeading(line);
    const headingText = heading && withoutClosingHashes(heading.text);
    if (heading && headingText) {
      flushParagraph(); flushList();
      const level = Math.min(6, heading.level + 1);
      blocks.push({ html: `<h${level}>${inlineMarkdown(headingText)}</h${level}>` });
      continue;
    }
    const item = listItem(line);
    if (item) {
      flushParagraph();
      const nextTag = item.ordered ? 'ol' : 'ul';
      if (listTag && listTag !== nextTag) flushList();
      listTag = nextTag; list.push(item.text);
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

const isRequirementsHeading = (line: string) => {
  const heading = atxHeading(line);
  return !!heading && withoutClosingHashes(heading.text).toLowerCase() === 'requirements';
};

function headingLines(lines: readonly string[], matches: (line: string) => boolean): number[] {
  const result: number[] = [];
  let fence: { marker: string; length: number } | undefined;
  lines.forEach((line, index) => {
    const delimiter = fenceDelimiter(line);
    if (fence) {
      if (delimiter && delimiter.marker === fence.marker && delimiter.length >= fence.length && !delimiter.rest.trim()) fence = undefined;
      return;
    }
    if (delimiter && !(delimiter.marker === '`' && delimiter.rest.includes('`'))) { fence = { marker: delimiter.marker, length: delimiter.length }; return; }
    if (matches(line)) result.push(index);
  });
  return result;
}

/** A leading requirement ID of any registered prefix (`SP-RV-0007`, `PB-PC-0007`), optionally in backticks. */
const requirementId = /^`?([A-Z][A-Z0-9]*(?:-[A-Z][A-Z0-9]*)*-\d{4})`?\s+/;

export function specDocument(markdown: string): SpecDocument {
  const content = markdown.replace(/^---\r?\n[\s\S]*?\r?\n---\s*(?:\r?\n|$)/, '');
  const lines = content.split(/\r?\n/);
  const requirementTitle = (line: string) => headingLabel(line, 'Requirement');
  const scenarioTitle = (line: string) => headingLabel(line, 'Scenario');
  const starts = headingLines(lines, line => requirementTitle(line) !== undefined);
  const introductionLines = lines.slice(0, starts[0] ?? lines.length).filter(line => !isRequirementsHeading(line));
  const titleLine = introductionLines.findIndex(line => line.trim());
  if (titleLine >= 0 && /^ {0,3}#\s+/.test(introductionLines[titleLine])) introductionLines.splice(titleLine, 1);
  const introduction = introductionLines.join('\n');
  const requirements = starts.map((start, index) => {
    const end = starts[index + 1] ?? lines.length;
    const title = requirementTitle(lines[start])!;
    const body = lines.slice(start + 1, end);
    const scenarioStarts = headingLines(body, line => scenarioTitle(line) !== undefined);
    const scenarioPosition = scenarioStarts[0] ?? body.length;
    const blocks = markdownBlocks(body.slice(0, scenarioPosition).filter(line => !isRequirementsHeading(line)).join('\n'));
    const scenarios = scenarioStarts.map((scenario, scenarioIndex) => {
      const afterHeading = scenario + 1;
      const scenarioEnd = scenarioStarts[scenarioIndex + 1] ?? body.length;
      return { title: scenarioTitle(body[scenario])!, blocks: scenarioBlocks(body.slice(afterHeading, scenarioEnd).join('\n')) };
    });
    const id = requirementId.exec(title)?.[1] ?? '';
    return { title: title.replace(requirementId, ''), id, heading: title, blocks, scenarios };
  });
  return { introduction: markdownBlocks(introduction), requirements };
}
