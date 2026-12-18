import { Service } from '@angular/core';
import { Client, IMessage } from '@stomp/stompjs';
import { ChatMessage } from './chat.model';

/**
 * Fine enveloppe autour de @stomp/stompjs pour la phase "relais en direct" d'une conversation
 * (après escalation = "agency_live"). Un seul client actif à la fois : pas d'abstraction
 * multi-topics générique, un seul usage dans l'app.
 *
 * Singleton racine partagé entre le tableau de bord agence (qui ouvre la connexion dès son
 * chargement — c'est elle qui marque l'agence "en ligne" côté serveur) et le composant Chat
 * (qui ne fait que s'abonner à une conversation sur cette même connexion) : `connect` est donc
 * idempotent, pour qu'ouvrir une conversation n'écrase pas une connexion déjà active.
 */
@Service()
export class RealtimeChatService {
  private client?: Client;

  connect(token: string): Promise<void> {
    if (this.client?.active) {
      return Promise.resolve();
    }
    return new Promise((resolve, reject) => {
      const client = new Client({
        brokerURL: 'ws://localhost:8080/ws',
        connectHeaders: { Authorization: `Bearer ${token}` },
        onConnect: () => resolve(),
        onStompError: (frame) => reject(new Error(frame.headers['message'] ?? 'STOMP error')),
      });
      client.activate();
      this.client = client;
    });
  }

  subscribeToConversation(conversationId: string, onMessage: (message: ChatMessage) => void): void {
    this.client?.subscribe(`/topic/handoff/${conversationId}`, (frame: IMessage) => {
      const payload = JSON.parse(frame.body) as { author: 'user' | 'agency'; text: string };
      onMessage({ author: payload.author, text: payload.text });
    });
  }

  sendMessage(conversationId: string, text: string): void {
    this.client?.publish({
      destination: `/app/handoff/${conversationId}/send`,
      body: JSON.stringify({ text }),
    });
  }

  disconnect(): void {
    this.client?.deactivate();
    this.client = undefined;
  }
}
