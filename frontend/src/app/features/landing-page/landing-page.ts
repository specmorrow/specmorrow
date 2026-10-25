import { Component, inject } from '@angular/core';
import { AuthenticationService } from '@core/auth/authentication';
import { Badge } from '@shared/ui/badge/badge';
import { DsButton } from '@shared/ui/button/button';
import { Panel } from '@shared/ui/panel/panel';
import { Avatars } from '@shared/ui/avatars/avatars';

@Component({
  selector: 'app-landing-page',
  standalone: true,
  imports: [Badge, DsButton, Panel, Avatars],
  templateUrl: './landing-page.html',
  styleUrl: './landing-page.css',
})
export class LandingPage {
  protected readonly auth = inject(AuthenticationService);
}
