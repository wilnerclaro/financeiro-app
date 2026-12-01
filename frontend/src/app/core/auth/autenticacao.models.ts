export interface UsuarioResponse {
  id: string;
  nome: string;
  email: string;
  emailConfirmado: boolean;
}

export interface LoginRequest {
  email: string;
  senha: string;
}

export interface TokenResponse {
  accessToken: string;
  refreshToken: string;
  tipo: 'Bearer';
  expiraEm: number;
  usuario: UsuarioResponse;
}

export interface CadastroRequest {
  nome: string;
  email: string;
  senha: string;
}

export interface ConfiguracaoDeAcesso {
  googleClientId: string | null;
}
