package br.com.financeiro.api.config;

import br.com.financeiro.api.common.email.EmailPropriedades;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

@Configuration
@EnableAsync
@EnableConfigurationProperties(EmailPropriedades.class)
public class EmailConfig {}
