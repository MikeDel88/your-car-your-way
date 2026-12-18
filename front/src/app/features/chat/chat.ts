import { Component, Input, OnDestroy, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { Logo } from '../../shared/components/logo/logo';
import { AgencyAuthService } from '../identity/agency-auth.service';
import { AuthService } from '../identity/auth.service';
import { ChatAuthor, ChatMessage } from './chat.model';
import { ChatService } from './chat.service';
import { RealtimeChatService } from './realtime-chat.service';

const AUTHOR_LABELS: Record<ChatAuthor, string> = {
  user: 'Client',
  ai: 'Assistant IA',
  agency: 'Agence',
};

/**
 * Conserve l'identifiant de conversation du client entre deux rafraîchissements de page (sans
 * ça, `crypto.randomUUID()` en générait un nouveau à chaque chargement et le client perdait le
 * fil de son relais en direct, exactement comme l'agence avant la persistance côté serveur).
 */
const CONVERSATION_ID_KEY = 'chatConversationId';

@Component({
  selector: 'app-chat',
  imports: [ReactiveFormsModule, Logo],
  templateUrl: './chat.html',
})
export class Chat implements OnInit, OnDestroy {
  private readonly router = inject(Router);
  private readonly authService = inject(AuthService);
  private readonly agencyAuthService = inject(AgencyAuthService);
  private readonly chatService = inject(ChatService);
  private readonly realtimeChatService = inject(RealtimeChatService);
  private readonly formBuilder = new FormBuilder();

  /**
   * Qui regarde cet écran (le client ou l'agence) : détermine quels messages sont affichés
   * comme "les miens" (à droite), et quelle session (client/agence) pilote la connexion.
   */
  @Input() viewerRole: ChatAuthor = 'user';

  /** Fourni par le tableau de bord agence pour rouvrir une conversation existante ; généré côté client pour une nouvelle conversation. */
  @Input('conversationId') conversationIdInput?: string;

  private conversationId = '';

  protected readonly displayName = signal('');
  protected readonly messages = signal<ChatMessage[]>([]);
  protected readonly sending = signal(false);
  /** Vrai une fois la conversation basculée en relais direct (escalation "agency_live"). */
  protected readonly liveMode = signal(false);

  protected readonly form = this.formBuilder.group({
    message: ['', [Validators.required]],
  });

  ngOnInit(): void {
    if (this.viewerRole === 'agency') {
      this.conversationId = this.conversationIdInput ?? crypto.randomUUID();

      if (!this.agencyAuthService.isLoggedIn()) {
        this.router.navigate(['/agence']);
        return;
      }
      this.displayName.set(this.agencyAuthService.getAgencyName() ?? '');
      // Charge d'abord l'historique persisté (l'agence ouvre une conversation déjà entamée côté
      // client), puis ne s'abonne au flux temps réel qu'une fois l'historique posé, pour éviter
      // qu'un message reçu en direct n'arrive avant et soit ensuite écrasé par `set`.
      this.chatService.getHandoffHistory(this.conversationId).subscribe({
        next: (history) => this.messages.set(history),
        error: () => {},
        complete: () => this.connectRealtime(this.agencyAuthService.getToken() ?? ''),
      });
      return;
    }

    if (!this.authService.isLoggedIn()) {
      this.router.navigate(['/client']);
      return;
    }
    this.displayName.set(this.authService.getAccountName() ?? '');

    // Même conversation qu'avant un rafraîchissement, tant que le client ne s'est pas déconnecté
    // (cf. logout, qui efface cette clé) : généré une seule fois, puis réutilisé.
    this.conversationId = localStorage.getItem(CONVERSATION_ID_KEY) ?? crypto.randomUUID();
    localStorage.setItem(CONVERSATION_ID_KEY, this.conversationId);

    // Si cette conversation avait déjà basculé en relais direct avant le rafraîchissement, un
    // historique existe côté serveur (handoff_message) : le récupérer et reprendre le direct.
    // Sinon (404, jamais escaladée ou registre en mémoire perdu après un redémarrage backend),
    // on repart simplement sur un échange IA vide, comme avant ce correctif. L'historique de la
    // phase IA elle-même (avant escalade) n'est lui jamais persisté côté serveur (mémoire de
    // session Spring AI non exposée par une API) et reste donc perdu au rafraîchissement.
    this.chatService.getHandoffHistory(this.conversationId).subscribe({
      next: (history) => {
        this.messages.set(history);
        this.connectRealtime(this.authService.getToken() ?? '');
      },
      error: () => {},
    });
  }

  ngOnDestroy(): void {
    // Côté agence, la connexion est partagée et possédée par le tableau de bord (c'est elle qui
    // marque l'agence "en ligne") : fermer un panneau de conversation ne doit pas la couper.
    if (this.viewerRole !== 'agency') {
      this.realtimeChatService.disconnect();
    }
  }

  protected onSubmit(): void {
    if (this.form.invalid || this.sending()) {
      return;
    }

    const text = (this.form.controls.message.value ?? '').trim();
    if (!text) {
      return;
    }

    if (this.viewerRole === 'agency' || this.liveMode()) {
      this.realtimeChatService.sendMessage(this.conversationId, text);
      this.form.reset();
      return;
    }

    const accountId = this.authService.getAccountId();
    if (!accountId) {
      this.router.navigate(['/client']);
      return;
    }

    this.messages.update((current) => [...current, { author: 'user', text }]);
    this.form.reset();
    this.sending.set(true);

    this.chatService.sendMessage(this.conversationId, accountId, text).subscribe({
      next: (response) => {
        this.messages.update((current) => [
          ...current,
          { author: 'ai', text: response.reply, awaitingFeedback: true },
        ]);
        this.sending.set(false);
        if (response.escalation === 'agency_live') {
          this.connectRealtime(this.authService.getToken() ?? '');
        }
      },
      error: () => {
        this.messages.update((current) => [
          ...current,
          { author: 'ai', text: "Une erreur est survenue, veuillez réessayer." },
        ]);
        this.sending.set(false);
      },
    });
  }

  /** Réponse du client à "cette réponse répond-elle à votre question ?" affichée sous un message IA. */
  protected onFeedback(message: ChatMessage, answer: 'yes' | 'no'): void {
    message.awaitingFeedback = false;
    this.messages.update((current) => [...current]);

    if (answer === 'yes') {
      return;
    }

    const accountId = this.authService.getAccountId();
    if (!accountId) {
      this.router.navigate(['/client']);
      return;
    }

    this.chatService.sendEscalation(this.conversationId, accountId).subscribe({
      next: (response) => {
        this.messages.update((current) => [...current, { author: 'ai', text: response.reply }]);
        if (response.escalation === 'agency_live') {
          this.connectRealtime(this.authService.getToken() ?? '');
        }
      },
      error: () => {
        this.messages.update((current) => [
          ...current,
          { author: 'ai', text: "Une erreur est survenue, veuillez réessayer." },
        ]);
      },
    });
  }

  protected logout(): void {
    if (this.viewerRole === 'agency') {
      this.agencyAuthService.logout();
      this.router.navigate(['/agence']);
      return;
    }
    this.authService.logout();
    localStorage.removeItem(CONVERSATION_ID_KEY);
    this.router.navigate(['/client']);
  }

  protected authorLabel(author: ChatAuthor): string {
    return AUTHOR_LABELS[author];
  }

  protected isOwnMessage(author: ChatAuthor): boolean {
    return author === this.viewerRole;
  }

  private connectRealtime(token: string): void {
    this.realtimeChatService.connect(token).then(() => {
      this.realtimeChatService.subscribeToConversation(this.conversationId, (message) => {
        this.messages.update((current) => [...current, message]);
      });
      this.liveMode.set(true);
    });
  }
}
