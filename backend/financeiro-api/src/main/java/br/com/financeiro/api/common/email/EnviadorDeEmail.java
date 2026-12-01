package br.com.financeiro.api.common.email;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class EnviadorDeEmail {

  private final JavaMailSender servidorDeEmail;
  private final EmailPropriedades propriedades;

  @Async
  @TransactionalEventListener(fallbackExecution = true)
  public void enviar(MensagemDeEmail mensagem) {
    if (!propriedades.envioLigado()) {
      log.warn(
          "Envio de e-mail desligado (defina MAIL_HOST): \"{}\" não foi enviado.",
          mensagem.assunto());
      return;
    }

    try {
      MimeMessage email = servidorDeEmail.createMimeMessage();
      MimeMessageHelper montador =
          new MimeMessageHelper(email, true, StandardCharsets.UTF_8.name());
      montador.setFrom(propriedades.remetente());
      montador.setTo(mensagem.para());
      montador.setSubject(mensagem.assunto());
      montador.setText(mensagem.texto(), mensagem.html());
      servidorDeEmail.send(email);
    } catch (MessagingException | MailException exception) {
      log.error("Falha ao enviar o e-mail \"{}\"", mensagem.assunto(), exception);
    }
  }
}
