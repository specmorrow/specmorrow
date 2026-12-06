import { Component, inject } from '@angular/core';
import { LandingPage } from '@features/landing-page/landing-page';
import { WorkspacePage } from './shell/workspace-page/workspace-page';
import { AuthenticationService } from '@core/auth/authentication';
import { Spinner } from '@shared/ui/spinner/spinner';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [LandingPage, WorkspacePage, Spinner],
  templateUrl: './app.html',
  styleUrl: './app.css',
})
export class App {
  protected readonly auth = inject(AuthenticationService);}
