package br.com.financeiro.api.autenticacao.service;

import br.com.financeiro.api.autenticacao.entity.Sessao;
import br.com.financeiro.api.autenticacao.repository.SessaoRepository;
import br.com.financeiro.api.security.VerificadorDeSessao;
import br.com.financeiro.api.usuario.entity.Usuario;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SessaoService implements VerificadorDeSessao {

  private final SessaoRepository sessaoRepository;
  private final Clock clock;

  @Transactional
  public UUID abrir(Usuario usuario) {
    return sessaoRepository.save(Sessao.builder().usuario(usuario).build()).getId();
  }

  @Override
  @Transactional(readOnly = true)
  public boolean estaAberta(UUID sessaoId, UUID usuarioId) {
    return sessaoRepository.estaAberta(sessaoId, usuarioId);
  }

  @Transactional
  public void encerrar(UUID sessaoId, UUID usuarioId) {
    sessaoRepository.encerrar(sessaoId, usuarioId, OffsetDateTime.now(clock));
  }

  @Transactional
  public void encerrarTodas(UUID usuarioId) {
    sessaoRepository.encerrarTodas(usuarioId, OffsetDateTime.now(clock));
  }
}
