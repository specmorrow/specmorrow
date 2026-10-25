import { Component, computed, input, output, signal } from '@angular/core';
import { Avatars } from '../avatars/avatars';
import { Badge } from '../badge/badge';
import { Panel } from '../panel/panel';
import { Skeleton } from '../skeleton/skeleton';

export interface DataColumn {
  key: string;
  label: string;
  width?: string;
  appearance?: 'code' | 'count' | 'person';
  action?: boolean;
}

export interface DataRow {
  id: string;
  cells: Readonly<Record<string, string | number | null>>;
  searchText?: string;
}

export interface DataCellSelection {
  row: DataRow;
  column: DataColumn;
}

@Component({
  selector: 'ds-data-collection',
  standalone: true,
  imports: [Avatars, Badge, Panel, Skeleton],
  templateUrl: './data-collection.html',
  styleUrl: './data-collection.css',
  host: { '[attr.aria-busy]': 'loading() || null' },
})
export class DataCollection {
  readonly label = input.required<string>();
  readonly columns = input.required<readonly DataColumn[]>();
  readonly rows = input.required<readonly DataRow[]>();
  readonly emptyMessage = input('No items to display.');
  readonly filterable = input(false);
  readonly filterPlaceholder = input('Filter items');
  readonly maxRows = input<number | null>(null);
  readonly footerActionLabel = input('');
  readonly selectable = input(false);
  /** Keeps the header and columns and shows placeholder rows while the rows load. */
  readonly loading = input(false);
  readonly rowSelected = output<DataRow>();
  readonly cellSelected = output<DataCellSelection>();
  readonly footerAction = output<void>();
  protected readonly query = signal('');
  protected readonly skeletonRows = computed(() => Array.from({ length: Math.min(this.maxRows() ?? 5, 5) }, (_, index) => index));
  protected readonly matchingRows = computed(() => {
    const term = this.query().trim().toLowerCase();
    if (!this.filterable() || !term) return this.rows();
    return this.rows().filter(row => [row.searchText, ...this.columns().map(column => row.cells[column.key])]
      .some(value => String(value ?? '').toLowerCase().includes(term)));
  });
  protected readonly visibleRows = computed(() => {
    const limit = this.maxRows();
    return limit === null ? this.matchingRows() : this.matchingRows().slice(0, limit);
  });

  protected select(row: DataRow): void {
    this.rowSelected.emit(row);
  }

  protected selectCell(row: DataRow, column: DataColumn): void {
    this.cellSelected.emit({ row, column });
  }
}
