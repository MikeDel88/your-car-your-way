import { HttpClient } from '@angular/common/http';
import { Service, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { ChatResponse } from '../models/chat';

@Service()
export class ChatService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = 'http://localhost:8080/chatbot/messages';

  sendMessage(conversationId: string, accountId: string, message: string): Observable<ChatResponse> {
    return this.http.post<ChatResponse>(this.apiUrl, { conversationId, accountId, message });
  }
}
