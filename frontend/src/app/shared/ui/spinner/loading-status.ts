import { Injectable, computed, signal } from '@angular/core';

interface LoadingEntry { readonly label: string }

/** Labels of everything loading right now; the shared spinner popup shows them. */
@Injectable({ providedIn: 'root' })
export class LoadingStatus {
  private readonly entries = signal<readonly LoadingEntry[]>([]);
  readonly labels = computed(() => this.entries().map(entry => entry.label));

  /** Registers a label and returns the function that removes it again. */
  start(label: string): () => void {
    const entry: LoadingEntry = { label };
    this.entries.update(entries => [...entries, entry]);
    return () => this.entries.update(entries => entries.filter(other => other !== entry));
  }
}
