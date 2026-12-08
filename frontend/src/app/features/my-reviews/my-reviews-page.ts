import { Component, computed, inject, OnDestroy, OnInit, output, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { Configuration, ResponseError, ReviewApi, type ReviewMentionDto } from '@core/api/generated';
import { AuthenticationService } from '@core/auth/authentication';
import { Alert } from '@shared/ui/alert/alert';
import { Badge } from '@shared/ui/badge/badge';
import { Avatars } from '@shared/ui/avatars/avatars';
import { DsButton } from '@shared/ui/button/button';
import { Icon } from '@shared/ui/icon/icon';
import { Panel } from '@shared/ui/panel/panel';
import { Loading } from '@shared/ui/spinner/loading';
import { Tabs, type Tab } from '@shared/ui/tabs/tabs';
import { DsInput } from '@shared/ui/text-field/text-field';

/** The project URL that opens a requirement's spec without a discussion. */
export function specLink(mention: ReviewMentionDto): string {
  return projectLink(mention, {});
}

type Filter = 'ALL' | ReviewMentionDto['reason'];
type StatusFilter = 'ALL' | ReviewMentionDto['threadStatus'];
const FILTERS: readonly { id: Filter; label: string; icon: Tab['icon'] }[] = [
  { id: 'ALL', label: 'All activity', icon: 'specs' }, { id: 'OWN_REQUEST', label: 'Requested by me', icon: 'person' },
  { id: 'MY_CHANGE', label: 'On my changes', icon: 'changes' }, { id: 'MENTION', label: 'Mentions', icon: 'mention' },
  { id: 'REQUESTER', label: 'On my behalf', icon: 'people' },
];

/** The project URL that opens a mention's discussion with the message marked (SP-RV-0016). */
export function mentionLink(mention: ReviewMentionDto): string {
  // Requests opened before message references existed open on their thread alone.
  return projectLink(mention, mention.message ? { thread: mention.thread, message: mention.message } : { thread: mention.thread });
}

function projectLink(mention: ReviewMentionDto, target: Record<string, string>): string {
  const params = new URLSearchParams({ spec: mention.path, requirement: mention.requirement, ...target });
  if (mention.pullRequest != null) {
    params.set('pr', String(mention.pullRequest)); params.set('head', mention.commitSha); params.set('repository', String(mention.sourceRepository));
  }
  const section = mention.changePath.startsWith('specs/') ? '' : '/changes';
  return `/projects/${encodeURIComponent(mention.projectRef)}${section}?${params}`;
}

/** My reviews: the signed-in person's change requests and mentions, as a filterable list beside the selected entry (SP-RV-0015, SP-RV-0016, SP-RV-0054, SP-RV-0056). */
@Component({
  selector: 'app-my-reviews-page',
  standalone: true,
  imports: [DatePipe, Alert, Avatars, Badge, DsButton, DsInput, Icon, Panel, Loading, Tabs],
  templateUrl: './my-reviews-page.html',
  styleUrl: './my-reviews-page.css',
})
export class MyReviewsPage implements OnInit, OnDestroy {
  // shortcut: tabs, status, search and sort work on the loaded page only; move them into the API if inboxes outgrow one page.
  static readonly PAGE_SIZE = 100;
  /** Opens a mention's discussion inside the workspace. */
  readonly navigate = output<string>();

  protected readonly state = signal<'loading' | 'ready' | 'error' | 'session'>('loading');
  protected readonly mentions = signal<ReviewMentionDto[]>([]);
  protected readonly page = signal(0);
  protected readonly hasNext = signal(false);
  protected readonly total = signal(0);
  protected readonly pages = computed(() => Math.max(1, Math.ceil(this.total() / MyReviewsPage.PAGE_SIZE)));
  protected readonly statusLabels: Readonly<Record<string, string>> = { OPEN: 'Open', ADDRESSED: 'Addressed', RESOLVED: 'Resolved' };
  protected readonly statusTones: Readonly<Record<string, 'modified' | 'neutral' | 'added'>> = { OPEN: 'modified', ADDRESSED: 'neutral', RESOLVED: 'added' };
  protected readonly link = mentionLink;
  protected readonly specLink = specLink;
  protected readonly filter = signal<Filter>('ALL');
  protected readonly status = signal<StatusFilter>('ALL');
  protected readonly query = signal('');
  protected readonly oldestFirst = signal(false);
  protected readonly selected = signal<ReviewMentionDto | null>(null);
  protected readonly tabs = computed<Tab[]>(() => FILTERS.map(item => ({ ...item,
    count: this.mentions().filter(mention => item.id === 'ALL' || mention.reason === item.id).length })));
  protected readonly visible = computed(() => {
    const words = this.query().trim().toLowerCase();
    const shown = this.mentions().filter(mention => (this.filter() === 'ALL' || mention.reason === this.filter())
      && (this.status() === 'ALL' || mention.threadStatus === this.status())
      && (!words || [mention.requirement, mention.projectName, mention.changePath, mention.path, mention.excerpt].some(field => field.toLowerCase().includes(words))));
    return this.oldestFirst() ? [...shown].reverse() : shown;
  });
  /** Visible entries grouped by the local day they were written, in list order. */
  protected readonly groups = computed(() => {
    const groups: { label: string; entries: ReviewMentionDto[] }[] = [];
    for (const mention of this.visible()) {
      const label = this.day(mention.createdAt);
      if (groups.at(-1)?.label !== label) groups.push({ label, entries: [] });
      groups.at(-1)!.entries.push(mention);
    }
    return groups;
  });
  /** The chosen entry while it is visible, otherwise the first visible one. */
  protected readonly current = computed(() => {
    const chosen = this.selected();
    return chosen && this.visible().includes(chosen) ? chosen : this.visible()[0] ?? null;
  });
  private readonly auth = inject(AuthenticationService);
  private readonly api = new ReviewApi(new Configuration({ basePath: window.location.origin, accessToken: () => this.auth.user()?.access_token ?? '' }));
  private generation = 0;

  ngOnInit(): void {
    void this.load(0);
  }

  ngOnDestroy(): void {
    this.generation++;
  }

  /** A newer load, leaving the page or another session makes an older answer obsolete. */
  protected async load(page: number): Promise<void> {
    const generation = ++this.generation, subject = this.auth.user()?.profile.sub;
    this.state.set('loading');
    try {
      const response = await this.api.listMyReviewMentionsRaw({ page, size: MyReviewsPage.PAGE_SIZE });
      const mentions = await response.value();
      if (generation !== this.generation || subject !== this.auth.user()?.profile.sub) return;
      this.mentions.set(mentions); this.page.set(page);
      this.hasNext.set(response.raw.headers.get('X-Has-Next-Page') === 'true');
      this.total.set(Number(response.raw.headers.get('X-Total-Count') ?? mentions.length));
      this.state.set('ready');
    } catch (error) {
      if (generation !== this.generation) return;
      this.state.set(error instanceof ResponseError && error.response.status === 401 ? 'session' : 'error');
    }
  }

  protected open(event: MouseEvent, url: string): void {
    // Modified clicks keep the browser's own new-tab behaviour.
    if (event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return;
    event.preventDefault();
    this.navigate.emit(url);
  }

  protected signIn(): void { void this.auth.signIn(); }

  protected selectFilter(id: string): void { this.filter.set(id as Filter); }

  protected kind(mention: ReviewMentionDto): string { return mention.threadKind === 'DISCUSSION' ? 'discussion' : 'change request'; }

  /** What happened, from the signed-in person's point of view. */
  protected summary(mention: ReviewMentionDto): string {
    if (mention.reason === 'OWN_REQUEST') return 'You requested a change';
    const what = { REQUESTER: 'requested a change on your behalf', MY_CHANGE: 'requested a change on your change', MENTION: 'mentioned you' }[mention.reason];
    return `${mention.author.displayName} ${what}`;
  }

  private day(date: Date): string {
    const start = (value: Date) => new Date(value.getFullYear(), value.getMonth(), value.getDate()).getTime();
    const days = Math.round((start(new Date()) - start(date)) / 86_400_000);
    return days === 0 ? 'Today' : days === 1 ? 'Yesterday' : date.toLocaleDateString(undefined, { day: 'numeric', month: 'long', year: 'numeric' });
  }

  protected isBaseline(mention: ReviewMentionDto): boolean { return mention.changePath.startsWith('specs/'); }

  /** The change name, with its PR when it came from one. */
  protected source(mention: ReviewMentionDto): string {
    const change = mention.changePath.split('/').pop() ?? mention.changePath;
    return mention.pullRequest != null ? `${change} · PR #${mention.pullRequest}` : change;
  }

  /** The capability between `specs/` and `/spec.md`, e.g. "clm/claim". */
  protected spec(mention: ReviewMentionDto): string {
    return /(?:^|\/)specs\/(.+)\/spec\.md$/.exec(mention.path)?.[1] ?? mention.path;
  }

  /** The stable ID of a "`SP-C-0011` Title" heading, if it has one. */
  protected requirementId(requirement: string): string | null { return /^`([^`]+)`/.exec(requirement)?.[1] ?? null; }

  protected requirementTitle(requirement: string): string { return requirement.replace(/^`[^`]+`\s*/, ''); }
}
