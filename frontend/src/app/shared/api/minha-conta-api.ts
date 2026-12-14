import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

const BASE = '/api/minha-conta';

@Injectable({ providedIn: 'root' })
export class MinhaContaApi {
  private readonly http = inject(HttpClient);

  baixarDados(): Observable<Blob> {
    return this.http.get(`${BASE}/dados`, { responseType: 'blob' });
  }

  excluir(email: string): Observable<void> {
    return this.http.delete<void>(BASE, { body: { email } });
  }
}
