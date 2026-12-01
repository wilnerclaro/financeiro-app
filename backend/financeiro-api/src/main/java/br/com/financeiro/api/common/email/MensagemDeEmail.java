package br.com.financeiro.api.common.email;

import org.springframework.web.util.HtmlUtils;

public record MensagemDeEmail(String para, String assunto, String texto, String html) {

  public static MensagemDeEmail comBotao(
      String para,
      String assunto,
      String nome,
      String explicacao,
      String textoDoBotao,
      String link,
      String rodape) {
    String texto =
        """
        Olá, %s.

        %s

        %s

        %s
        """
            .formatted(nome, explicacao, link, rodape);

    String html =
        """
        <!doctype html>
        <html lang="pt-BR">
        <body style="margin:0;padding:24px;background:#eceee8;font-family:Arial,sans-serif;\
        color:#10231c">
        <div style="max-width:480px;margin:0 auto;background:#ffffff;border-radius:12px;\
        padding:32px">
        <p style="font-size:20px;font-weight:bold;margin:0 0 16px">%s</p>
        <p style="font-size:15px;line-height:22px;margin:0 0 16px">Olá, %s.</p>
        <p style="font-size:15px;line-height:22px;margin:0 0 24px">%s</p>
        <p style="margin:0 0 24px"><a href="%s" style="display:inline-block;background:#10231c;\
        color:#ffffff;text-decoration:none;font-weight:bold;padding:12px 20px;\
        border-radius:8px">%s</a></p>
        <p style="font-size:13px;line-height:20px;color:#4f5a55;margin:0">%s</p>
        </div>
        </body>
        </html>
        """
            .formatted(
                HtmlUtils.htmlEscape(assunto),
                HtmlUtils.htmlEscape(nome),
                HtmlUtils.htmlEscape(explicacao),
                HtmlUtils.htmlEscape(link),
                HtmlUtils.htmlEscape(textoDoBotao),
                HtmlUtils.htmlEscape(rodape));

    return new MensagemDeEmail(para, assunto, texto, html);
  }
}
