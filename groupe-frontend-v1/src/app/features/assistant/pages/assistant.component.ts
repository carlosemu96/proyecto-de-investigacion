import { AfterViewChecked, Component, ElementRef, OnDestroy, OnInit, ViewChild } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Subject } from 'rxjs';
import { takeUntil } from 'rxjs/operators';
import { MatCardModule } from '@angular/material/card';
import { MatIconModule } from '@angular/material/icon';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatChipsModule } from '@angular/material/chips';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatTooltipModule } from '@angular/material/tooltip';

import { AssistantService } from '../../../core/services/assistant.service';
import { AiStatus, ChatMessage } from '../../../core/models/assistant.model';
import { apiErrorMessage } from '../../../shared/utils/api-error';

/** Segmento de texto con formato simple (negrita) para mostrar respuestas sin usar innerHTML */
interface TextSegment {
  text: string;
  bold: boolean;
}

interface RenderedLine {
  bullet: boolean;
  segments: TextSegment[];
}

const STORAGE_KEY = 'grupone.assistant.history';

@Component({
  selector: 'app-assistant',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    MatCardModule,
    MatIconModule,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    MatChipsModule,
    MatProgressBarModule,
    MatTooltipModule
  ],
  template: `
    <div class="space-y-6">

      <div class="flex justify-between items-center">
        <div>
          <h1 class="text-2xl font-bold text-gray-900">Asistente IA</h1>
          <p class="text-gray-600">Consulte en lenguaje natural sobre la flota, los indicadores y las predicciones de mantenimiento</p>
        </div>
        <div class="flex items-center gap-2">
          <span class="text-xs px-2 py-1 rounded-full"
                [ngClass]="status?.configured ? 'bg-green-100 text-green-800' : 'bg-yellow-100 text-yellow-800'">
            {{ status?.configured ? 'Conectado · ' + status?.model : 'No configurado' }}
          </span>
          <button mat-stroked-button (click)="clear()" [disabled]="sending || !messages.length">
            <mat-icon>delete_sweep</mat-icon> Nueva conversación
          </button>
        </div>
      </div>

      <mat-card *ngIf="status && !status.configured">
        <mat-card-content class="p-4 flex gap-3 items-start">
          <mat-icon class="text-yellow-600">info</mat-icon>
          <div class="text-sm text-gray-700">
            El asistente necesita una clave de la API de OpenAI. El administrador debe definir la variable
            <code class="bg-gray-100 px-1 rounded">OPENAI_API_KEY</code> en el archivo <code class="bg-gray-100 px-1 rounded">.env</code>
            junto al <code class="bg-gray-100 px-1 rounded">docker-compose.yml</code> y reiniciar el servicio <code class="bg-gray-100 px-1 rounded">grupone-api</code>.
          </div>
        </mat-card-content>
      </mat-card>

      <mat-card class="flex flex-col" style="height: calc(100vh - 290px); min-height: 420px;">
        <mat-progress-bar *ngIf="sending" mode="indeterminate"></mat-progress-bar>

        <div #scrollArea class="flex-1 overflow-y-auto p-4 space-y-4 bg-gray-50">

          <div *ngIf="!messages.length" class="flex flex-col items-center justify-center h-full text-center text-gray-500">
            <mat-icon class="text-purple-500 mb-2" style="font-size: 48px; width: 48px; height: 48px;">smart_toy</mat-icon>
            <p class="font-medium text-gray-700">¿En qué puedo ayudarle hoy?</p>
            <p class="text-sm mb-4">Las respuestas usan los datos actuales del panel: indicadores, predicciones, alertas e inventario.</p>
            <div class="flex flex-wrap gap-2 justify-center max-w-2xl">
              <button *ngFor="let s of suggestions" mat-stroked-button class="!text-xs" (click)="send(s)">{{ s }}</button>
            </div>
          </div>

          <div *ngFor="let m of messages" class="flex" [ngClass]="m.role === 'user' ? 'justify-end' : 'justify-start'">
            <div class="flex gap-2 max-w-3xl" [ngClass]="m.role === 'user' ? 'flex-row-reverse' : ''">
              <div class="w-8 h-8 rounded-full flex items-center justify-center flex-shrink-0"
                   [ngClass]="m.role === 'user' ? 'bg-primary-600 text-white' : 'bg-purple-100 text-purple-700'">
                <mat-icon style="font-size: 18px; width: 18px; height: 18px;">{{ m.role === 'user' ? 'person' : 'smart_toy' }}</mat-icon>
              </div>
              <div class="rounded-lg px-4 py-2 text-sm shadow-sm"
                   [ngClass]="m.role === 'user' ? 'bg-primary-600 text-white' : 'bg-white text-gray-800 border border-gray-200'">
                <ng-container *ngFor="let line of render(m.content)">
                  <div [ngClass]="line.bullet ? 'pl-4 relative' : ''" class="min-h-[0.75rem]">
                    <span *ngIf="line.bullet" class="absolute left-0">•</span>
                    <ng-container *ngFor="let seg of line.segments">
                      <strong *ngIf="seg.bold">{{ seg.text }}</strong>
                      <span *ngIf="!seg.bold">{{ seg.text }}</span>
                    </ng-container>
                  </div>
                </ng-container>
              </div>
            </div>
          </div>

          <div *ngIf="sending" class="flex justify-start">
            <div class="bg-white border border-gray-200 rounded-lg px-4 py-2 text-sm text-gray-500 italic">El asistente está escribiendo…</div>
          </div>
        </div>

        <div class="border-t border-gray-200 p-3 bg-white">
          <div class="flex gap-2 items-end">
            <mat-form-field class="flex-1" subscriptSizing="dynamic">
              <mat-label>Escriba su pregunta</mat-label>
              <textarea matInput rows="2" [(ngModel)]="draft" maxlength="4000"
                        (keydown.enter)="onEnter($event)"
                        placeholder="Ej.: ¿Qué vehículos debo priorizar esta semana?"></textarea>
            </mat-form-field>
            <button mat-raised-button color="primary" class="!h-12" (click)="send()" [disabled]="sending || !draft.trim()"
                    matTooltip="Enviar (Enter). Use Shift+Enter para un salto de línea">
              <mat-icon>send</mat-icon> Enviar
            </button>
          </div>
          <p class="text-xs text-gray-400 mt-1">
            Las respuestas son recomendaciones generadas por IA; la decisión final corresponde al personal técnico.
          </p>
        </div>
      </mat-card>
    </div>
  `
})
export class AssistantComponent implements OnInit, AfterViewChecked, OnDestroy {
  @ViewChild('scrollArea') scrollArea?: ElementRef<HTMLDivElement>;

