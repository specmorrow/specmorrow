// Line scanners for OpenSpec markdown. Plain string scans instead of regexes with adjacent
// overlapping quantifiers, which backtrack super-linearly on long lines (SonarCloud S8786).

export interface FenceDelimiter { marker: string; length: number; rest: string }
export interface AtxHeading { level: number; text: string }

/** An opening or closing code-fence line: up to three spaces, then three or more backticks or tildes. */
export function fenceDelimiter(line: string): FenceDelimiter | null {
  let start = 0;
  while (start < 3 && line[start] === ' ') start++;
  const marker = line[start];
  if (marker !== '`' && marker !== '~') return null;
  let end = start;
  while (line[end] === marker) end++;
  return end - start >= 3 ? { marker, length: end - start, rest: line.slice(end) } : null;
}

/** An ATX heading: up to three spaces, one to six `#`, whitespace, then the trimmed text (possibly empty). */
export function atxHeading(line: string): AtxHeading | null {
  let start = 0;
  while (start < 3 && line[start] === ' ') start++;
  let end = start;
  while (line[end] === '#') end++;
  const level = end - start;
  return level >= 1 && level <= 6 && /^\s/.test(line.slice(end, end + 1)) ? { level, text: line.slice(end).trim() } : null;
}

/** The text after `<label>:` in a heading of the given level (any level when omitted), trimmed; undefined for other lines. */
export function headingLabel(line: string, label: string, level?: number): string | undefined {
  const heading = atxHeading(line);
  const prefix = `${label}:`;
  if (!heading || (level !== undefined && heading.level !== level)) return undefined;
  return heading.text.slice(0, prefix.length).toLowerCase() === prefix.toLowerCase() ? heading.text.slice(prefix.length).trim() : undefined;
}

/** Heading text without an optional closing run of `#`. */
export function withoutClosingHashes(text: string): string {
  let end = text.length;
  while (end > 0 && text[end - 1] === '#') end--;
  return end === text.length || end === 0 ? text : text.slice(0, end).trimEnd();
}

/** A bullet or numbered list item: up to three spaces, `-`, `*`, `+`, `1.` or `1)`, whitespace, then the item text. */
export function listItem(line: string): { ordered: boolean; text: string } | null {
  let start = 0;
  while (start < 3 && line[start] === ' ') start++;
  let end = start;
  while (line[end] >= '0' && line[end] <= '9') end++;
  const ordered = end > start;
  const marker = ordered ? line[end] : line[start];
  if (ordered ? marker !== '.' && marker !== ')' : marker !== '-' && marker !== '*' && marker !== '+') return null;
  const after = ordered ? end + 1 : start + 1;
  return /^\s/.test(line.slice(after, after + 1)) ? { ordered, text: line.slice(after).trimStart() } : null;
}
