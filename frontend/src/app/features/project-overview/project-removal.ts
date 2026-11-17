import { Component, inject, input, output, signal } from '@angular/core';
import { Configuration, ProjectApi, type ProjectDto } from '@core/api/generated';
import { AuthenticationService } from '@core/auth/authentication';
import { Alert } from '@shared/ui/alert/alert';
import { DsButton } from '@shared/ui/button/button';
import { Dialog } from '@shared/ui/dialog/dialog';

/** Admin-only; the confirmation is the only path to the removal API. */
@Component({
  selector: 'app-project-removal',
  standalone: true,
  imports: [Alert, DsButton, Dialog],
  templateUrl: './project-removal.html',
  styleUrl: './project-removal.css',
})
export class ProjectRemoval {
  readonly project = input.required<ProjectDto>();
  readonly removed = output<string>();

  protected readonly confirming = signal(false);
  protected readonly removing = signal(false);
  protected readonly error = signal('');

  private readonly auth = inject(AuthenticationService);
  private readonly projectApi = new ProjectApi(new Configuration({ basePath: window.location.origin, accessToken: () => this.auth.user()?.access_token ?? '' }));
  // One key per confirmation, so a retry after a lost response replays instead of failing with 404.
  private idempotencyKey = '';

  protected open(): void {
    this.error.set('');
    this.idempotencyKey = crypto.randomUUID();
    this.confirming.set(true);
  }

  protected async remove(): Promise<void> {
    const ref = this.project().internalRef;
    this.removing.set(true);
    this.error.set('');
    try {
      await this.projectApi.deleteProject({ ref, idempotencyKey: this.idempotencyKey });
      this.confirming.set(false);
      this.removed.emit(ref);
    } catch {
      this.error.set('The project could not be removed. Check your access and try again.');
    } finally {
      this.removing.set(false);
    }
  }
}
