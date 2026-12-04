import { moduleMetadata, type Meta, type StoryObj } from '@storybook/angular';
import { DsButton } from './button';

const meta: Meta = {
  title: 'Design system/Button',
  decorators: [moduleMetadata({ imports: [DsButton] })],
  args: { variant: 'primary', size: 'md' },
  render: (args) => ({ props: args, template: `<button dsButton [variant]="variant" [size]="size">Save</button>` }),
};

export default meta;
type Story = StoryObj;

export const Primary: Story = { args: {} };
export const Secondary: Story = { args: { variant: 'secondary' } };
export const Danger: Story = { args: { variant: 'danger' } };
export const Small: Story = { args: { size: 'sm' } };
