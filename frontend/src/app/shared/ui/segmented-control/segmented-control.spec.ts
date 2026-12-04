import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { SegmentedControl, type SegmentedOption } from './segmented-control';

@Component({
  standalone: true,
  imports: [SegmentedControl],
  template: `<ds-segmented label="Compare view" [options]="options" [(value)]="mode" />`,
})
class Host {
  readonly options: SegmentedOption<'split' | 'unified'>[] = [{ value: 'split', label: 'Side by side' }, { value: 'unified', label: 'Unified' }];
  readonly mode = signal<'split' | 'unified'>('split');
}

describe('SegmentedControl', () => {
  it('renders a labelled group of native toggle buttons with the selected value pressed', async () => {
    const fixture = TestBed.createComponent(Host);
    await fixture.whenStable();
    const group = (fixture.nativeElement as HTMLElement).querySelector('ds-segmented')!;
    const buttons = [...group.querySelectorAll('button')];

    expect(group.getAttribute('role')).toBe('group');
    expect(group.getAttribute('aria-label')).toBe('Compare view');
    expect(buttons.map(button => [button.type, button.textContent, button.getAttribute('aria-pressed')])).toEqual([
      ['button', 'Side by side', 'true'], ['button', 'Unified', 'false'],
    ]);
  });

  it('emits the activated option for the caller to store', async () => {
    const fixture = TestBed.createComponent(Host);
    await fixture.whenStable();
    const buttons = [...(fixture.nativeElement as HTMLElement).querySelectorAll('ds-segmented button')] as HTMLButtonElement[];

    buttons[1].click();
    await fixture.whenStable();
    expect(fixture.componentInstance.mode()).toBe('unified');
    expect(buttons.map(button => button.getAttribute('aria-pressed'))).toEqual(['false', 'true']);
  });

  it('follows a value changed by the caller', async () => {
    const fixture = TestBed.createComponent(Host);
    await fixture.whenStable();
    fixture.componentInstance.mode.set('unified');
    await fixture.whenStable();

    expect((fixture.nativeElement as HTMLElement).querySelector('[aria-pressed="true"]')?.textContent).toBe('Unified');
  });
});
