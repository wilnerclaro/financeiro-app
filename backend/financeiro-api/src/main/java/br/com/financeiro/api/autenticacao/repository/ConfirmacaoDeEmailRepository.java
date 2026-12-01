package br.com.financeiro.api.autenticacao.repository;

import br.com.financeiro.api.autenticacao.entity.ConfirmacaoDeEmail;
import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ConfirmacaoDeEmailRepository extends JpaRepository<ConfirmacaoDeEmail, UUID> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query(
      """
      SELECT r FROM ConfirmacaoDeEmail r JOIN FETCH r.usuario
      WHERE r.tokenHash = :tokenHash
      """)
  Optional<ConfirmacaoDeEmail> buscarParaUsar(@Param("tokenHash") String tokenHash);

  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query(
      """
      UPDATE ConfirmacaoDeEmail r SET r.encerradaEm = :agora
      WHERE r.usuario.id = :usuarioId AND r.encerradaEm IS NULL
      """)
  int encerrarPendentes(@Param("usuarioId") UUID usuarioId, @Param("agora") OffsetDateTime agora);
}
