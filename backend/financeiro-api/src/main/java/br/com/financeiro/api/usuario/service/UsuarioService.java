package br.com.financeiro.api.usuario.service;

import br.com.financeiro.api.common.exception.ResourceNotFoundException;
import br.com.financeiro.api.usuario.entity.Usuario;
import br.com.financeiro.api.usuario.entity.UsuarioIdentidade;
import br.com.financeiro.api.usuario.enums.ProvedorIdentidade;
import br.com.financeiro.api.usuario.repository.UsuarioIdentidadeRepository;
import br.com.financeiro.api.usuario.repository.UsuarioRepository;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UsuarioService {

  private static final String NOME_DE_CONTA_EXCLUIDA = "Conta excluída";

  private final UsuarioRepository usuarioRepository;
  private final UsuarioIdentidadeRepository usuarioIdentidadeRepository;

  @Transactional(readOnly = true)
  public Usuario buscar(UUID usuarioId) {
    return usuarioRepository
        .findById(usuarioId)
        .orElseThrow(() -> new ResourceNotFoundException("Usuário não encontrado."));
  }

  @Transactional(readOnly = true)
  public Optional<Usuario> buscarSeExistir(UUID usuarioId) {
    return usuarioRepository.findById(usuarioId);
  }

  @Transactional(readOnly = true)
  public Optional<Usuario> buscarPorEmail(String email) {
    return usuarioRepository.findByEmailIgnoreCase(email);
  }

  @Transactional(readOnly = true)
  public boolean existeComEmail(String email) {
    return usuarioRepository.existsByEmailIgnoreCase(email);
  }

  @Transactional(readOnly = true)
  public void validarExistencia(UUID usuarioId) {
    if (!usuarioRepository.existsById(usuarioId)) {
      throw new ResourceNotFoundException("Usuário não encontrado.");
    }
  }

  @Transactional(readOnly = true)
  public Usuario referencia(UUID usuarioId) {
    return usuarioRepository.getReferenceById(usuarioId);
  }

  @Transactional
  public Usuario salvar(Usuario usuario) {
    return usuarioRepository.saveAndFlush(usuario);
  }

  @Transactional(readOnly = true)
  public Optional<Usuario> buscarPorIdentidade(ProvedorIdentidade provedor, String sujeito) {
    return usuarioIdentidadeRepository
        .buscarComUsuario(provedor, sujeito)
        .map(UsuarioIdentidade::getUsuario);
  }

  @Transactional
  public void ligarIdentidade(Usuario usuario, ProvedorIdentidade provedor, String sujeito) {
    usuarioIdentidadeRepository.saveAndFlush(
        UsuarioIdentidade.builder().usuario(usuario).provedor(provedor).sujeito(sujeito).build());
  }

  @Transactional(readOnly = true)
  public List<ProvedorIdentidade> listarProvedores(UUID usuarioId) {
    return usuarioIdentidadeRepository.buscarDoUsuario(usuarioId).stream()
        .map(UsuarioIdentidade::getProvedor)
        .toList();
  }

  @Transactional
  public void anonimizar(UUID usuarioId, OffsetDateTime agora) {
    Usuario usuario = buscar(usuarioId);
    usuario.setNome(NOME_DE_CONTA_EXCLUIDA);
    usuario.setEmail("excluida-" + usuarioId + "@conta-excluida.invalid");
    usuario.setSenhaHash(null);
    usuario.setEmailConfirmadoEm(null);
    usuario.setAtivo(false);
    usuario.setExcluidoEm(agora);
    usuarioRepository.saveAndFlush(usuario);
    usuarioIdentidadeRepository.anonimizarDoUsuario(usuarioId);
  }
}
