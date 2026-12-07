import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, of } from 'rxjs';
import { delay } from 'rxjs/operators';
import { environment } from 'environments/environment';
import { AiStatus, ChatMessage, ChatResponse } from '../models/assistant.model';

/** Asistente de IA (ChatGPT) con contexto de los datos de la flota */
@Injectable({ providedIn: 'root' })
export class AssistantService {
  private apiUrl = `${environment.apiUrl}/ai`;

  constructor(private http: HttpClient) {}

  status(): Observable<AiStatus> {
    if (environment.useMockData) return of({ configured: false, model: 'modo demo' });
    return this.http.get<AiStatus>(`${this.apiUrl}/status`);
  }

  chat(messages: ChatMessage[]): Observable<ChatResponse> {
    if (environment.useMockData) {
      return of({
        reply: 'Estoy en **modo demostración**. Con el backend real y la variable OPENAI_API_KEY configurada, ' +
          'responderé usando los datos actuales de la flota: indicadores, predicciones, alertas y repuestos.',
        model: 'modo demo',
        configured: false
      }).pipe(delay(600));
    }
    return this.http.post<ChatResponse>(`${this.apiUrl}/chat`, { messages });
  }
}
