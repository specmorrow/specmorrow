import { moduleMetadata, type Meta, type StoryObj } from '@storybook/angular';
import { Tabs } from './tabs';

const meta: Meta = {
  title: 'Design system/Tabs',
  decorators: [moduleMetadata({ imports: [Tabs] })],
  args: { label: 'Views', selected: 'specs', tabs: [{ id: 'specs', label: 'Specs', count: 12 }, { id: 'changes', label: 'Changes', count: 3 }] },
  render: (args) => ({ props: args, template: `<ds-tabs [label]="label" [tabs]="tabs" [(selected)]="selected" />` }),
};

export default meta;
type Story = StoryObj;

export const Default: Story = { args: {} };
