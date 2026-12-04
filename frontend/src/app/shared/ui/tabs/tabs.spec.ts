import { TestBed } from '@angular/core/testing';
import { Tabs } from './tabs';

describe('Tabs', () => {
  it('selects by click, arrow keys with wrap, and Home/End with roving tabindex', async () => {
    const fixture = TestBed.createComponent(Tabs);
    fixture.componentRef.setInput('label', 'Sections');
    fixture.componentRef.setInput('tabs', [{ id: 'one', label: 'One' }, { id: 'two', label: 'Two' }, { id: 'three', label: 'Three' }]);
    fixture.componentRef.setInput('selected', 'one');
    const changes: string[] = [];
    fixture.componentInstance.selected.subscribe(id => changes.push(id));
    await fixture.whenStable();

    const host = fixture.nativeElement as HTMLElement;
    const tabs = () => [...host.querySelectorAll<HTMLButtonElement>('[role="tab"]')];
    const state = () => tabs().map(tab => `${tab.id}:${tab.getAttribute('aria-selected')}:${tab.tabIndex}`);
    const press = async (key: string) => {
      (document.activeElement as HTMLElement).dispatchEvent(new KeyboardEvent('keydown', { key, bubbles: true, cancelable: true }));
      await fixture.whenStable();
    };

    expect(host.querySelector('[role="tablist"]')?.getAttribute('aria-label')).toBe('Sections');
    expect(tabs()[1].getAttribute('aria-controls')).toBe('panel-two');
    expect(state()).toEqual(['tab-one:true:0', 'tab-two:false:-1', 'tab-three:false:-1']);

    tabs()[1].click();
    await fixture.whenStable();
    expect(state()).toEqual(['tab-one:false:-1', 'tab-two:true:0', 'tab-three:false:-1']);

    tabs()[1].focus();
    await press('ArrowRight');
    expect(document.activeElement?.id).toBe('tab-three');
    await press('ArrowRight');
    expect(document.activeElement?.id).toBe('tab-one');
    await press('ArrowLeft');
    expect(document.activeElement?.id).toBe('tab-three');
    await press('Home');
    expect(document.activeElement?.id).toBe('tab-one');
    await press('End');
    expect(document.activeElement?.id).toBe('tab-three');
    await press('a');
    expect(state()).toEqual(['tab-one:false:-1', 'tab-two:false:-1', 'tab-three:true:0']);
    expect(changes).toEqual(['two', 'three', 'one', 'three', 'one', 'three']);
  });

  it('shows a decorative icon and a count beside the label', async () => {
    const fixture = TestBed.createComponent(Tabs);
    fixture.componentRef.setInput('label', 'Browse');
    fixture.componentRef.setInput('tabs', [{ id: 'specs', label: 'Specs', icon: 'specs', count: 103 }, { id: 'changes', label: 'Changes', icon: 'changes', count: 0 }]);
    fixture.componentRef.setInput('selected', 'specs');
    await fixture.whenStable();
    const [specs, changes] = [...(fixture.nativeElement as HTMLElement).querySelectorAll<HTMLButtonElement>('[role="tab"]')];

    expect(specs.querySelector('ds-icon')?.getAttribute('aria-hidden')).toBe('true');
    expect(specs.textContent?.replace(/\s+/g, ' ').trim()).toBe('Specs 103');
    expect(changes.querySelector('.count')?.textContent).toBe('0');
  });
});
