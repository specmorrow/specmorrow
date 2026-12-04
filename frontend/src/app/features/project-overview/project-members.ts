import { Component, computed, effect, inject, input, signal, untracked } from '@angular/core';
import { AccountApi, Configuration, ProjectApi, type AccountDto, type ProjectMemberDto } from '@core/api/generated';
import { AuthenticationService } from '@core/auth/authentication';
import { Avatars } from '@shared/ui/avatars/avatars';
import { Badge } from '@shared/ui/badge/badge';
import { Alert } from '@shared/ui/alert/alert';
import { DsButton } from '@shared/ui/button/button';
import { DsInput } from '@shared/ui/text-field/text-field';
import { Panel } from '@shared/ui/panel/panel';
import { Loading } from '@shared/ui/spinner/loading';
import { Skeleton } from '@shared/ui/skeleton/skeleton';

interface MemberRow { subject: string; name: string; detail: string; owner: boolean; }

/** Admin-only membership manager; names come from the admin-only account list. */
@Component({
  selector: 'app-project-members',
  standalone: true,
  imports: [Avatars, Badge, DsButton, DsInput, Panel, Alert, Loading, Skeleton],
  templateUrl: './project-members.html',
  styleUrl: './project-members.css',
})
export class ProjectMembers {
  readonly projectRef = input.required<string>();

  protected readonly state = signal<'loading' | 'ready' | 'error'>('loading');
  protected readonly error = signal('');
  protected readonly busy = signal(false);
  protected readonly query = signal('');
  private readonly members = signal<ProjectMemberDto[]>([]);
  private readonly accounts = signal<AccountDto[]>([]);

  protected readonly rows = computed<MemberRow[]>(() => {
    const byId = new Map(this.accounts().map(account => [account.accountId, account]));
    return this.members().map(member => {
      const account = byId.get(member.subject);
      // A member without an account (e.g. deleted in Keycloak) falls back to its subject.
      return account
        ? { subject: member.subject, name: `${account.firstName} ${account.lastName}`.trim() || account.username, detail: account.email, owner: member.owner }
        : { subject: member.subject, name: member.subject, detail: 'No workspace account', owner: member.owner };
    });
  });
  protected readonly candidates = computed(() => {
    const query = this.query().trim().toLowerCase();
    if (!query) return [];
    const joined = new Set(this.members().map(member => member.subject));
    return this.accounts()
      .filter(account => account.enabled && !joined.has(account.accountId))
      .filter(account => `${account.firstName} ${account.lastName} ${account.username} ${account.email}`.toLowerCase().includes(query))
      .slice(0, 5);
  });

  private readonly auth = inject(AuthenticationService);
  private readonly config = new Configuration({ basePath: window.location.origin, accessToken: () => this.auth.user()?.access_token ?? '' });
  private readonly projectApi = new ProjectApi(this.config);
  private readonly accountApi = new AccountApi(this.config);

  constructor() {
    effect(() => { this.projectRef(); untracked(() => void this.load()); });
  }

  protected async load(): Promise<void> {
    this.state.set('loading'); this.error.set('');
    try {
      const [members, accounts] = await Promise.all([this.projectApi.listProjectMembers({ ref: this.projectRef() }), this.accountApi.listAccounts()]);
      this.members.set(members); this.accounts.set(accounts); this.state.set('ready');
    } catch {
      this.state.set('error');
    }
  }

  protected name(account: AccountDto): string { return `${account.firstName} ${account.lastName}`.trim() || account.username; }

  protected async add(account: AccountDto): Promise<void> {
    await this.mutate(async () => {
      const member = await this.projectApi.addProjectMember({ ref: this.projectRef(), addProjectMemberRequest: { subject: account.accountId } });
      this.members.update(rows => rows.some(row => row.subject === member.subject) ? rows : [...rows, member]);
      this.query.set('');
    }, `${this.name(account)} could not be added. Try again.`);
  }

  protected async remove(row: MemberRow): Promise<void> {
    await this.mutate(async () => {
      await this.projectApi.removeProjectMember({ ref: this.projectRef(), removeProjectMemberRequest: { subject: row.subject } });
      this.members.update(rows => rows.filter(member => member.subject !== row.subject));
    }, `${row.name} could not be removed. Try again.`);
  }

  private async mutate(action: () => Promise<void>, failure: string): Promise<void> {
    this.busy.set(true); this.error.set('');
    try { await action(); } catch { this.error.set(failure); } finally { this.busy.set(false); }
  }
}
