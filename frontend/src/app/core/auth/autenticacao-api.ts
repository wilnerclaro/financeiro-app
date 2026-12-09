import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  CadastroRequest,
  ConfiguracaoDeAcesso,
  LoginRequest,
  TokenResponse,
} from './autenticacao.models';

const BASE = '/api/auth';

export const ROTAS_DA_API_SEM_TOKEN = [
  `${BASE}/login`,
  `${BASE}/cadastro`,
  `${BASE}/refresh`,
  `${BASE}/sair`,
  `${BASE}/google`,
  `${BASE}/configuracao`,
  `${BASE}/esqueci-senha`,
  `${BASE}/redefinir-senha`,
  `${BASE}/confirmar-email`,
];

@Injectable({ providedIn: 'root' })
export class AutenticacaoApi {
  private readonly http = inject(HttpClient);

  login(request: LoginRequest): Observable<TokenResponse> {
    return this.http.post<TokenResponse>(`${BASE}/login`, request);
  }

  cadastrar(request: CadastroRequest): Observable<TokenResponse> {
    return this.http.post<TokenResponse>(`${BASE}/cadastro`, request);
  }

  entrarComGoogle(idToken: string): Observable<TokenResponse> {
    return this.http.post<TokenResponse>(`${BASE}/google`, { idToken });
  }

  configuracao(): Observable<ConfiguracaoDeAcesso> {
    return this.http.get<ConfiguracaoDeAcesso>(`${BASE}/configuracao`);
  }

  renovar(refreshToken: string): Observable<TokenResponse> {
    return this.http.post<TokenResponse>(`${BASE}/refresh`, { refreshToken });
  }

  sair(refreshToken: string): Observable<void> {
    return this.http.post<void>(`${BASE}/sair`, { refreshToken });
  }

  esqueciSenha(email: string): Observable<void> {
    return this.http.post<void>(`${BASE}/esqueci-senha`, { email });
  }

  redefinirSenha(token: string, senha: string): Observable<void> {
    return this.http.post<void>(`${BASE}/redefinir-senha`, { token, senha });
  }

  confirmarEmail(token: string): Observable<void> {
    return this.http.post<void>(`${BASE}/confirmar-email`, { token });
  }

  reenviarConfirmacao(): Observable<void> {
    return this.http.post<void>(`${BASE}/reenviar-confirmacao`, null);
  }
}
