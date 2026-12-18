export type ChatEscalation = 'agency_contact' | 'support_transfer' | 'agency_live' | null;

export interface ChatResponse {
  reply: string;
  escalation: ChatEscalation;
}

export type ChatAuthor = 'user' | 'ai' | 'agency';

export interface ChatMessage {
  author: ChatAuthor;
  text: string;
  /** Vrai sur le dernier message IA tant que le client n'a pas confirmé qu'il répond à sa question. */
  awaitingFeedback?: boolean;
}
