import { moduleMetadata, type Meta, type StoryObj } from '@storybook/angular';
import { Alert } from './alert';

const meta: Meta = {
  title: 'Design system/Alert',
  decorators: [moduleMetadata({ imports: [Alert] })],
  args: { tone: 'danger' },
  render: (args) => ({ props: args, template: `<ds-alert [tone]="tone">Something needs your attention.</ds-alert>` }),
};

export default meta;
type Story = StoryObj;

export const Danger: Story = { args: {} };
export const Warning: Story = { args: { tone: 'warning' } };
export const Success: Story = { args: { tone: 'success' } };
