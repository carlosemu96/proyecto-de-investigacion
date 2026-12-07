import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable, of, throwError } from 'rxjs';
import { environment } from 'environments/environment';
import { Customer, MOCK_CUSTOMERS } from '../models/customer.model';
import { MOCK_VEHICLES, Vehicle } from '../models/vehicle.model';

/** Clientes propietarios de vehículos */
@Injectable({ providedIn: 'root' })
export class CustomerService {
  private apiUrl = `${environment.apiUrl}/customers`;

  constructor(private http: HttpClient) {}

  getAll(search = ''): Observable<Customer[]> {
    if (environment.useMockData) {
      const q = search.toLowerCase();
      return of(MOCK_CUSTOMERS.filter(c => !q || c.name.toLowerCase().includes(q)));
    }
    let params = new HttpParams();
    if (search) params = params.set('search', search);
    return this.http.get<Customer[]>(this.apiUrl, { params });
  }

  getById(id: string): Observable<Customer> {
    if (environment.useMockData) {
      const found = MOCK_CUSTOMERS.find(c => c.id === id);
      return found ? of(found) : throwError(() => ({ status: 404 }));
    }
    return this.http.get<Customer>(`${this.apiUrl}/${id}`);
  }

  getVehicles(id: string): Observable<Vehicle[]> {
    if (environment.useMockData) {
      return of(MOCK_VEHICLES.filter(v => v.ownerId === id));
    }
    return this.http.get<Vehicle[]>(`${this.apiUrl}/${id}/vehicles`);
  }

  create(customer: Partial<Customer>): Observable<Customer> {
    if (environment.useMockData) {
      const created = { ...customer, id: String(Date.now()) } as Customer;
      MOCK_CUSTOMERS.push(created);
      return of(created);
    }
    return this.http.post<Customer>(this.apiUrl, customer);
  }

  update(id: string, customer: Partial<Customer>): Observable<Customer> {
    if (environment.useMockData) {
      const index = MOCK_CUSTOMERS.findIndex(c => c.id === id);
      if (index >= 0) MOCK_CUSTOMERS[index] = { ...MOCK_CUSTOMERS[index], ...customer, id };
      return of(MOCK_CUSTOMERS[index]);
    }
    return this.http.put<Customer>(`${this.apiUrl}/${id}`, customer);
  }

  delete(id: string): Observable<void> {
    if (environment.useMockData) {
      const index = MOCK_CUSTOMERS.findIndex(c => c.id === id);
      if (index >= 0) MOCK_CUSTOMERS.splice(index, 1);
      return of(undefined);
    }
    return this.http.delete<void>(`${this.apiUrl}/${id}`);
  }
}
