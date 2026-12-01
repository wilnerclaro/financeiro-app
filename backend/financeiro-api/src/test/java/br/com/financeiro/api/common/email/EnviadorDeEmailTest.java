package br.com.financeiro.api.common.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import jakarta.mail.Multipart;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

@DisplayName("Envio de e-mail")
class EnviadorDeEmailTest {

  private static final EmailPropriedades PROPRIEDADES =
      new EmailPropriedades(
          "financeiro <nao-responda@teste.local>", "https://app.teste", "smtp.teste.local");
  private static final MensagemDeEmail MENSAGEM =
      new MensagemDeEmail("fulano@teste.local", "Assunto", "Texto puro", "<p>Texto</p>");

  @Test
  @DisplayName("monta o e-mail com remetente, destinatário, texto e HTML")
  void enviaPeloServidor() throws Exception {
    ServidorDeTeste servidor = new ServidorDeTeste(false);

    enviadorCom(servidor).enviar(MENSAGEM);

    assertThat(servidor.enviados).hasSize(1);
    MimeMessage email = servidor.enviados.getFirst();
    email.saveChanges();
    assertThat(((InternetAddress) email.getFrom()[0]).getAddress())
        .isEqualTo("nao-responda@teste.local");
    assertThat(email.getAllRecipients()[0]).hasToString("fulano@teste.local");
    assertThat(email.getSubject()).isEqualTo("Assunto");
    assertThat(email.getContent()).isInstanceOf(Multipart.class);
  }

  @Test
  @DisplayName("sem servidor configurado, só registra no log e não falha")
  void semServidor() {
    ServidorDeTeste servidor = new ServidorDeTeste(false);
    EnviadorDeEmail enviador =
        new EnviadorDeEmail(
            servidor, new EmailPropriedades("financeiro <nao-responda@teste.local>", "", " "));

    assertThatCode(() -> enviador.enviar(MENSAGEM)).doesNotThrowAnyException();
    assertThat(servidor.enviados).isEmpty();
  }

  @Test
  @DisplayName("falha no servidor de e-mail não derruba quem pediu o envio")
  void falhaNoServidor() {
    ServidorDeTeste servidor = new ServidorDeTeste(true);

    assertThatCode(() -> enviadorCom(servidor).enviar(MENSAGEM)).doesNotThrowAnyException();
    assertThat(servidor.enviados).isEmpty();
  }

  private static EnviadorDeEmail enviadorCom(JavaMailSender servidor) {
    return new EnviadorDeEmail(servidor, PROPRIEDADES);
  }

  private static final class ServidorDeTeste extends JavaMailSenderImpl {

    private final boolean falhar;
    private final List<MimeMessage> enviados = new ArrayList<>();

    ServidorDeTeste(boolean falhar) {
      this.falhar = falhar;
    }

    @Override
    public void send(MimeMessage mimeMessage) {
      if (falhar) {
        throw new MailSendException("servidor fora do ar");
      }
      enviados.add(mimeMessage);
    }
  }
}
