import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable, of } from 'rxjs';
import { environment } from 'environments/environment';
import { MOCK_MODEL_EVALUATION, ModelEvaluation, ModelEvaluationOptions } from '../models/model-evaluation.model';

/** Precisión del modelo predictivo medida con el historial (backtesting) */
@Injectable({ providedIn: 'root' })
export class ModelEvaluationService {
  private apiUrl = `${environment.apiUrl}/model-evaluation`;

  constructor(private http: HttpClient) {}

  evaluate(options: ModelEvaluationOptions = {}): Observable<ModelEvaluation> {
    if (environment.useMockData) {
      return of({ ...MOCK_MODEL_EVALUATION, riskThreshold: options.threshold ?? 'MEDIUM' });
    }
    let params = new HttpParams();
    Object.entries(options).forEach(([key, value]) => {
      if (value !== undefined && value !== null && value !== '') params = params.set(key, String(value));
    });
    return this.http.get<ModelEvaluation>(this.apiUrl, { params });
  }
}
