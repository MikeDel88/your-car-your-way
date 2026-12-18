import { httpResource } from '@angular/common/http';
import { Component, OnDestroy, OnInit, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { Logo } from '../../shared/components/logo/logo';
import { AgencyAuthService } from '../identity/agency-auth.service';
import { Chat } from './chat';
import { HandoffConversationSummary } from './handoff-conversation.model';
import { RealtimeChatService } from './realtime-chat.service';

const POLL_INTERVAL_MS = 5000;

@Component({
  selector: 'app-agency-dashboard',
  imports: [Logo, Chat],
  templateUrl: './agency-dashboard.html',
})
export class AgencyDashboard implements OnInit, OnDestroy {
  private readonly router = inject(Router);
  private readonly agencyAuthService = inject(AgencyAuthService);
  private readonly realtimeChatService = inject(RealtimeChatService);
  private pollHandle?: ReturnType<typeof setInterval>;

  protected readonly agencyName = this.agencyAuthService.getAgencyName() ?? '';
  protected readonly selectedConversationId = signal<string | null>(null);

  /**
   * Pas de notification push d'une nouvelle conversation en attente : rafraîchi par polling
   * REST, cf. limites assumées.
   */
  private readonly refreshTick = signal(0);
  protected readonly conversations = httpResource<HandoffConversationSummary[]>(
    () => {
      this.refreshTick();
      return 'http://localhost:8080/handoff/conversations';
    },
    { defaultValue: [] },
  );

  ngOnInit(): void {
    if (!this.agencyAuthService.isLoggedIn()) {
      this.router.navigate(['/agence']);
      return;
    }
    // Ouvre la connexion temps réel dès l'arrivée sur le tableau de bord : c'est cette connexion
    // STOMP active qui marque l'agence "en ligne" côté serveur (cf. ChatbotOrchestrationService),
    // pas l'authentification seule.
    this.realtimeChatService.connect(this.agencyAuthService.getToken() ?? '');
    this.pollHandle = setInterval(() => this.refreshTick.update((tick) => tick + 1), POLL_INTERVAL_MS);
  }

  ngOnDestroy(): void {
    clearInterval(this.pollHandle);
    this.realtimeChatService.disconnect();
  }

  protected select(conversationId: string): void {
    this.selectedConversationId.set(conversationId);
  }

  protected logout(): void {
    this.agencyAuthService.logout();
    this.router.navigate(['/agence']);
  }
}
