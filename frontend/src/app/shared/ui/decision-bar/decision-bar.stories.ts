import { moduleMetadata, type Meta, type StoryObj } from '@storybook/angular';
import { DecisionBar } from './decision-bar';

const meta: Meta = {
  title: 'Design system/Decision bar',
  decorators: [moduleMetadata({ imports: [DecisionBar] })],
  args: { counts: { approved: 5, changesRequested: 2, rejected: 1, pending: 4 }, loading: false },
  render: (args) => ({ props: args, template: `<ds-decision-bar [counts]="counts" [loading]="loading" />` }),
};

export default meta;
type Story = StoryObj;

export const Default: Story = { args: {} };
export const Loading: Story = { args: { loading: true } };
