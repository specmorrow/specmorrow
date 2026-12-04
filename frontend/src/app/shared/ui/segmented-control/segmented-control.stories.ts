import { moduleMetadata, type Meta, type StoryObj } from '@storybook/angular';
import { SegmentedControl } from './segmented-control';

const meta: Meta = {
  title: 'Design system/Segmented control',
  decorators: [moduleMetadata({ imports: [SegmentedControl] })],
  args: { label: 'View', value: 'split', options: [{ value: 'split', label: 'Split' }, { value: 'unified', label: 'Unified' }] },
  render: (args) => ({ props: args, template: `<ds-segmented [label]="label" [options]="options" [(value)]="value" />` }),
};

export default meta;
type Story = StoryObj;

export const Default: Story = { args: {} };
