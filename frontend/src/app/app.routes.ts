import { Routes } from '@angular/router';
import { autenticadoGuard, visitanteGuard } from './core/auth/autenticacao.guards';
import { abrirImportacaoGuard } from './features/importar/state/importacao-de-extrato';

export const routes: Routes = [
  {
    path: 'login',
    canActivate: [visitanteGuard],
    loadComponent: () =>
      import('./features/autenticacao/pages/acesso/acesso').then((m) => m.Acesso),
    data: { modo: 'entrar' },
    title: 'Entrar · financeiro',
  },
  {
    path: 'criar-conta',
    canActivate: [visitanteGuard],
    loadComponent: () =>
      import('./features/autenticacao/pages/acesso/acesso').then((m) => m.Acesso),
    data: { modo: 'criar' },
    title: 'Criar conta · financeiro',
  },
  {
    path: 'esqueci-senha',
    canActivate: [visitanteGuard],
    loadComponent: () =>
      import('./features/autenticacao/pages/esqueci-senha/esqueci-senha').then(
        (m) => m.EsqueciSenha,
      ),
    title: 'Esqueci minha senha · financeiro',
  },
  {
    path: 'redefinir-senha',
    loadComponent: () =>
      import('./features/autenticacao/pages/redefinir-senha/redefinir-senha').then(
        (m) => m.RedefinirSenha,
      ),
    title: 'Criar nova senha · financeiro',
  },
  {
    path: 'confirmar-email',
    loadComponent: () =>
      import('./features/autenticacao/pages/confirmar-email/confirmar-email').then(
        (m) => m.ConfirmarEmail,
      ),
    title: 'Confirmar e-mail · financeiro',
  },
  {
    path: 'privacidade',
    loadComponent: () =>
      import('./features/legal/pages/privacidade/privacidade').then((m) => m.Privacidade),
    title: 'Política de privacidade · financeiro',
  },
  {
    path: 'termos',
    loadComponent: () => import('./features/legal/pages/termos/termos').then((m) => m.Termos),
    title: 'Termos de uso · financeiro',
  },
  {
    path: '',
    canActivate: [autenticadoGuard],
    loadComponent: () => import('./layout/casca').then((m) => m.Casca),
    children: [
      { path: 'importar', canActivate: [abrirImportacaoGuard], children: [] },
      {
        path: 'configuracao-inicial',
        loadComponent: () =>
          import('./features/configuracao-inicial/pages/configuracao-inicial/configuracao-inicial').then(
            (m) => m.ConfiguracaoInicialPagina,
          ),
        title: 'Primeiros passos · financeiro',
      },
      {
        path: '',
        loadComponent: () => import('./features/inicio/pages/inicio/inicio').then((m) => m.Inicio),
        title: 'Início · financeiro',
      },
      {
        path: 'minha-conta',
        loadComponent: () =>
          import('./features/minha-conta/pages/minha-conta/minha-conta').then((m) => m.MinhaConta),
        title: 'Minha conta · financeiro',
      },
      {
        path: 'lancar',
        loadComponent: () => import('./features/lancar/pages/lancar/lancar').then((m) => m.Lancar),
        title: 'Novo lançamento · financeiro',
      },
      {
        path: 'lancar/:id',
        loadComponent: () => import('./features/lancar/pages/lancar/lancar').then((m) => m.Lancar),
        title: 'Editar lançamento · financeiro',
      },
      {
        path: 'lancamentos',
        loadComponent: () =>
          import('./features/lancamentos/pages/lancamentos/lancamentos').then((m) => m.Lancamentos),
        title: 'Lançamentos · financeiro',
      },
      {
        path: 'orcamento',
        loadComponent: () =>
          import('./features/orcamento/pages/orcamento-mes/orcamento-mes').then(
            (m) => m.OrcamentoMes,
          ),
        title: 'Orçamento · financeiro',
      },
      {
        path: 'orcamento/ano',
        loadComponent: () =>
          import('./features/orcamento/pages/orcamento-ano/orcamento-ano').then(
            (m) => m.OrcamentoAno,
          ),
        title: 'Orçamento do ano · financeiro',
      },
      {
        path: 'orcamento/previsto',
        loadComponent: () =>
          import('./features/orcamento/pages/orcamento-previsto/orcamento-previsto').then(
            (m) => m.OrcamentoPrevisto,
          ),
        title: 'Editar previsto · financeiro',
      },
      {
        path: 'metas',
        loadComponent: () => import('./features/metas/pages/metas/metas').then((m) => m.Metas),
        title: 'Metas e sonhos · financeiro',
      },
      {
        path: 'metas/:id',
        loadComponent: () =>
          import('./features/metas/pages/meta-detalhe/meta-detalhe').then((m) => m.MetaDetalhe),
        title: 'Meta · financeiro',
      },
      {
        path: 'contas',
        loadComponent: () => import('./features/contas/pages/contas/contas').then((m) => m.Contas),
        title: 'Contas · financeiro',
      },
      {
        path: 'categorias',
        loadComponent: () =>
          import('./features/categorias/pages/categorias/categorias').then((m) => m.Categorias),
        title: 'Categorias · financeiro',
      },
    ],
  },
  { path: '**', redirectTo: '' },
];
