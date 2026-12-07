/** Mensaje de la conversación con el asistente de IA */
export interface ChatMessage {
  role: 'user' | 'assistant';
  content: string;
}

export interface ChatResponse {
  reply: string;
  model: string;
  /** false cuando el servidor no tiene configurada la clave de OpenAI */
  configured: boolean;
}

export interface AiStatus {
  configured: boolean;
  model: string;
}
