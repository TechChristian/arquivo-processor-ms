package br.com.api.techchristian.arquivo_worker.config;

import org.springframework.amqp.core.Queue;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {
    @Value(value = "${broker.queue.arquivo.arquivo-api}")
    private String filaEntrada; //processa fila (o worker consome)
    @Value(value = "${broker.queue.arquivo.arquivo-worker}")
    private String filaResultado; // resultado da fila (o worker pública)

    @Bean
    public Queue filaEntrada() {
        return new Queue(filaEntrada, true);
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

