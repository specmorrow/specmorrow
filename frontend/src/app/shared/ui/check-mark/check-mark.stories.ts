import { moduleMetadata, type Meta, type StoryObj } from '@storybook/angular';
import { CheckMark } from './check-mark';

const meta: Meta = {
  title: 'Design system/Check mark',
  decorators: [moduleMetadata({ imports: [CheckMark] })],
  args: { size: 'md' },
  render: (args) => ({ props: args, template: `<ds-check-mark [size]="size" />` }),
};

export default meta;
type Story = StoryObj;

export const Default: Story = { args: {} };
export const Small: Story = { args: { size: 'sm' } };
