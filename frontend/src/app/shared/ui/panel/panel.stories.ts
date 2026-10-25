import { moduleMetadata, type Meta, type StoryObj } from '@storybook/angular';
import { Panel } from './panel';

const meta: Meta = {
  title: 'Design system/Panel',
  decorators: [moduleMetadata({ imports: [Panel] })],
  args: { loading: false, skeletonLines: 3 },
  render: (args) => ({ props: args, template: `<ds-panel [loading]="loading" [skeletonLines]="skeletonLines"><p>Panel content</p></ds-panel>` }),
};

export default meta;
type Story = StoryObj;

export const Default: Story = { args: {} };
export const Loading: Story = { args: { loading: true } };
