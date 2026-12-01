package br.com.financeiro.api.autenticacao.repository;

import br.com.financeiro.api.autenticacao.entity.RedefinicaoDeSenha;
import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RedefinicaoDeSenhaRepository extends JpaRepository<RedefinicaoDeSenha, UUID> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query(
      """
      SELECT r FROM RedefinicaoDeSenha r JOIN FETCH r.usuario
      WHERE r.tokenHash = :tokenHash
      """)
  Optional<RedefinicaoDeSenha> buscarParaUsar(@Param("tokenHash") String tokenHash);

  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query(
      """
      UPDATE RedefinicaoDeSenha r SET r.encerradaEm = :agora
      WHERE r.usuario.id = :usuarioId AND r.encerradaEm IS NULL
      """)
  int encerrarPendentes(@Param("usuarioId") UUID usuarioId, @Param("agora") OffsetDateTime agora);
}
