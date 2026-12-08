import { Service, signal } from '@angular/core';
import { ClientConfig } from './api/models/client-config';

/** Public client configuration the UI depends on; filled when the configuration is loaded at startup. */
@Service()
export class ClientConfigService {
  private readonly emails = signal(false);
  readonly invitationEmails = this.emails.asReadonly();

  private readonly zone = signal<string | undefined>(undefined);
  /** The training center's time zone (decision 0008); unknown until the configuration has loaded. */
  readonly timeZone = this.zone.asReadonly();

  apply(config: ClientConfig): void {
    this.emails.set(config.invitationEmails === true);
    this.zone.set(config.timeZone);
  }
}
