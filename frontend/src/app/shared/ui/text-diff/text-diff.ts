import { Component, TemplateRef, booleanAttribute, computed, input } from '@angular/core';
import { NgTemplateOutlet } from '@angular/common';
import { diffRows, lineDiff, paragraphDiff, type DiffLine } from './diff';

export type TextDiffView = 'split' | 'unified' | 'rendered';
/** Context of `textTemplate`: the new-side text of one row or line. */
export interface TextDiffText { $implicit: string; }

/** Within a change the removed lines come first, then runs of one kind are joined so Markdown keeps its lists and paragraphs. */
function runs(lines: readonly DiffLine[]): { kind: DiffLine['kind']; text: string }[] {
  const result: { kind: DiffLine['kind']; text: string[] }[] = [];
  const push = (kind: DiffLine['kind'], text: string) => result.at(-1)?.kind === kind ? result.at(-1)!.text.push(text) : result.push({ kind, text: [text] });
  for (let index = 0; index < lines.length;) {
    if (lines[index].kind === 'same') { push('same', lines[index++].text); continue; }
    const change: DiffLine[] = [];
    while (index < lines.length && lines[index].kind !== 'same') change.push(lines[index++]);
    for (const kind of ['removed', 'added'] as const) change.filter(line => line.kind === kind).forEach(line => push(kind, line.text));
  }
  return result.map(run => ({ kind: run.kind, text: run.text.join('\n') }));
}

/** Compares two texts side by side, as one unified list, or rendered inline with added and removed runs tinted. */
@Component({
  selector: 'ds-text-diff',
  standalone: true,
  imports: [NgTemplateOutlet],
  templateUrl: './text-diff.html',
  styleUrl: './text-diff.css',
})
export class TextDiff {
  readonly before = input('');
  readonly after = input('');
  readonly view = input<TextDiffView>('split');
  readonly label = input('Text comparison');
  readonly beforeLabel = input('Before');
  readonly afterLabel = input('After');
  /** Side by side compares whole paragraphs or single lines. */
  readonly rows = input<'line' | 'paragraph'>('line');
  readonly hideUnchanged = input(false, { transform: booleanAttribute });
  /** Turns Markdown into HTML for the rendered view; Angular sanitizes the result. */
  readonly render = input<(markdown: string) => string>(text => text);
  /** Turns inline Markdown (bold, code) into HTML in the side by side and unified views; Angular sanitizes the result. */
  readonly inline = input<((text: string) => string) | null>(null);
  /** Renders new-side text, for example to mark passages; defaults to the plain text. */
  readonly textTemplate = input<TemplateRef<TextDiffText> | null>(null);
  /** Marks the new side with `data-quote-source` so a screen can take selections from it only. */
  readonly quoteSource = input(false, { transform: booleanAttribute });

  protected readonly lines = computed(() => lineDiff(this.before(), this.after()));
  protected readonly splitRows = computed(() => diffRows(this.rows() === 'paragraph' ? paragraphDiff(this.before(), this.after()) : this.lines()));
  protected readonly renderedRuns = computed(() => runs(this.lines()).map(run => ({ kind: run.kind, html: this.render()(run.text) })).filter(run => run.html));
}
