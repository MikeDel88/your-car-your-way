export interface ChatResponse {
  reply: string;
  escalation: string | null;
}

export type ChatAuthor = 'user' | 'ai' | 'agency';

export interface ChatMessage {
  author: ChatAuthor;
  text: string;
}
