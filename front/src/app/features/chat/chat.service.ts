import { HttpClient } from '@angular/common/http';
import { Service, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { ChatMessage, ChatResponse } from './chat.model';

@Service()
export class ChatService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = 'http://localhost:8080/chatbot/messages';
  private readonly escalationApiUrl = 'http://localhost:8080/chatbot/escalations';
  private readonly handoffApiUrl = 'http://localhost:8080/handoff/conversations';

  sendMessage(conversationId: string, accountId: string, message: string): Observable<ChatResponse> {
    return this.http.post<ChatResponse>(this.apiUrl, { conversationId, accountId, message });
  }

  /** Appelé quand le client répond "non" à "cette réponse répond-elle à votre question ?". */
  sendEscalation(conversationId: string, accountId: string): Observable<ChatResponse> {
    return this.http.post<ChatResponse>(this.escalationApiUrl, { conversationId, accountId });
  }

  /** Historique persisté des messages déjà échangés en relais direct pour cette conversation. */
  getHandoffHistory(conversationId: string): Observable<ChatMessage[]> {
    return this.http.get<ChatMessage[]>(`${this.handoffApiUrl}/${conversationId}/messages`);
  }
}
