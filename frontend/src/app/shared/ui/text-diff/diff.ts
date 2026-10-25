export interface DiffLine { kind: 'same' | 'added' | 'removed'; text: string }
export interface DiffRow { kind: 'same' | 'changed'; before?: string; after?: string }

const lines = (content: string) => content.replace(/\r\n?/g, '\n').split('\n');

// shortcut: O(n·m) LCS table, fine for spec-sized files; switch to Myers if specs reach thousands of lines.
export function lineDiff(before: string, after: string): DiffLine[] {
  return sequenceDiff(before ? lines(before) : [], after ? lines(after) : []);
}

// Side-by-side rows compare whole paragraphs, as the live comparison does.
export function paragraphDiff(before: string, after: string): DiffLine[] {
  const paragraphs = (value: string) => value.replace(/\r\n?/g, '\n').split(/\n\s*\n/).map(item => item.trim()).filter(Boolean);
  return sequenceDiff(paragraphs(before), paragraphs(after));
}

function sequenceDiff(a: readonly string[], b: readonly string[]): DiffLine[] {
  const table = Array.from({ length: a.length + 1 }, () => new Array<number>(b.length + 1).fill(0));
  for (let i = a.length - 1; i >= 0; i--) for (let j = b.length - 1; j >= 0; j--) table[i][j] = a[i] === b[j] ? table[i + 1][j + 1] + 1 : Math.max(table[i + 1][j], table[i][j + 1]);
  const result: DiffLine[] = [];
  let i = 0, j = 0;
  while (i < a.length || j < b.length) {
    if (i < a.length && j < b.length && a[i] === b[j]) { result.push({ kind: 'same', text: a[i] }); i++; j++; }
    else if (j < b.length && (i === a.length || table[i][j + 1] >= table[i + 1][j])) result.push({ kind: 'added', text: b[j++] });
    else result.push({ kind: 'removed', text: a[i++] });
  }
  return result;
}

export function diffRows(diff: readonly DiffLine[]): DiffRow[] {
  const rows: DiffRow[] = [];
  for (let index = 0; index < diff.length;) {
    if (diff[index].kind === 'same') { rows.push({ kind: 'same', before: diff[index].text, after: diff[index].text }); index++; continue; }
    const removed: string[] = [], added: string[] = [];
    for (; index < diff.length && diff[index].kind !== 'same'; index++) (diff[index].kind === 'removed' ? removed : added).push(diff[index].text);
    for (let row = 0; row < Math.max(removed.length, added.length); row++) rows.push({ kind: 'changed', before: removed[row], after: added[row] });
  }
  return rows;
}