  status: AiStatus | null = null;
  messages: ChatMessage[] = [];
  draft = '';
  sending = false;

  suggestions = [
    '¿Qué vehículos tienen mayor riesgo de falla y por qué?',
    '¿Qué mantenimientos debo programar en los próximos 7 días?',
    'Explica la disponibilidad, el MTBF y el MTTR actuales de la flota',
    '¿Qué repuestos debo reponer primero?',
    'Resume las alertas abiertas por prioridad'
  ];

  private shouldScroll = false;
  private destroy$ = new Subject<void>();

  constructor(private assistantService: AssistantService) {}

  ngOnInit(): void {
    this.messages = this.loadHistory();
    this.shouldScroll = true;
    this.assistantService.status()
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: s => this.status = s,
        error: () => this.status = { configured: false, model: '' }
      });
  }

  ngAfterViewChecked(): void {
    if (this.shouldScroll && this.scrollArea) {
      const el = this.scrollArea.nativeElement;
      el.scrollTop = el.scrollHeight;
      this.shouldScroll = false;
    }
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  onEnter(event: Event): void {
    const keyboard = event as KeyboardEvent;
    if (!keyboard.shiftKey) {
      keyboard.preventDefault();
      this.send();
    }
  }

  send(text?: string): void {
    const content = (text ?? this.draft).trim();
    if (!content || this.sending) return;

    this.messages = [...this.messages, { role: 'user', content }];
    this.draft = '';
    this.sending = true;
    this.shouldScroll = true;
    this.saveHistory();

    this.assistantService.chat(this.messages.slice(-12))
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: response => {
          this.messages = [...this.messages, { role: 'assistant', content: response.reply }];
          if (this.status && !response.configured) this.status = { ...this.status, configured: false };
          this.finish();
        },
        error: err => {
          this.messages = [...this.messages, {
            role: 'assistant',
            content: '⚠ ' + apiErrorMessage(err, 'No fue posible obtener respuesta del asistente.')
          }];
          this.finish();
        }
      });
  }

  clear(): void {
    this.messages = [];
    this.saveHistory();
  }

  /** Convierte un texto con **negritas** y viñetas (- o *) en líneas renderizables de forma segura */
  render(content: string): RenderedLine[] {
    return content.split('\n').map(raw => {
      const bulletMatch = /^\s*(?:[-*•]|\d+\.)\s+/.exec(raw);
      const text = bulletMatch && !/^\s*\d+\./.test(raw) ? raw.slice(bulletMatch[0].length) : raw.replace(/^#+\s*/, '');
      const segments = text.split('**').map((part, i) => ({ text: part, bold: i % 2 === 1 }))
        .filter(seg => seg.text.length > 0);
      return { bullet: !!bulletMatch && !/^\s*\d+\./.test(raw), segments };
    });
  }

  private finish(): void {
    this.sending = false;
    this.shouldScroll = true;
    this.saveHistory();
  }

  private loadHistory(): ChatMessage[] {
    try {
      const raw = sessionStorage.getItem(STORAGE_KEY);
      const parsed = raw ? JSON.parse(raw) as ChatMessage[] : [];
      return Array.isArray(parsed) ? parsed : [];
    } catch {
      return [];
    }
  }

  private saveHistory(): void {
    try {
      sessionStorage.setItem(STORAGE_KEY, JSON.stringify(this.messages.slice(-30)));
    } catch {
      // almacenamiento no disponible: la conversación solo vive en memoria
    }
  }
}
