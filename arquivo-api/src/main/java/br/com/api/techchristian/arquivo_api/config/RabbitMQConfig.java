package br.com.api.techchristian.arquivo_api.config;

import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.amqp.core.Queue;

@Configuration
public class RabbitMQConfig {
    @Value(value = "${broker.queue.arquivo.arquivo-api}")
    private String queueArquivoApi;

    @Value(value = "${broker.queue.arquivo.arquivo-worker}")
    private String filaResultado;

    @Bean
    public Queue queueArquivoApi() {
        return new Queue(queueArquivoApi, true);
    }

    @Bean
    public Queue filaResultado() {
        return new Queue(filaResultado, true);
    }

    @Bean
    public JacksonJsonMessageConverter jacksonJsonMessageConverter() {
        return new JacksonJsonMessageConverter();
    }

}
