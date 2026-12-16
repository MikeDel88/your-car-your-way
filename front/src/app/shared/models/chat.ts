export interface ChatResponse {
  reply: string;
  escalation: string | null;
}

export interface ChatMessage {
  author: 'user' | 'bot';
  text: string;
}
