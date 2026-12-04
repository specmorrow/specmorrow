import { inject, provideAppInitializer } from '@angular/core';
import { bootstrapApplication } from '@angular/platform-browser';
import { App } from './app/app';
import { AuthenticationService } from '@core/auth/authentication';

bootstrapApplication(App, {
  providers: [provideAppInitializer(() => inject(AuthenticationService).initialize())],
})
  .catch((err) => console.error(err));
