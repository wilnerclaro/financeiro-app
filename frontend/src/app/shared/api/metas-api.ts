import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { Meta, MetaRequest, MovimentoMetaRequest, PainelMetas } from './api.models';
import { parametros } from './parametros';

const BASE = '/api/metas';

@Injectable({ providedIn: 'root' })
export class MetasApi {
  private readonly http = inject(HttpClient);

  painel(ano: number, incluirInativas: boolean): Observable<PainelMetas> {
    return this.http.get<PainelMetas>(BASE, { params: parametros({ ano, incluirInativas }) });
  }

  buscar(id: string, ano: number): Observable<Meta> {
    return this.http.get<Meta>(`${BASE}/${id}`, { params: parametros({ ano }) });
  }

  criar(request: MetaRequest): Observable<Meta> {
    return this.http.post<Meta>(BASE, request);
  }

  atualizar(id: string, request: MetaRequest): Observable<Meta> {
    return this.http.put<Meta>(`${BASE}/${id}`, request);
  }

  pausar(id: string): Observable<void> {
    return this.http.delete<void>(`${BASE}/${id}`);
  }

  retomar(id: string): Observable<Meta> {
    return this.http.patch<Meta>(`${BASE}/${id}/ativar`, null);
  }

  registrarMovimento(
    id: string,
    ano: number,
    mes: number,
    request: MovimentoMetaRequest,
  ): Observable<Meta> {
    return this.http.put<Meta>(`${BASE}/${id}/movimentos/${ano}/${mes}`, request);
  }
}
