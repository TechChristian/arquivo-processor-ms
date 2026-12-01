package br.com.api.techchristian.arquivo_worker.producer;

import br.com.api.techchristian.arquivo_worker.dto.ArquivoResultadoMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class ArquivoResultadoProducer {
    private final RabbitTemplate rabbitTemplate;

    @Value(value = "${broker.queue.arquivo.arquivo-worker}")
    private String filaResultado;

    public void enviar(ArquivoResultadoMessage resultado){
        rabbitTemplate.convertAndSend(filaResultado, resultado);

        log.info("Resultado enviado para fila {}: arquivoId= {}, sucesso={}",
                filaResultado, resultado.arquivoId(), resultado.sucesso());
    }

}
